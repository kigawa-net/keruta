package net.kigawa.keruta.kidi.usecase.privacy

import net.kigawa.keruta.kidi.domain.consensus.EpochStore
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.PresentationChallengeExpiredErr
import net.kigawa.keruta.kidi.domain.err.PresentationChallengeNotFoundErr
import net.kigawa.keruta.kidi.domain.err.PresentationDisclosureMismatchErr
import net.kigawa.keruta.kidi.domain.err.PresentationEpochInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationKeyNotFoundErr
import net.kigawa.keruta.kidi.domain.err.PresentationProofInvalidErr
import net.kigawa.keruta.kidi.domain.privacy.AnonymousPresentation
import net.kigawa.keruta.kidi.domain.privacy.AnonymousProofVerifier
import net.kigawa.keruta.kidi.domain.privacy.PresentationChallengeRepository
import net.kigawa.keruta.kidi.domain.privacy.PresentationKeyRepository
import net.kigawa.keruta.kidi.domain.privacy.VerifiedAnonymousProof
import net.kigawa.kodel.api.err.Res

/**
 * 匿名提示の検証入力（検証者側）。
 *
 * @param presentation 端末が生成した匿名提示
 * @param currentTimeMs 現在時刻（ms）
 */
data class VerifyAnonymousPresentationInput(
    val presentation: AnonymousPresentation,
    val currentTimeMs: Long,
)

/**
 * 匿名提示を検証し、検証済み匿名証明を返す（kidi-privacy.md §4-3 手順 3）。
 *
 * チャレンジの存在・期限・現エポック一致・開示要求との一致を確認したうえで、
 * 現エポックの公開検証材料で proof を検証する。成功時にチャレンジを消費し、
 * 検証結果には主張名だけを残す（属性値は含めない）。検証に失敗した場合は
 * チャレンジを残す。
 */
interface VerifyAnonymousPresentationUseCase {
    suspend fun execute(input: VerifyAnonymousPresentationInput): Res<VerifiedAnonymousProof, KidiErr>
}

class VerifyAnonymousPresentationUseCaseImpl(
    private val challengeRepository: PresentationChallengeRepository,
    private val proofVerifier: AnonymousProofVerifier,
    private val keyRepository: PresentationKeyRepository,
    private val epochStore: EpochStore,
) : VerifyAnonymousPresentationUseCase {
    override suspend fun execute(
        input: VerifyAnonymousPresentationInput,
    ): Res<VerifiedAnonymousProof, KidiErr> {
        val presentation = input.presentation
        if (presentation.presentationId.value.isBlank()) {
            return Res.Err(PresentationChallengeNotFoundErr())
        }
        if (presentation.proof.isBlank()) {
            return Res.Err(PresentationProofInvalidErr())
        }

        val challenge = when (val found = challengeRepository.find(presentation.presentationId)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value ?: return Res.Err(PresentationChallengeNotFoundErr())
        }
        if (input.currentTimeMs >= challenge.expiresAtEpochMs) {
            return Res.Err(PresentationChallengeExpiredErr())
        }

        val currentEpoch = when (val current = epochStore.current()) {
            is Res.Err -> return current.convert()
            is Res.Ok -> current.value
        }
        if (
            presentation.epoch != currentEpoch ||
            challenge.epoch != currentEpoch ||
            presentation.epoch != challenge.epoch
        ) {
            return Res.Err(PresentationEpochInvalidErr())
        }

        val disclosedNames = presentation.disclosedClaims.map { it.name }
        val requiredNames = challenge.disclosureRequest.claimNames
        if (
            presentation.disclosedClaims.any { it.name.isBlank() || it.value.isBlank() } ||
            disclosedNames.size != disclosedNames.toSet().size ||
            disclosedNames.toSet() != requiredNames.toSet() ||
            disclosedNames.size != requiredNames.size
        ) {
            return Res.Err(PresentationDisclosureMismatchErr())
        }

        val verificationKey = when (val found = keyRepository.find(presentation.epoch)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value ?: return Res.Err(PresentationKeyNotFoundErr())
        }

        when (val verified = proofVerifier.verify(verificationKey, challenge, presentation)) {
            is Res.Err -> return Res.Err(
                PresentationProofInvalidErr(
                    verified.err.message ?: "anonymous proof is invalid",
                    verified.err,
                ),
            )
            is Res.Ok -> Unit
        }

        when (val deleted = challengeRepository.delete(challenge.presentationId)) {
            is Res.Err -> return deleted.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(
            VerifiedAnonymousProof(
                presentationId = presentation.presentationId,
                epoch = presentation.epoch,
                disclosedClaimNames = disclosedNames,
                satisfiedPredicates = challenge.disclosureRequest.predicates.map { it.name }.distinct(),
                verifiedAtEpochMs = input.currentTimeMs,
            ),
        )
    }
}
