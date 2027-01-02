package net.kigawa.keruta.kidi.usecase.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.PresentationDisclosureInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationDisclosureMismatchErr
import net.kigawa.keruta.kidi.domain.err.PresentationEpochInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationPredicateInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationPredicateUnsatisfiedErr
import net.kigawa.keruta.kidi.domain.err.PresentationProofInvalidErr
import net.kigawa.keruta.kidi.domain.err.RevocationWitnessInvalidErr
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredential
import net.kigawa.keruta.kidi.domain.privacy.AnonymousPresentation
import net.kigawa.keruta.kidi.domain.privacy.AnonymousProofGenerator
import net.kigawa.keruta.kidi.domain.privacy.AttributeClaim
import net.kigawa.keruta.kidi.domain.privacy.PresentationChallenge
import net.kigawa.keruta.kidi.domain.privacy.RevocationWitness
import net.kigawa.keruta.kidi.domain.privacy.isSatisfiedBy
import net.kigawa.keruta.kidi.domain.privacy.isWellFormed
import net.kigawa.kodel.api.err.Res

/**
 * 匿名提示の生成入力（端末側）。
 *
 * @param credential 端末が保持する匿名資格情報
 * @param challenge 調整ノードから受け取った提示チャレンジ
 * @param revocationWitness 現在の失効アキュムレータに対する非会員 witness
 */
data class CreateAnonymousPresentationInput(
    val credential: AnonymousCredential,
    val challenge: PresentationChallenge,
    val revocationWitness: RevocationWitness,
)

/**
 * 匿名資格情報から匿名提示を生成する（kidi-privacy.md §4-3 手順 2）。
 *
 * チャレンジと同じエポックの資格情報だけを使い、開示するのは要求された主張名のみ。
 * 要求された主張を資格情報が持たない場合は開示せずエラーにする。資格情報の秘密や
 * 要求外の主張は提示（[AnonymousPresentation]）に含めない。
 */
interface CreateAnonymousPresentationUseCase {
    suspend fun execute(input: CreateAnonymousPresentationInput): Res<AnonymousPresentation, KidiErr>
}

class CreateAnonymousPresentationUseCaseImpl(
    private val proofGenerator: AnonymousProofGenerator,
) : CreateAnonymousPresentationUseCase {
    override suspend fun execute(input: CreateAnonymousPresentationInput): Res<AnonymousPresentation, KidiErr> {
        val credential = input.credential
        val challenge = input.challenge
        if (credential.epoch != challenge.epoch) {
            return Res.Err(PresentationEpochInvalidErr())
        }
        if (credential.credentialSecret.isBlank()) {
            return Res.Err(PresentationProofInvalidErr("credential secret must not be blank"))
        }
        val witness = input.revocationWitness
        if (witness.epoch != challenge.epoch || witness.version < 0 || witness.value.isBlank()) {
            return Res.Err(RevocationWitnessInvalidErr())
        }

        val available = mutableMapOf<String, String>()
        for (claim in credential.claims) {
            if (claim.name.isBlank() || claim.value.isBlank()) {
                return Res.Err(PresentationDisclosureInvalidErr())
            }
            if (available.containsKey(claim.name)) {
                return Res.Err(PresentationDisclosureInvalidErr())
            }
            available[claim.name] = claim.value
        }

        val requiredNames = challenge.disclosureRequest.claimNames
        if (requiredNames.any { it.isBlank() } || requiredNames.size != requiredNames.toSet().size) {
            return Res.Err(PresentationDisclosureInvalidErr())
        }

        val disclosed = mutableListOf<AttributeClaim>()
        for (name in requiredNames) {
            val value = available[name] ?: return Res.Err(PresentationDisclosureMismatchErr())
            disclosed += AttributeClaim(name = name, value = value)
        }

        for (predicate in challenge.disclosureRequest.predicates) {
            if (!predicate.isWellFormed()) {
                return Res.Err(PresentationPredicateInvalidErr())
            }
            val claim = available[predicate.name]?.let { AttributeClaim(name = predicate.name, value = it) }
            if (!predicate.isSatisfiedBy(claim)) {
                return Res.Err(PresentationPredicateUnsatisfiedErr())
            }
        }

        val proof = when (val generated = proofGenerator.generateProof(credential, challenge, disclosed, witness)) {
            is Res.Err -> return generated.convert()
            is Res.Ok -> generated.value
        }
        if (proof.isBlank()) {
            return Res.Err(PresentationProofInvalidErr("anonymous proof must not be blank"))
        }

        return Res.Ok(
            AnonymousPresentation(
                presentationId = challenge.presentationId,
                epoch = credential.epoch,
                proof = proof,
                disclosedClaims = disclosed,
            ),
        )
    }
}
