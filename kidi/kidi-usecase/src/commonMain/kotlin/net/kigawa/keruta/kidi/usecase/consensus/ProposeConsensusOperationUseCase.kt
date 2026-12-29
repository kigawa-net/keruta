package net.kigawa.keruta.kidi.usecase.consensus

import net.kigawa.keruta.kidi.domain.consensus.ConsensusOperation
import net.kigawa.keruta.kidi.domain.consensus.ConsensusRules
import net.kigawa.keruta.kidi.domain.consensus.ConsensusState
import net.kigawa.keruta.kidi.domain.consensus.ConsensusStateRepository
import net.kigawa.keruta.kidi.domain.consensus.ConsensusTransport
import net.kigawa.keruta.kidi.domain.consensus.OperatorRegistry
import net.kigawa.keruta.kidi.domain.consensus.PendingProposal
import net.kigawa.keruta.kidi.domain.consensus.PrePrepare
import net.kigawa.keruta.kidi.domain.err.ConsensusNotLeaderErr
import net.kigawa.keruta.kidi.domain.err.ConsensusOperationPendingErr
import net.kigawa.keruta.kidi.domain.err.ConsensusSenderNotActiveErr
import net.kigawa.keruta.kidi.domain.err.ConsensusTransportErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 合意提案の入力。
 *
 * @param ownOperatorId 提案する事業者（leader であること）
 * @param operation 確定させるオペレーション
 * @param currentTimeMs 現在時刻（ms）
 */
data class ProposeConsensusOperationInput(
    val ownOperatorId: String,
    val operation: ConsensusOperation,
    val currentTimeMs: Long,
)

/**
 * 次シーケンスのオペレーションを提案する（kidi-protocols.md §3-3 の手順 1）。
 *
 * 自分がそのシーケンスの leader であること（[ConsensusRules.leader]）を検証し、
 * 保留提案を作成して PrePrepare を広送する。投票計上と確定は
 * [ReceiveConsensusMessageUseCase] が担う。
 *
 * 広送に失敗した場合は状態を保存しないため、再提案できる
 * （保存と広送の順序は「広送 → 保存」。保存失敗時の整合は後続フェーズの再送で扱う）。
 */
interface ProposeConsensusOperationUseCase {
    suspend fun execute(input: ProposeConsensusOperationInput): Res<ConsensusState, KidiErr>
}

class ProposeConsensusOperationUseCaseImpl(
    private val consensusStateRepository: ConsensusStateRepository,
    private val consensusTransport: ConsensusTransport,
    private val operatorRegistry: OperatorRegistry,
) : ProposeConsensusOperationUseCase {
    override suspend fun execute(input: ProposeConsensusOperationInput): Res<ConsensusState, KidiErr> {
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
        val sequence = state.nextSequence
        if (state.pending.containsKey(sequence)) {
            return Res.Err(ConsensusOperationPendingErr())
        }
        val leader = ConsensusRules.leader(active, sequence, state.view)
            ?: return Res.Err(ConsensusSenderNotActiveErr())
        if (input.ownOperatorId != leader) {
            return Res.Err(ConsensusNotLeaderErr())
        }

        // leader の提案は自分の受理投票として数える
        val pending = PendingProposal(
            sequence = sequence,
            operation = input.operation,
            prepares = setOf(input.ownOperatorId),
        )

        val prePrepare = PrePrepare(sequence, input.operation, input.ownOperatorId, view = state.view)
        when (val broadcasted = consensusTransport.broadcast(prePrepare)) {
            is Res.Err -> return Res.Err(ConsensusTransportErr(broadcasted.err.message ?: "broadcast failed", broadcasted.err))
            is Res.Ok -> Unit
        }
        val newState = state.copy(
            pending = state.pending + (sequence to pending),
            lastProgressAtEpochMs = input.currentTimeMs,
        )
        when (val saved = consensusStateRepository.save(newState)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(newState)
    }
}
