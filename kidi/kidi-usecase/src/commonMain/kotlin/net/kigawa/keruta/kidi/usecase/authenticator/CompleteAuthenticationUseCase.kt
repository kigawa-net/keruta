package net.kigawa.keruta.kidi.usecase.authenticator

import net.kigawa.keruta.kidi.domain.err.AuthSessionExpiredErr
import net.kigawa.keruta.kidi.domain.err.AuthSessionNotFoundErr
import net.kigawa.keruta.kidi.domain.err.AuthSessionNotPendingErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.SessionIdInvalidErr
import net.kigawa.keruta.kidi.domain.identity.SessionId
import net.kigawa.keruta.kidi.domain.jwt.SignedJwt
import net.kigawa.keruta.kidi.domain.session.AuthSession
import net.kigawa.keruta.kidi.domain.session.AuthSessionRepository
import net.kigawa.keruta.kidi.domain.session.AuthSessionStatus
import net.kigawa.keruta.kidi.domain.session.AuthorizationCodeGenerator
import net.kigawa.kodel.api.err.Res

/**
 * 認証完了を処理する。
 *
 * Verifier Network で認証が完了し、JWT が Authenticator に渡ってきたことを
 * セッションに記録する。JWT の発行は Verifier Network の責務であり、
 * 本ユースケースは受け取った [SignedJwt] を格納するだけである
 * （kidi-design.md §3 の制約「JWT を発行できない」）。
 * 同時に1回限りの認可コードを発行し、アプリケーションへのリダイレクトで使う。
 */
data class CompleteAuthenticationInput(
    val sessionId: SessionId,
    val signedJwt: SignedJwt,
    val currentTimeMs: Long,
)

interface CompleteAuthenticationUseCase {
    suspend fun execute(input: CompleteAuthenticationInput): Res<AuthSession, KidiErr>
}

class CompleteAuthenticationUseCaseImpl(
    private val authSessionRepository: AuthSessionRepository,
    private val authorizationCodeGenerator: AuthorizationCodeGenerator,
) : CompleteAuthenticationUseCase {
    override suspend fun execute(input: CompleteAuthenticationInput): Res<AuthSession, KidiErr> {
        if (input.sessionId.value.isBlank()) {
            return Res.Err(SessionIdInvalidErr())
        }

        val session = when (val found = authSessionRepository.find(input.sessionId)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value ?: return Res.Err(AuthSessionNotFoundErr())
        }
        if (input.currentTimeMs > session.expiresAtEpochMs) {
            return Res.Err(AuthSessionExpiredErr())
        }
        if (session.status != AuthSessionStatus.PENDING) {
            return Res.Err(AuthSessionNotPendingErr())
        }

        val completed = session.copy(
            status = AuthSessionStatus.COMPLETED,
            authorizationCode = authorizationCodeGenerator.generate(),
            signedJwt = input.signedJwt,
        )
        when (val saved = authSessionRepository.save(completed)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(completed)
    }
}
