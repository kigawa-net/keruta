package net.kigawa.keruta.kidi.usecase.authenticator

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.err.AuthSessionExpiredErr
import net.kigawa.keruta.kidi.domain.err.AuthSessionNotFoundErr
import net.kigawa.keruta.kidi.domain.err.AuthSessionNotPendingErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.SessionIdInvalidErr
import net.kigawa.keruta.kidi.domain.identity.SessionId
import net.kigawa.keruta.kidi.domain.jwt.SignedJwt
import net.kigawa.keruta.kidi.domain.session.AuthSession
import net.kigawa.keruta.kidi.domain.session.AuthSessionStatus
import net.kigawa.keruta.kidi.usecase.FakeAuthSessionRepository
import net.kigawa.keruta.kidi.usecase.FakeAuthorizationCodeGenerator
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class CompleteAuthenticationUseCaseTest {

    private val sessionId = SessionId("session-1")
    private val signedJwt = SignedJwt("signed-jwt")
    private val sessionRepository = FakeAuthSessionRepository().apply {
        save(
            AuthSession(
                sessionId = sessionId,
                applicationId = ApplicationId("app-1"),
                redirectUri = "https://app.example.com/callback",
                state = "state-1",
                status = AuthSessionStatus.PENDING,
                createdAtEpochMs = 1000000L,
                expiresAtEpochMs = 1600000L,
            ),
        ).valueOrThrow()
    }
    private val useCase = CompleteAuthenticationUseCaseImpl(
        sessionRepository,
        FakeAuthorizationCodeGenerator("code-1"),
    )

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `セッションがCOMPLETEDになりJWTと認可コードが格納される`() = runTest {
        val completed = useCase.execute(
            CompleteAuthenticationInput(sessionId, signedJwt, currentTimeMs = 1200000L),
        ).valueOrThrow()

        assertEquals(AuthSessionStatus.COMPLETED, completed.status)
        assertEquals("code-1", completed.authorizationCode)
        assertEquals(signedJwt, completed.signedJwt)
        assertEquals(completed, sessionRepository.find(sessionId).valueOrThrow())
    }

    @Test
    fun `存在しないセッションはエラーになる`() = runTest {
        val err = useCase.execute(
            CompleteAuthenticationInput(SessionId("unknown"), signedJwt, 1200000L),
        ).errOrThrow()

        assertTrue(err is AuthSessionNotFoundErr, "unexpected err: $err")
    }

    @Test
    fun `期限切れセッションはエラーになる`() = runTest {
        val err = useCase.execute(
            CompleteAuthenticationInput(sessionId, signedJwt, currentTimeMs = 1600001L),
        ).errOrThrow()

        assertTrue(err is AuthSessionExpiredErr, "unexpected err: $err")
    }

    @Test
    fun `PENDING以外への完了はエラーになる`() = runTest {
        useCase.execute(CompleteAuthenticationInput(sessionId, signedJwt, 1200000L)).valueOrThrow()

        val err = useCase.execute(
            CompleteAuthenticationInput(sessionId, signedJwt, 1300000L),
        ).errOrThrow()

        assertTrue(err is AuthSessionNotPendingErr, "unexpected err: $err")
    }

    @Test
    fun `空のsessionIdはエラーになる`() = runTest {
        val err = useCase.execute(
            CompleteAuthenticationInput(SessionId(""), signedJwt, 1200000L),
        ).errOrThrow()

        assertTrue(err is SessionIdInvalidErr, "unexpected err: $err")
    }
}
