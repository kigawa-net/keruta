package net.kigawa.keruta.kidi.usecase.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.RevocationAccumulatorInvalidErr
import net.kigawa.keruta.kidi.domain.err.RevocationAccumulatorUpdateErr
import net.kigawa.keruta.kidi.domain.privacy.RevocationAccumulator
import net.kigawa.keruta.kidi.domain.privacy.RevocationAccumulatorRepository
import net.kigawa.keruta.kidi.domain.privacy.RevocationAccumulatorUpdater
import net.kigawa.kodel.api.err.Res

/**
 * 失効アキュムレータの更新入力。
 *
 * @param epoch 失効が発生したエポック
 * @param credentialId 失効した認証情報の識別子（公開状態には含めない）
 */
data class UpdateRevocationAccumulatorInput(
    val epoch: Long,
    val credentialId: String,
)

/**
 * 失効した credentialId を現エポックのアキュムレータへ追加する（kidi-privacy.md §6）。
 *
 * アキュムレータが未作成のエポックでは初期状態（版 0）を作ってから追加する。
 * 追加は冪等（同じ credentialId の再追加は同じ状態を返す）で、合意適用の再試行でも
 * 状態が変わらない。追加後のアキュムレータは公開状態として保存する。
 */
interface UpdateRevocationAccumulatorUseCase {
    suspend fun execute(input: UpdateRevocationAccumulatorInput): Res<RevocationAccumulator, KidiErr>
}

class UpdateRevocationAccumulatorUseCaseImpl(
    private val accumulatorRepository: RevocationAccumulatorRepository,
    private val accumulatorUpdater: RevocationAccumulatorUpdater,
) : UpdateRevocationAccumulatorUseCase {
    override suspend fun execute(
        input: UpdateRevocationAccumulatorInput,
    ): Res<RevocationAccumulator, KidiErr> {
        if (input.epoch < 0 || input.credentialId.isBlank()) {
            return Res.Err(RevocationAccumulatorInvalidErr())
        }

        val current = when (val found = accumulatorRepository.findCurrent(input.epoch)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value
        }
        if (current != null && !isValidAccumulator(current, input.epoch)) {
            return Res.Err(RevocationAccumulatorInvalidErr())
        }

        val base = current ?: when (val created = accumulatorUpdater.initial(input.epoch)) {
            is Res.Err -> return Res.Err(
                RevocationAccumulatorUpdateErr(created.err.message ?: "accumulator initial failed", created.err),
            )
            is Res.Ok -> created.value
        }
        if (!isValidAccumulator(base, input.epoch)) {
            return Res.Err(RevocationAccumulatorUpdateErr("accumulator updater returned an inconsistent accumulator"))
        }

        val updated = when (val added = accumulatorUpdater.add(base, input.credentialId)) {
            is Res.Err -> return Res.Err(
                RevocationAccumulatorUpdateErr(added.err.message ?: "accumulator update failed", added.err),
            )
            is Res.Ok -> added.value
        }
        if (!isValidAccumulator(updated, input.epoch)) {
            return Res.Err(RevocationAccumulatorUpdateErr("accumulator updater returned an inconsistent accumulator"))
        }
        val idempotent = updated == base
        if (!idempotent && updated.version != base.version + 1) {
            return Res.Err(RevocationAccumulatorUpdateErr("accumulator version must advance by one"))
        }

        when (val saved = accumulatorRepository.save(updated)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }
        return Res.Ok(updated)
    }

    private fun isValidAccumulator(accumulator: RevocationAccumulator, epoch: Long): Boolean = accumulator.epoch == epoch && accumulator.version >= 0 && accumulator.value.isNotBlank()
}
