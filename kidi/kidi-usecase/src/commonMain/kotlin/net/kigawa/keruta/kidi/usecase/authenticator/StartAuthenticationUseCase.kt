package net.kigawa.keruta.kidi.usecase.authenticator

import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.application.ApplicationRepository
import net.kigawa.keruta.kidi.domain.err.ApplicationIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.ApplicationNotFoundErr
import net.kigawa.keruta.kidi.domain.err.AuthRequestInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.RedirectUriInvalidErr
import net.kigawa.keruta.kidi.domain.session.AuthSession
import net.kigawa.keruta.kidi.domain.session.AuthSessionRepository
import net.kigawa.keruta.kidi.domain.session.AuthSessionStatus
import net.kigawa.keruta.kidi.domain.session.SessionIdGenerator
import net.kigawa.kodel.api.err.Res

/**
 * OIDC / OAuth の認証要求を受け付けて認証セッションを作成する。
 *
 * 登録アプリケーションの存在と redirect_uri の登録済みを検証し、
 * PENDING 状態のセッションを返す。このあとはユーザーの認証を
 * Verifier Network で行い、[CompleteAuthenticationUseCase] で完了させる
 * （kidi-design.md §3 の制約どおり、Authenticator は認証を確定しない）。
 */
data class StartAuthenticationInput(
    val applicationId: ApplicationId,
    val redirectUri: String,
    val state: String,
    val currentTimeMs: Long,
    val validForMs: Long = DEFAULT_VALID_FOR_MS,
) {
    companion object {
        /** セッションの既定有効期限（10分） */
        const val DEFAULT_VALID_FOR_MS: Long = 10 * 60 * 1000L
    }
}

interface StartAuthenticationUseCase {
    suspend fun execute(input: StartAuthenticationInput): Res<AuthSession, KidiErr>
}

class StartAuthenticationUseCaseImpl(
    private val applicationRepository: ApplicationRepository,
    private val authSessionRepository: AuthSessionRepository,
    private val sessionIdGenerator: SessionIdGenerator,
) : StartAuthenticationUseCase {
    override suspend fun execute(input: StartAuthenticationInput): Res<AuthSession, KidiErr> {
        if (input.applicationId.value.isBlank()) {
            return Res.Err(ApplicationIdInvalidErr())
        }
        if (input.redirectUri.isBlank() || input.state.isBlank()) {
            return Res.Err(AuthRequestInvalidErr())
        }
        if (input.validForMs <= 0) {
            return Res.Err(AuthRequestInvalidErr())
        }

        val application = when (val found = applicationRepository.find(input.applicationId)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value ?: return Res.Err(ApplicationNotFoundErr())
        }
        if (input.redirectUri !in application.redirectUris) {
            return Res.Err(RedirectUriInvalidErr())
        }

        val session = AuthSession(
            sessionId = sessionIdGenerator.generate(),
            applicationId = input.applicationId,
            redirectUri = input.redirectUri,
            state = input.state,
            status = AuthSessionStatus.PENDING,
            createdAtEpochMs = input.currentTimeMs,
            expiresAtEpochMs = input.currentTimeMs + input.validForMs,
        )
        when (val saved = authSessionRepository.save(session)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(session)
    }
}
