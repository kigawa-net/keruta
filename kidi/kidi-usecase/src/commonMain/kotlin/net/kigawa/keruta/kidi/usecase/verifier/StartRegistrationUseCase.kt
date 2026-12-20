package net.kigawa.keruta.kidi.usecase.verifier

import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.err.ChallengeValidityInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.PublicKeyInvalidErr
import net.kigawa.keruta.kidi.domain.err.VerifierKindUnsupportedErr
import net.kigawa.keruta.kidi.domain.verifier.ChallengeIdGenerator
import net.kigawa.keruta.kidi.domain.verifier.RegistrationChallenge
import net.kigawa.keruta.kidi.domain.verifier.RegistrationChallengeRepository
import net.kigawa.kodel.api.err.Res

/**
 * 公開鍵の登録開始入力。
 *
 * @param kind 認証手段の種類（PUBLIC_KEY / PASSKEY）
 * @param algorithm 署名アルゴリズム（例: "EdDSA", "ES256"）
 * @param publicKey 登録予定の公開鍵（公開検証材料）
 * @param currentTimeMs 現在時刻（ms）
 * @param validForMs 所有証明の有効期限（ms）
 */
data class StartRegistrationInput(
    val kind: CredentialKind,
    val algorithm: String,
    val publicKey: String,
    val currentTimeMs: Long,
    val validForMs: Long = DEFAULT_VALID_FOR_MS,
) {
    companion object {
        /** 登録チャレンジの既定有効期限（10分） */
        const val DEFAULT_VALID_FOR_MS: Long = 10 * 60 * 1000L
    }
}

/**
 * 公開鍵の登録チャレンジを発行する。
 *
 * 登録は「公開鍵 + 所有証明（署名）」で行う（kidi-identity-lifecycle.md §3-1 の
 * セットアップに相当）。この段階では PublicKeyCredential には保存せず、
 * [RegistrationChallenge] を発行するだけに留める。
 * 所有証明の完了は [CompleteRegistrationUseCase] が担う。
 */
interface StartRegistrationUseCase {
    suspend fun execute(input: StartRegistrationInput): Res<RegistrationChallenge, KidiErr>
}

class StartRegistrationUseCaseImpl(
    private val registrationChallengeRepository: RegistrationChallengeRepository,
    private val challengeIdGenerator: ChallengeIdGenerator,
) : StartRegistrationUseCase {
    override suspend fun execute(input: StartRegistrationInput): Res<RegistrationChallenge, KidiErr> {
        if (input.kind !in SUPPORTED_KINDS) {
            return Res.Err(VerifierKindUnsupportedErr(input.kind))
        }
        if (input.algorithm.isBlank() || input.publicKey.isBlank()) {
            return Res.Err(PublicKeyInvalidErr())
        }
        if (input.validForMs <= 0) {
            return Res.Err(ChallengeValidityInvalidErr())
        }

        val challenge = RegistrationChallenge(
            challengeId = challengeIdGenerator.generate(),
            kind = input.kind,
            algorithm = input.algorithm.trim(),
            publicKey = input.publicKey.trim(),
            expiresAtEpochMs = input.currentTimeMs + input.validForMs,
        )
        when (val saved = registrationChallengeRepository.save(challenge)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(challenge)
    }

    private companion object {
        /** 署名応答方式の認証手段 */
        val SUPPORTED_KINDS: Set<CredentialKind> = setOf(CredentialKind.PUBLIC_KEY, CredentialKind.PASSKEY)
    }
}
