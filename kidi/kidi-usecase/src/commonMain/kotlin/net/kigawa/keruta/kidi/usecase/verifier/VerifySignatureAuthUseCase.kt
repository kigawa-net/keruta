package net.kigawa.keruta.kidi.usecase.verifier

import net.kigawa.keruta.kidi.domain.err.ChallengeExpiredErr
import net.kigawa.keruta.kidi.domain.err.ChallengeNotFoundErr
import net.kigawa.keruta.kidi.domain.err.CredentialNotFoundErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.SignatureInvalidErr
import net.kigawa.keruta.kidi.domain.verifier.AuthChallengeRepository
import net.kigawa.keruta.kidi.domain.verifier.AuthenticationProof
import net.kigawa.keruta.kidi.domain.verifier.ChallengeId
import net.kigawa.keruta.kidi.domain.verifier.PublicKeyCredentialRepository
import net.kigawa.keruta.kidi.domain.verifier.SignatureVerifier
import net.kigawa.kodel.api.err.Res

/**
 * 署名応答の検証入力。
 *
 * @param challengeId 発行済みの認証チャレンジ
 * @param signature チャレンジへの署名
 * @param currentTimeMs 現在時刻（ms）
 */
data class VerifySignatureAuthInput(
    val challengeId: ChallengeId,
    val signature: String,
    val currentTimeMs: Long,
)

/**
 * チャレンジへの署名を検証し、認証証明を発行する。
 *
 * 検証は登録済み PublicKeyCredential の公開鍵で行う。認証情報が失効・削除
 * されている場合は証明を発行しない。チャレンジは 1 回限りで、成功後に消費される。
 */
interface VerifySignatureAuthUseCase {
    suspend fun execute(input: VerifySignatureAuthInput): Res<AuthenticationProof, KidiErr>
}

class VerifySignatureAuthUseCaseImpl(
    private val authChallengeRepository: AuthChallengeRepository,
    private val publicKeyCredentialRepository: PublicKeyCredentialRepository,
    private val signatureVerifier: SignatureVerifier,
) : VerifySignatureAuthUseCase {
    override suspend fun execute(input: VerifySignatureAuthInput): Res<AuthenticationProof, KidiErr> {
        if (input.challengeId.value.isBlank()) {
            return Res.Err(ChallengeNotFoundErr())
        }
        if (input.signature.isBlank()) {
            return Res.Err(SignatureInvalidErr())
        }

        val challenge = when (val found = authChallengeRepository.find(input.challengeId)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value ?: return Res.Err(ChallengeNotFoundErr())
        }
        if (input.currentTimeMs >= challenge.expiresAtEpochMs) {
            return Res.Err(ChallengeExpiredErr())
        }

        val credential = when (val found = publicKeyCredentialRepository.find(challenge.credentialId)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value ?: return Res.Err(CredentialNotFoundErr())
        }

        when (
            val verified = signatureVerifier.verify(
                algorithm = credential.algorithm,
                publicKey = credential.publicKey,
                message = challenge.challengeId.value,
                signature = input.signature,
            )
        ) {
            is Res.Err -> return Res.Err(SignatureInvalidErr(verified.err.message ?: "signature is invalid", verified.err))
            is Res.Ok -> Unit
        }

        when (val deleted = authChallengeRepository.delete(challenge.challengeId)) {
            is Res.Err -> return deleted.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(
            AuthenticationProof(
                credentialId = challenge.credentialId,
                kind = challenge.kind,
                issuedAtEpochMs = input.currentTimeMs,
            ),
        )
    }
}
