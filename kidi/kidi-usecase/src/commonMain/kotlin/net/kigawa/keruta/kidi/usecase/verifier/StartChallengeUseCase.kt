package net.kigawa.keruta.kidi.usecase.verifier

import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.err.ChallengeDispatchErr
import net.kigawa.keruta.kidi.domain.err.ChallengeValidityInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.VerifierKindUnsupportedErr
import net.kigawa.keruta.kidi.domain.err.VerifierTargetInvalidErr
import net.kigawa.keruta.kidi.domain.verifier.Challenge
import net.kigawa.keruta.kidi.domain.verifier.ChallengeCodeGenerator
import net.kigawa.keruta.kidi.domain.verifier.ChallengeCodeHasher
import net.kigawa.keruta.kidi.domain.verifier.ChallengeDispatcher
import net.kigawa.keruta.kidi.domain.verifier.ChallengeIdGenerator
import net.kigawa.keruta.kidi.domain.verifier.ChallengeRepository
import net.kigawa.keruta.kidi.domain.verifier.CredentialIdDeriver
import net.kigawa.kodel.api.err.Res

/**
 * 認証チャレンジの発行入力。
 *
 * @param kind 認証手段の種類（EMAIL / OTP）
 * @param destination コードの配信先（属性値）。永続状態には残さない
 * @param currentTimeMs 現在時刻（ms）
 * @param validForMs チャレンジの有効期限（ms）
 */
data class StartChallengeInput(
    val kind: CredentialKind,
    val destination: String,
    val currentTimeMs: Long,
    val validForMs: Long = DEFAULT_VALID_FOR_MS,
) {
    companion object {
        /** チャレンジの既定有効期限（5分） */
        const val DEFAULT_VALID_FOR_MS: Long = 5 * 60 * 1000L
    }
}

/**
 * 認証チャレンジを発行する。
 *
 * 属性から credentialId を導出し、コードを生成して配信する
 * （kidi-design.md §6・§12）。**コードの平文は戻り値・永続状態のどちらにも
 * 含めず**、ユーザーへは dispatcher 経由でのみ届く。
 * Phase 6-1 は email / OTP（コード応答方式）のみ対応する。
 */
interface StartChallengeUseCase {
    suspend fun execute(input: StartChallengeInput): Res<Challenge, KidiErr>
}

class StartChallengeUseCaseImpl(
    private val challengeRepository: ChallengeRepository,
    private val challengeDispatcher: ChallengeDispatcher,
    private val challengeCodeGenerator: ChallengeCodeGenerator,
    private val challengeCodeHasher: ChallengeCodeHasher,
    private val credentialIdDeriver: CredentialIdDeriver,
    private val challengeIdGenerator: ChallengeIdGenerator,
) : StartChallengeUseCase {
    override suspend fun execute(input: StartChallengeInput): Res<Challenge, KidiErr> {
        if (input.kind !in SUPPORTED_KINDS) {
            return Res.Err(VerifierKindUnsupportedErr(input.kind))
        }
        val destination = input.destination.trim()
        if (destination.isEmpty()) {
            return Res.Err(VerifierTargetInvalidErr())
        }
        if (input.validForMs <= 0) {
            return Res.Err(ChallengeValidityInvalidErr())
        }

        val credentialId = credentialIdDeriver.derive(input.kind, destination.lowercase())
        val code = challengeCodeGenerator.generate()
        val challenge = Challenge(
            challengeId = challengeIdGenerator.generate(),
            credentialId = credentialId,
            kind = input.kind,
            codeHash = challengeCodeHasher.hash(code),
            expiresAtEpochMs = input.currentTimeMs + input.validForMs,
        )

        when (val saved = challengeRepository.save(challenge)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }
        when (val dispatched = challengeDispatcher.dispatch(input.kind, destination, code)) {
            is Res.Err -> {
                // 配信に失敗したチャレンジは使えないため取り消す
                challengeRepository.delete(challenge.challengeId)
                return Res.Err(ChallengeDispatchErr(dispatched.err.message ?: "challenge dispatch failed", dispatched.err))
            }
            is Res.Ok -> Unit
        }

        return Res.Ok(challenge)
    }

    private companion object {
        /** Phase 6-1 で対応するコード応答方式の認証手段 */
        val SUPPORTED_KINDS: Set<CredentialKind> = setOf(CredentialKind.EMAIL, CredentialKind.OTP)
    }
}
