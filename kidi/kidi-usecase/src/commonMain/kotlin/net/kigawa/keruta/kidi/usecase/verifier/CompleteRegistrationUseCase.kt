package net.kigawa.keruta.kidi.usecase.verifier

import net.kigawa.keruta.kidi.domain.err.ChallengeExpiredErr
import net.kigawa.keruta.kidi.domain.err.ChallengeNotFoundErr
import net.kigawa.keruta.kidi.domain.err.CredentialAlreadyRegisteredErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.SignatureInvalidErr
import net.kigawa.keruta.kidi.domain.verifier.ChallengeId
import net.kigawa.keruta.kidi.domain.verifier.CredentialIdDeriver
import net.kigawa.keruta.kidi.domain.verifier.PublicKeyCredential
import net.kigawa.keruta.kidi.domain.verifier.PublicKeyCredentialRepository
import net.kigawa.keruta.kidi.domain.verifier.RegistrationChallengeRepository
import net.kigawa.keruta.kidi.domain.verifier.SignatureVerifier
import net.kigawa.kodel.api.err.Res

/**
 * 公開鍵の登録完了入力。
 *
 * @param challengeId 発行済みの登録チャレンジ
 * @param signature チャレンジへの署名（所有証明）
 * @param currentTimeMs 現在時刻（ms）
 */
data class CompleteRegistrationInput(
    val challengeId: ChallengeId,
    val signature: String,
    val currentTimeMs: Long,
)

/**
 * 所有証明（署名）を検証し、公開鍵資格情報を登録する。
 *
 * 検証に成功するまで PublicKeyCredential は保存されない（kidi-identity-lifecycle.md §3-1）。
 * チャレンジは 1 回限りで、成功後に消費される。誤署名・期限切れ・再使用は失敗となる。
 */
interface CompleteRegistrationUseCase {
    suspend fun execute(input: CompleteRegistrationInput): Res<PublicKeyCredential, KidiErr>
}

class CompleteRegistrationUseCaseImpl(
    private val registrationChallengeRepository: RegistrationChallengeRepository,
    private val publicKeyCredentialRepository: PublicKeyCredentialRepository,
    private val signatureVerifier: SignatureVerifier,
    private val credentialIdDeriver: CredentialIdDeriver,
) : CompleteRegistrationUseCase {
    override suspend fun execute(input: CompleteRegistrationInput): Res<PublicKeyCredential, KidiErr> {
        if (input.challengeId.value.isBlank()) {
            return Res.Err(ChallengeNotFoundErr())
        }
        if (input.signature.isBlank()) {
            return Res.Err(SignatureInvalidErr())
        }

        val challenge = when (val found = registrationChallengeRepository.find(input.challengeId)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value ?: return Res.Err(ChallengeNotFoundErr())
        }
        if (input.currentTimeMs >= challenge.expiresAtEpochMs) {
            return Res.Err(ChallengeExpiredErr())
        }

        val credentialId = credentialIdDeriver.derive(challenge.kind, challenge.publicKey)
        when (val existing = publicKeyCredentialRepository.find(credentialId)) {
            is Res.Err -> return existing.convert()
            is Res.Ok -> if (existing.value != null) return Res.Err(CredentialAlreadyRegisteredErr())
        }

        when (
            val verified = signatureVerifier.verify(
                algorithm = challenge.algorithm,
                publicKey = challenge.publicKey,
                message = challenge.challengeId.value,
                signature = input.signature,
            )
        ) {
            is Res.Err -> return Res.Err(SignatureInvalidErr(verified.err.message ?: "signature is invalid", verified.err))
            is Res.Ok -> Unit
        }

        when (val deleted = registrationChallengeRepository.delete(challenge.challengeId)) {
            is Res.Err -> return deleted.convert()
            is Res.Ok -> Unit
        }

        val credential = PublicKeyCredential(
            credentialId = credentialId,
            kind = challenge.kind,
            algorithm = challenge.algorithm,
            publicKey = challenge.publicKey,
        )
        when (val saved = publicKeyCredentialRepository.save(credential)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(credential)
    }
}
