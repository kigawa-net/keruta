package net.kigawa.keruta.kidi.usecase.consensus

import net.kigawa.keruta.kidi.domain.consensus.ConsensusRules
import net.kigawa.keruta.kidi.domain.consensus.ConsensusState
import net.kigawa.keruta.kidi.domain.consensus.ConsensusStateRepository
import net.kigawa.keruta.kidi.domain.consensus.ConsensusTransport
import net.kigawa.keruta.kidi.domain.consensus.OperatorRegistry
import net.kigawa.keruta.kidi.domain.consensus.ViewChange
import net.kigawa.keruta.kidi.domain.err.ConsensusSenderNotActiveErr
import net.kigawa.keruta.kidi.domain.err.ConsensusTransportErr
import net.kigawa.keruta.kidi.domain.err.ConsensusViewChangeTooEarlyErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * view change 開始の入力。
 *
 * @param ownOperatorId view change を開始する事業者
 * @param currentTimeMs 現在時刻（ms）
 */
data class StartViewChangeInput(
    val ownOperatorId: String,
    val currentTimeMs: Long,
)

/**
 * timeout 経過後に view change を開始する（Phase 8-4）。
 *
 * 状態が [ConsensusRules.VIEW_CHANGE_TIMEOUT_MS] 以上進んでいない場合に、
 * 自分の view change 投票を記録して [ViewChange]（対象 view = 現在の view + 1）を広送する。
 * 投票の計上と quorum 判定は [ReceiveConsensusMessageUseCase] と同じ規則で行い、
 * quorum に達すると view が進み、保留提案は破棄される（新 leader が再提案する）。
 *
 * 広送に失敗した場合は状態を保存しないため、再試行できる。
 */
interface StartViewChangeUseCase {
    suspend fun execute(input: StartViewChangeInput): Res<ConsensusState, KidiErr>
}

class StartViewChangeUseCaseImpl(
    private val consensusStateRepository: ConsensusStateRepository,
    private val consensusTransport: ConsensusTransport,
    private val operatorRegistry: OperatorRegistry,
) : StartViewChangeUseCase {
    override suspend fun execute(input: StartViewChangeInput): Res<ConsensusState, KidiErr> {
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
        if (input.currentTimeMs - state.lastProgressAtEpochMs < ConsensusRules.VIEW_CHANGE_TIMEOUT_MS) {
            return Res.Err(ConsensusViewChangeTooEarlyErr())
        }

        val targetView = state.view + 1
        val message = ViewChange(targetView, state.nextSequence, input.ownOperatorId)
        when (val broadcasted = consensusTransport.broadcast(message)) {
            is Res.Err -> return Res.Err(ConsensusTransportErr(broadcasted.err.message ?: "broadcast failed", broadcasted.err))
            is Res.Ok -> Unit
        }

        val votes = state.votesFor(targetView)
        val withVote = votes + input.ownOperatorId
        val next = if (withVote.size >= ConsensusRules.quorum(active.size)) {
            state.copy(
                view = targetView,
                pending = emptyMap(),
                viewChangeVotes = emptyMap(),
                lastProgressAtEpochMs = input.currentTimeMs,
            )
        } else {
            state.copy(
                viewChangeVotes = state.viewChangeVotes + (targetView to withVote),
                lastProgressAtEpochMs = input.currentTimeMs,
            )
        }
        when (val saved = consensusStateRepository.save(next)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }
        return Res.Ok(next)
    }
}
