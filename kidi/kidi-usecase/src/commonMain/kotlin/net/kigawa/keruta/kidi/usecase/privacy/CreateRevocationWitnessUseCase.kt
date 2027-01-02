package net.kigawa.keruta.kidi.usecase.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.RevocationAccumulatorInvalidErr
import net.kigawa.keruta.kidi.domain.err.RevocationAccumulatorNotFoundErr
import net.kigawa.keruta.kidi.domain.err.RevocationWitnessGenerationErr
import net.kigawa.keruta.kidi.domain.err.RevocationWitnessInvalidErr
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredential
import net.kigawa.keruta.kidi.domain.privacy.RevocationAccumulatorRepository
import net.kigawa.keruta.kidi.domain.privacy.RevocationWitness
import net.kigawa.keruta.kidi.domain.privacy.RevocationWitnessProvider
import net.kigawa.kodel.api.err.Res

/**
 * 失効 witness の生成入力（端末側）。
 *
 * @param credential 端末が保持する匿名資格情報
 * @param epoch witness の対象エポック（資格情報のエポックと一致する必要がある）
 */
data class CreateRevocationWitnessInput(
    val credential: AnonymousCredential,
    val epoch: Long,
)

/**
 * 端末が保持する資格情報の非会員 witness を現在のアキュムレータから生成する
 * （kidi-privacy.md §6）。
 *
 * 現エポックのアキュムレータが存在しない場合は witness を生成できない。
 * 生成した witness はエポック・版・値が取得したアキュムレータと一致しなければ
 * 受け付けない。credential の秘密は端末から出ず、生成器へ渡す引数としてのみ扱う。
 */
interface CreateRevocationWitnessUseCase {
    suspend fun execute(input: CreateRevocationWitnessInput): Res<RevocationWitness, KidiErr>
}

class CreateRevocationWitnessUseCaseImpl(
    private val accumulatorRepository: RevocationAccumulatorRepository,
    private val witnessProvider: RevocationWitnessProvider,
) : CreateRevocationWitnessUseCase {
    override suspend fun execute(
        input: CreateRevocationWitnessInput,
    ): Res<RevocationWitness, KidiErr> {
        val credential = input.credential
        if (credential.credentialSecret.isBlank() || credential.epoch != input.epoch) {
            return Res.Err(RevocationWitnessInvalidErr())
        }

        val accumulator = when (val found = accumulatorRepository.findCurrent(input.epoch)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value ?: return Res.Err(RevocationAccumulatorNotFoundErr())
        }
        if (
            accumulator.epoch != input.epoch ||
            accumulator.version < 0 ||
            accumulator.value.isBlank()
        ) {
            return Res.Err(RevocationAccumulatorInvalidErr())
        }

        val witness = when (val generated = witnessProvider.witness(accumulator, credential)) {
            is Res.Err -> return Res.Err(
                RevocationWitnessGenerationErr(
                    generated.err.message ?: "witness generation failed",
                    generated.err,
                ),
            )
            is Res.Ok -> generated.value
        }
        if (
            witness.epoch != accumulator.epoch ||
            witness.version != accumulator.version ||
            witness.value.isBlank()
        ) {
            return Res.Err(
                RevocationWitnessGenerationErr("witness provider returned an inconsistent witness"),
            )
        }
        return Res.Ok(witness)
    }
}
