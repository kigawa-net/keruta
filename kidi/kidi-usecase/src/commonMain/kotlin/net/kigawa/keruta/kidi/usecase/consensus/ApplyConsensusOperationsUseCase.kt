package net.kigawa.keruta.kidi.usecase.consensus

import net.kigawa.keruta.kidi.domain.consensus.AddVerifierBinding
import net.kigawa.keruta.kidi.domain.consensus.AdvanceEpoch
import net.kigawa.keruta.kidi.domain.consensus.ConsensusOperation
import net.kigawa.keruta.kidi.domain.consensus.ConsensusState
import net.kigawa.keruta.kidi.domain.consensus.ConsensusStateRepository
import net.kigawa.keruta.kidi.domain.consensus.EpochStore
import net.kigawa.keruta.kidi.domain.consensus.OperatorRegistry
import net.kigawa.keruta.kidi.domain.consensus.RegisterOperator
import net.kigawa.keruta.kidi.domain.consensus.RevokeCredential
import net.kigawa.keruta.kidi.domain.consensus.RevokeOperator
import net.kigawa.keruta.kidi.domain.err.CredentialAlreadyRevokedErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.RevocationAccumulatorUpdateErr
import net.kigawa.keruta.kidi.domain.privacy.RevocationAccumulatorRepository
import net.kigawa.keruta.kidi.domain.privacy.RevocationAccumulatorUpdater
import net.kigawa.keruta.kidi.domain.revocation.CredentialRevocationRepository
import net.kigawa.keruta.kidi.domain.revocation.RevocationRecord
import net.kigawa.keruta.kidi.domain.verifier.VerifierBindingRepository
import net.kigawa.kodel.api.err.Res

/**
 * 確定オペレーションの適用ユースケース。
 *
 * 確定ログ（append-only）のうち **未適用のエントリだけを順番に** 各レジストリへ
 * 適用し、`ConsensusState.appliedThrough`（ウォーターマーク）を進める
 * （kidi-protocols.md §3-1 の管理対象を閉じる）。
 *
 * 性質:
 * - **冪等**: ウォーターマークにより再適用はスキップされる。途中で失敗しても
 *   ウォーターマークは進まないため、次の呼び出しで失敗したエントリから再開できる
 *   （各適用は同一内容なら成功する冪等性を持つ）
 * - 各ノードが同じログから同じ結果を作れるよう、時刻はエントリの
 *   `committedAtEpochMs` を使う（入力に依存しない）
 * - view change や DKG（エポック変更時の再鍵成）は後続フェーズ
 */
interface ApplyConsensusOperationsUseCase {
    suspend fun execute(): Res<ConsensusState, KidiErr>
}

class ApplyConsensusOperationsUseCaseImpl(
    private val consensusStateRepository: ConsensusStateRepository,
    private val operatorRegistry: OperatorRegistry,
    private val verifierBindingRepository: VerifierBindingRepository,
    private val credentialRevocationRepository: CredentialRevocationRepository,
    private val revocationAccumulatorRepository: RevocationAccumulatorRepository,
    private val revocationAccumulatorUpdater: RevocationAccumulatorUpdater,
    private val epochStore: EpochStore,
) : ApplyConsensusOperationsUseCase {
    override suspend fun execute(): Res<ConsensusState, KidiErr> {
        val state = when (val loaded = consensusStateRepository.load()) {
            is Res.Err -> return loaded.convert()
            is Res.Ok -> loaded.value
        }

        var applied = state.appliedThrough
        for (entry in state.committed) {
            if (entry.sequence <= applied) continue
            when (val result = apply(entry.operation, entry.committedAtEpochMs)) {
                is Res.Err -> return result.convert()
                is Res.Ok -> Unit
            }
            applied = entry.sequence
        }

        if (applied == state.appliedThrough) {
            return Res.Ok(state)
        }
        val next = state.copy(appliedThrough = applied)
        when (val saved = consensusStateRepository.save(next)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }
        return Res.Ok(next)
    }

    private fun apply(operation: ConsensusOperation, committedAtEpochMs: Long): Res<Unit, KidiErr> = when (operation) {
        is RegisterOperator -> operatorRegistry.register(operation.operator)
        is RevokeOperator -> operatorRegistry.revoke(operation.operatorId)
        is AddVerifierBinding -> verifierBindingRepository.save(operation.binding)
        is RevokeCredential -> revokeCredential(operation, committedAtEpochMs)
        is AdvanceEpoch -> epochStore.advanceTo(operation.epoch)
    }

    private fun revokeCredential(operation: RevokeCredential, committedAtEpochMs: Long): Res<Unit, KidiErr> {
        val record = RevocationRecord(
            credentialId = operation.credentialId,
            revokedAtEpochMs = committedAtEpochMs,
            reason = operation.reason,
        )
        when (val revoked = credentialRevocationRepository.revoke(record)) {
            is Res.Ok -> Unit
            // 既に失効済み（ユーザー操作などで先に失効していた）なら目的は達成されている
            is Res.Err -> if (revoked.err !is CredentialAlreadyRevokedErr) {
                return revoked.convert()
            }
        }
        return updateRevocationAccumulator(operation.credentialId)
    }

    /**
     * 確定した失効を現エポックの失効アキュムレータへ反映する（kidi-privacy.md §6）。
     *
     * 同じ credentialId の再追加はアップデータの冪等性で同じ状態になるため、
     * 適用の再試行でもアキュムレータは変わらない。
     */
    private fun updateRevocationAccumulator(credentialId: String): Res<Unit, KidiErr> {
        val epoch = when (val current = epochStore.current()) {
            is Res.Err -> return current.convert()
            is Res.Ok -> current.value
        }
        val current = when (val found = revocationAccumulatorRepository.findCurrent(epoch)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value
        }
        if (current != null && (current.epoch != epoch || current.version < 0 || current.value.isBlank())) {
            return Res.Err(RevocationAccumulatorUpdateErr("stored revocation accumulator is inconsistent"))
        }
        val base = current ?: when (val created = revocationAccumulatorUpdater.initial(epoch)) {
            is Res.Err -> return Res.Err(
                RevocationAccumulatorUpdateErr(created.err.message ?: "accumulator initial failed", created.err),
            )
            is Res.Ok -> created.value
        }
        if (base.epoch != epoch || base.version < 0 || base.value.isBlank()) {
            return Res.Err(RevocationAccumulatorUpdateErr("accumulator updater returned an inconsistent accumulator"))
        }
        val updated = when (val added = revocationAccumulatorUpdater.add(base, credentialId)) {
            is Res.Err -> return Res.Err(
                RevocationAccumulatorUpdateErr(added.err.message ?: "accumulator update failed", added.err),
            )
            is Res.Ok -> added.value
        }
        if (
            updated.epoch != epoch ||
            updated.version < 0 ||
            updated.value.isBlank() ||
            (updated != base && updated.version != base.version + 1)
        ) {
            return Res.Err(RevocationAccumulatorUpdateErr("accumulator updater returned an inconsistent accumulator"))
        }
        return when (val saved = revocationAccumulatorRepository.save(updated)) {
            is Res.Err -> saved.convert()
            is Res.Ok -> Res.Ok(Unit)
        }
    }
}
