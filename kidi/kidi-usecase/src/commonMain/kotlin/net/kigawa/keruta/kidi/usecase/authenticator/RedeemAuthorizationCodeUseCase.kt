package net.kigawa.keruta.kidi.usecase.authenticator

import net.kigawa.keruta.kidi.domain.err.AuthSessionExpiredErr
import net.kigawa.keruta.kidi.domain.err.AuthSessionNotCompletedErr
import net.kigawa.keruta.kidi.domain.err.AuthSessionNotFoundErr
import net.kigawa.keruta.kidi.domain.err.AuthorizationCodeInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.jwt.SignedJwt
import net.kigawa.keruta.kidi.domain.session.AuthSessionRepository
import net.kigawa.keruta.kidi.domain.session.AuthSessionStatus
import net.kigawa.kodel.api.err.Res

/**
 * 認可コードを JWT に交換する（OAuth のトークンエンドポイントに相当）。
 *
 * 1回限りで、交換後にセッションは削除される（リプレイ防止）。
 * 返す JWT は Verifier Network が発行したものであり、Authenticator は
 * 受け渡しのみを行う（kidi-design.md §3 の制約）。
 */
data class RedeemAuthorizationCodeInput(
    val authorizationCode: String,
    val currentTimeMs: Long,
)

interface RedeemAuthorizationCodeUseCase {
    suspend fun execute(input: RedeemAuthorizationCodeInput): Res<SignedJwt, KidiErr>
}

class RedeemAuthorizationCodeUseCaseImpl(
    private val authSessionRepository: AuthSessionRepository,
) : RedeemAuthorizationCodeUseCase {
    override suspend fun execute(input: RedeemAuthorizationCodeInput): Res<SignedJwt, KidiErr> {
        if (input.authorizationCode.isBlank()) {
            return Res.Err(AuthorizationCodeInvalidErr())
        }

        val session = when (val found = authSessionRepository.findByAuthorizationCode(input.authorizationCode)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value ?: return Res.Err(AuthSessionNotFoundErr())
        }
        if (input.currentTimeMs > session.expiresAtEpochMs) {
            when (val deleted = authSessionRepository.delete(session.sessionId)) {
                is Res.Err -> return deleted.convert()
                is Res.Ok -> Unit
            }
            return Res.Err(AuthSessionExpiredErr())
        }
        val jwt = session.signedJwt
        if (session.status != AuthSessionStatus.COMPLETED || jwt == null) {
            return Res.Err(AuthSessionNotCompletedErr())
        }

        // 1回限りの交換: 使用済みのセッションは削除してリプレイを防ぐ
        when (val deleted = authSessionRepository.delete(session.sessionId)) {
            is Res.Err -> return deleted.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(jwt)
    }
}
