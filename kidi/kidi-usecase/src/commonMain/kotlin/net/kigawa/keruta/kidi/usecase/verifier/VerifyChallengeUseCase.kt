package net.kigawa.keruta.kidi.usecase.verifier

import net.kigawa.keruta.kidi.domain.err.ChallengeCodeInvalidErr
import net.kigawa.keruta.kidi.domain.err.ChallengeExpiredErr
import net.kigawa.keruta.kidi.domain.err.ChallengeNotFoundErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.verifier.AuthenticationProof
import net.kigawa.keruta.kidi.domain.verifier.ChallengeCodeHasher
import net.kigawa.keruta.kidi.domain.verifier.ChallengeId
import net.kigawa.keruta.kidi.domain.verifier.ChallengeRepository
import net.kigawa.kodel.api.err.Res

/**
 * チャレンジの検証入力。
 *
 * @param challengeId 発行済みチャレンジの識別子
 * @param code ユーザーが入力したコード
 * @param currentTimeMs 現在時刻（ms）
 */
data class VerifyChallengeInput(
    val challengeId: ChallengeId,
    val code: String,
    val currentTimeMs: Long,
)

/**
 * チャレンジの応答コードを検証し、認証証明を発行する。
 *
 * チャレンジは 1 回限りで、検証成功後に削除（消費）される。
 * 期限切れ・誤コード・再使用は失敗となり、認証証明は発行されない
 * （kidi-protocols.md §2-3 の「各署名者の検証」に対応する前提処理）。
 */
interface VerifyChallengeUseCase {
    suspend fun execute(input: VerifyChallengeInput): Res<AuthenticationProof, KidiErr>
}

class VerifyChallengeUseCaseImpl(
    private val challengeRepository: ChallengeRepository,
    private val challengeCodeHasher: ChallengeCodeHasher,
) : VerifyChallengeUseCase {
    override suspend fun execute(input: VerifyChallengeInput): Res<AuthenticationProof, KidiErr> {
        if (input.challengeId.value.isBlank()) {
            return Res.Err(ChallengeNotFoundErr())
        }
        if (input.code.isBlank()) {
            return Res.Err(ChallengeCodeInvalidErr())
        }

        val challenge = when (val found = challengeRepository.find(input.challengeId)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value ?: return Res.Err(ChallengeNotFoundErr())
        }
        if (input.currentTimeMs >= challenge.expiresAtEpochMs) {
            return Res.Err(ChallengeExpiredErr())
        }
        if (challengeCodeHasher.hash(input.code) != challenge.codeHash) {
            return Res.Err(ChallengeCodeInvalidErr())
        }

        when (val deleted = challengeRepository.delete(challenge.challengeId)) {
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
