package net.kigawa.keruta.kidi.usecase.verifier

import net.kigawa.keruta.kidi.domain.err.ChallengeValidityInvalidErr
import net.kigawa.keruta.kidi.domain.err.CredentialIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.CredentialNotFoundErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.verifier.AuthChallenge
import net.kigawa.keruta.kidi.domain.verifier.AuthChallengeRepository
import net.kigawa.keruta.kidi.domain.verifier.ChallengeIdGenerator
import net.kigawa.keruta.kidi.domain.verifier.PublicKeyCredentialRepository
import net.kigawa.kodel.api.err.Res

/**
 * 署名応答方式の認証開始入力。
 *
 * @param credentialId 登録済みの認証情報の識別子
 * @param currentTimeMs 現在時刻（ms）
 * @param validForMs チャレンジの有効期限（ms）
 */
data class StartSignatureAuthInput(
    val credentialId: String,
    val currentTimeMs: Long,
    val validForMs: Long = DEFAULT_VALID_FOR_MS,
) {
    companion object {
        /** 認証チャレンジの既定有効期限（5分） */
        const val DEFAULT_VALID_FOR_MS: Long = 5 * 60 * 1000L
    }
}

/**
 * 署名応答方式の認証チャレンジを発行する。
 *
 * 登録済み公開鍵の存在を確認したうえで [AuthChallenge] を発行する。
 * ユーザーは challengeId に登録済みの秘密鍵で署名し、
 * [VerifySignatureAuthUseCase] で検証される（kidi-design.md §6）。
 */
interface StartSignatureAuthUseCase {
    suspend fun execute(input: StartSignatureAuthInput): Res<AuthChallenge, KidiErr>
}

class StartSignatureAuthUseCaseImpl(
    private val publicKeyCredentialRepository: PublicKeyCredentialRepository,
    private val authChallengeRepository: AuthChallengeRepository,
    private val challengeIdGenerator: ChallengeIdGenerator,
) : StartSignatureAuthUseCase {
    override suspend fun execute(input: StartSignatureAuthInput): Res<AuthChallenge, KidiErr> {
        if (input.credentialId.isBlank()) {
            return Res.Err(CredentialIdInvalidErr())
        }
        if (input.validForMs <= 0) {
            return Res.Err(ChallengeValidityInvalidErr())
        }

        val credential = when (val found = publicKeyCredentialRepository.find(input.credentialId)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value ?: return Res.Err(CredentialNotFoundErr())
        }

        val challenge = AuthChallenge(
            challengeId = challengeIdGenerator.generate(),
            credentialId = credential.credentialId,
            kind = credential.kind,
            expiresAtEpochMs = input.currentTimeMs + input.validForMs,
        )
        when (val saved = authChallengeRepository.save(challenge)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(challenge)
    }
}
