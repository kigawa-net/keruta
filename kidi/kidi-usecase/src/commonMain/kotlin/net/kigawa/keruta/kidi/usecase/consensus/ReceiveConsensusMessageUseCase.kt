package net.kigawa.keruta.kidi.usecase.consensus

import net.kigawa.keruta.kidi.domain.consensus.Commit
import net.kigawa.keruta.kidi.domain.consensus.ConsensusLogEntry
import net.kigawa.keruta.kidi.domain.consensus.ConsensusMessage
import net.kigawa.keruta.kidi.domain.consensus.ConsensusRules
import net.kigawa.keruta.kidi.domain.consensus.ConsensusState
import net.kigawa.keruta.kidi.domain.consensus.ConsensusStateRepository
import net.kigawa.keruta.kidi.domain.consensus.ConsensusTransport
import net.kigawa.keruta.kidi.domain.consensus.OperatorRegistry
import net.kigawa.keruta.kidi.domain.consensus.PendingProposal
import net.kigawa.keruta.kidi.domain.consensus.PrePrepare
import net.kigawa.keruta.kidi.domain.consensus.Prepare
import net.kigawa.keruta.kidi.domain.err.ConsensusNotLeaderErr
import net.kigawa.keruta.kidi.domain.err.ConsensusOperationPendingErr
import net.kigawa.keruta.kidi.domain.err.ConsensusSenderNotActiveErr
import net.kigawa.keruta.kidi.domain.err.ConsensusSequenceInvalidErr
import net.kigawa.keruta.kidi.domain.err.ConsensusTransportErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 合意メッセージ受信の入力。
 *
 * @param ownOperatorId 受信側の事業者 ID（自分の投票を計上するために使う）
 * @param message 受信したメッセージ
 * @param currentTimeMs 現在時刻（ms）
 */
data class ReceiveConsensusMessageInput(
    val ownOperatorId: String,
    val message: ConsensusMessage,
    val currentTimeMs: Long,
)

/**
 * 分散合意のメッセージを受信し、投票を計上して確定を進める
 * （kidi-protocols.md §3-3 の手順 2〜3）。
 *
 * - PrePrepare: sender が leader であることを検証し、受理投票（自分の Prepare）を広送する
 * - Prepare: quorum（⌈2n/3⌉、事業者単位）に達したら確定投票（自分の Commit）を広送する
 * - Commit: quorum に達したら確定ログへ append し、保留提案を取り除く
 *
 * 制約:
 * - active でない事業者のメッセージは拒否する（sybil 防止、kidi-design §3）
 * - 確定ログは append-only。quorum 未満では確定しない（safety 優先）
 * - 同一送信者の投票は重複計上しない（冪等）
 * - 確定済みシーケンスの古いメッセージは無視する（確定後の再配信でエラーにしない）
 * - view change（leader 切替）・再送・スナップショット同期は後続フェーズ
 */
interface ReceiveConsensusMessageUseCase {
    suspend fun execute(input: ReceiveConsensusMessageInput): Res<ConsensusState, KidiErr>
}

class ReceiveConsensusMessageUseCaseImpl(
    private val consensusStateRepository: ConsensusStateRepository,
    private val consensusTransport: ConsensusTransport,
    private val operatorRegistry: OperatorRegistry,
) : ReceiveConsensusMessageUseCase {
    override suspend fun execute(input: ReceiveConsensusMessageInput): Res<ConsensusState, KidiErr> {
        val active = when (val found = operatorRegistry.activeOperatorIds()) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value
        }
        if (input.ownOperatorId !in active) {
            return Res.Err(ConsensusSenderNotActiveErr())
        }
        val state = when (val loaded = consensusStateRepository.load()) {
            is Res.Err -> return loaded.convert()
            is Res.Ok -> loaded.value
        }

        return when (val message = input.message) {
            is PrePrepare -> handlePrePrepare(input, message, active, state)
            is Prepare -> handlePrepare(input, message, active, state)
            is Commit -> handleCommit(input, message, active, state)
        }
    }

    private fun handlePrePrepare(
        input: ReceiveConsensusMessageInput,
        message: PrePrepare,
        active: Set<String>,
        state: ConsensusState,
    ): Res<ConsensusState, KidiErr> {
        if (message.senderId !in active) {
            return Res.Err(ConsensusSenderNotActiveErr())
        }
        if (isStale(message.sequence, state)) {
            // 確定済みシーケンスの古いメッセージ（自ノードへの再広送分など）は無視する
            return Res.Ok(state)
        }
        if (message.senderId != ConsensusRules.leader(active, message.sequence)) {
            return Res.Err(ConsensusNotLeaderErr())
        }
        if (message.sequence != state.nextSequence) {
            return Res.Err(ConsensusSequenceInvalidErr("sequence must be ${state.nextSequence}"))
        }

        val existing = state.pending[message.sequence]
        if (existing != null && existing.operation != message.operation) {
            return Res.Err(ConsensusOperationPendingErr())
        }
        // 保留提案が無ければ PrePrepare を受けた時点で leader の受理投票（sender）を含めて初期化する。
        // leader は Prepare を広送しないため、これを数えないと受信側で quorum に届かない
        val base = existing ?: PendingProposal(
            sequence = message.sequence,
            operation = message.operation,
            prepares = setOf(message.senderId),
        )

        // 自分の受理投票を計上する（重複受信では再広送しない）
        if (input.ownOperatorId in base.prepares) {
            return Res.Ok(state)
        }
        val pending = base.copy(prepares = base.prepares + input.ownOperatorId)
        when (val broadcasted = consensusTransport.broadcast(Prepare(message.sequence, input.ownOperatorId))) {
            is Res.Err -> return Res.Err(ConsensusTransportErr(broadcasted.err.message ?: "broadcast failed", broadcasted.err))
            is Res.Ok -> Unit
        }
        return saveState(state, state.copy(pending = state.pending + (message.sequence to pending)))
    }

    private fun handlePrepare(
        input: ReceiveConsensusMessageInput,
        message: Prepare,
        active: Set<String>,
        state: ConsensusState,
    ): Res<ConsensusState, KidiErr> {
        if (message.senderId !in active) {
            return Res.Err(ConsensusSenderNotActiveErr())
        }
        if (isStale(message.sequence, state)) {
            // 確定済みシーケンスの古い投票は無視する（確定後の自他 Commit の再配信でエラーにしない）
            return Res.Ok(state)
        }
        val pending = requireNextSequence(message.sequence, state) ?: return Res.Err(
            ConsensusSequenceInvalidErr("proposal not found for sequence ${message.sequence}"),
        )
        if (message.senderId in pending.prepares) {
            return Res.Ok(state)
        }

        val withVote = pending.copy(prepares = pending.prepares + message.senderId)
        var newState = state.copy(pending = state.pending + (message.sequence to withVote))
        val quorum = ConsensusRules.quorum(active.size)
        if (withVote.prepares.size < quorum || input.ownOperatorId in withVote.commits) {
            return saveState(state, newState)
        }

        // quorum に達したので確定投票を広送する
        when (val broadcasted = consensusTransport.broadcast(Commit(message.sequence, input.ownOperatorId))) {
            is Res.Err -> return Res.Err(ConsensusTransportErr(broadcasted.err.message ?: "broadcast failed", broadcasted.err))
            is Res.Ok -> Unit
        }
        val withCommit = withVote.copy(commits = withVote.commits + input.ownOperatorId)
        newState = state.copy(pending = state.pending + (message.sequence to withCommit))
        return saveState(state, newState)
    }

    private fun handleCommit(
        input: ReceiveConsensusMessageInput,
        message: Commit,
        active: Set<String>,
        state: ConsensusState,
    ): Res<ConsensusState, KidiErr> {
        if (message.senderId !in active) {
            return Res.Err(ConsensusSenderNotActiveErr())
        }
        if (isStale(message.sequence, state)) {
            // 確定済みシーケンスの古い投票は無視する（確定後の自他 Commit の再配信でエラーにしない）
            return Res.Ok(state)
        }
        val pending = requireNextSequence(message.sequence, state) ?: return Res.Err(
            ConsensusSequenceInvalidErr("proposal not found for sequence ${message.sequence}"),
        )
        if (message.senderId in pending.commits) {
            return Res.Ok(state)
        }

        val withVote = pending.copy(commits = pending.commits + message.senderId)
        val votedState = state.copy(pending = state.pending + (message.sequence to withVote))
        if (withVote.commits.size < ConsensusRules.quorum(active.size)) {
            return saveState(state, votedState)
        }

        // quorum に達したので確定ログへ append する（append-only）
        val committedState = votedState.copy(
            committed = state.committed + ConsensusLogEntry(
                sequence = message.sequence,
                operation = pending.operation,
                committedAtEpochMs = input.currentTimeMs,
            ),
            pending = votedState.pending - message.sequence,
        )
        return saveState(votedState, committedState)
    }

    /** 確定済み（次シーケンスより古い）シーケンスなら true。 */
    private fun isStale(sequence: Long, state: ConsensusState): Boolean = sequence < state.nextSequence

    /** 次シーケンスの保留提案を返す。無ければ null。 */
    private fun requireNextSequence(sequence: Long, state: ConsensusState): PendingProposal? {
        if (sequence != state.nextSequence) return null
        return state.pending[sequence]
    }

    private fun saveState(previous: ConsensusState, next: ConsensusState): Res<ConsensusState, KidiErr> {
        if (next == previous) {
            return Res.Ok(previous)
        }
        return when (val saved = consensusStateRepository.save(next)) {
            is Res.Err -> saved.convert()
            is Res.Ok -> Res.Ok(next)
        }
    }
}
