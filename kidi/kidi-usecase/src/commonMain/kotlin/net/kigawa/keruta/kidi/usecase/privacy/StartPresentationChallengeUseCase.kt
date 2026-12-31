package net.kigawa.keruta.kidi.usecase.privacy

import net.kigawa.keruta.kidi.domain.consensus.EpochStore
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.PresentationContextInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationDisclosureInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationPredicateInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationValidityInvalidErr
import net.kigawa.keruta.kidi.domain.privacy.DisclosureRequest
import net.kigawa.keruta.kidi.domain.privacy.PresentationChallenge
import net.kigawa.keruta.kidi.domain.privacy.PresentationChallengeRepository
import net.kigawa.keruta.kidi.domain.privacy.PresentationContext
import net.kigawa.keruta.kidi.domain.privacy.PresentationIdGenerator
import net.kigawa.keruta.kidi.domain.privacy.PresentationNonceGenerator
import net.kigawa.keruta.kidi.domain.privacy.isWellFormed
import net.kigawa.kodel.api.err.Res

/**
 * 提示チャレンジの発行入力。
 *
 * @param context 束縛するリクエストの文脈（audience / requestDigest）
 * @param disclosureRequest 開示を要求する主張名
 * @param currentTimeMs 現在時刻（ms）
 * @param validForMs 有効期間（ms）
 */
data class StartPresentationChallengeInput(
    val context: PresentationContext,
    val disclosureRequest: DisclosureRequest,
    val currentTimeMs: Long,
    val validForMs: Long,
)

/**
 * 1 回限りの匿名提示チャレンジを発行する（kidi-privacy.md §4-3 手順 1）。
 *
 * 現エポックを取得し、新しい提示識別子・使い捨て乱数でチャレンジを作って
 * 揮発的なリポジトリへ保存する。チャレンジに属性値や credentialId は含めない。
 */
interface StartPresentationChallengeUseCase {
    suspend fun execute(input: StartPresentationChallengeInput): Res<PresentationChallenge, KidiErr>
}

class StartPresentationChallengeUseCaseImpl(
    private val challengeRepository: PresentationChallengeRepository,
    private val presentationIdGenerator: PresentationIdGenerator,
    private val presentationNonceGenerator: PresentationNonceGenerator,
    private val epochStore: EpochStore,
) : StartPresentationChallengeUseCase {
    override suspend fun execute(
        input: StartPresentationChallengeInput,
    ): Res<PresentationChallenge, KidiErr> {
        if (input.context.audience.value.isBlank() || input.context.requestDigest.isBlank()) {
            return Res.Err(PresentationContextInvalidErr())
        }
        val claimNames = input.disclosureRequest.claimNames
        if (claimNames.any { it.isBlank() } || claimNames.size != claimNames.toSet().size) {
            return Res.Err(PresentationDisclosureInvalidErr())
        }
        val predicates = input.disclosureRequest.predicates
        if (predicates.any { !it.isWellFormed() }) {
            return Res.Err(PresentationPredicateInvalidErr())
        }
        val predicateKeys = predicates.map { it.name to it.operator }
        if (predicateKeys.size != predicateKeys.toSet().size) {
            return Res.Err(PresentationPredicateInvalidErr())
        }
        if (input.validForMs <= 0) {
            return Res.Err(PresentationValidityInvalidErr())
        }

        val epoch = when (val current = epochStore.current()) {
            is Res.Err -> return current.convert()
            is Res.Ok -> current.value
        }

        val challenge = PresentationChallenge(
            presentationId = presentationIdGenerator.generate(),
            nonce = presentationNonceGenerator.generate(),
            context = input.context,
            disclosureRequest = input.disclosureRequest,
            epoch = epoch,
            expiresAtEpochMs = input.currentTimeMs + input.validForMs,
        )
        when (val saved = challengeRepository.save(challenge)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }
        return Res.Ok(challenge)
    }
}
