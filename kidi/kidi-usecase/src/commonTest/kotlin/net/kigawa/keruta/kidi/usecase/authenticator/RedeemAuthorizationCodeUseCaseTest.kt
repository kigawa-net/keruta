package net.kigawa.keruta.kidi.usecase.authenticator

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.err.AuthSessionExpiredErr
import net.kigawa.keruta.kidi.domain.err.AuthSessionNotCompletedErr
import net.kigawa.keruta.kidi.domain.err.AuthSessionNotFoundErr
import net.kigawa.keruta.kidi.domain.err.AuthorizationCodeInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.identity.SessionId
import net.kigawa.keruta.kidi.domain.jwt.SignedJwt
import net.kigawa.keruta.kidi.domain.session.AuthSession
import net.kigawa.keruta.kidi.domain.session.AuthSessionStatus
import net.kigawa.keruta.kidi.usecase.FakeAuthSessionRepository
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class RedeemAuthorizationCodeUseCaseTest {

    private val sessionId = SessionId("session-1")
    private val authorizationCode = "code-1"
    private val signedJwt = SignedJwt("signed-jwt")
    private val sessionRepository = FakeAuthSessionRepository().apply {
        save(
            AuthSession(
                sessionId = sessionId,
                applicationId = ApplicationId("app-1"),
                redirectUri = "https://app.example.com/callback",
                state = "state-1",
                status = AuthSessionStatus.COMPLETED,
                createdAtEpochMs = 1000000L,
                expiresAtEpochMs = 1600000L,
                authorizationCode = authorizationCode,
                signedJwt = signedJwt,
            ),
        ).valueOrThrow()
    }
    private val useCase = RedeemAuthorizationCodeUseCaseImpl(sessionRepository)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `認可コードをJWTに交換できる`() = runTest {
        val jwt = useCase.execute(
            RedeemAuthorizationCodeInput(authorizationCode, currentTimeMs = 1200000L),
        ).valueOrThrow()

        assertEquals("signed-jwt", jwt.value)
    }

    @Test
    fun `交換後はセッションが消費され2回目に使えない`() = runTest {
        useCase.execute(RedeemAuthorizationCodeInput(authorizationCode, 1200000L)).valueOrThrow()

        assertNull(sessionRepository.find(sessionId).valueOrThrow())

        val err = useCase.execute(RedeemAuthorizationCodeInput(authorizationCode, 1300000L)).errOrThrow()
        assertTrue(err is AuthSessionNotFoundErr, "unexpected err: $err")
    }

    @Test
    fun `未知の認可コードはエラーになる`() = runTest {
        val err = useCase.execute(RedeemAuthorizationCodeInput("unknown", 1200000L)).errOrThrow()

        assertTrue(err is AuthSessionNotFoundErr, "unexpected err: $err")
    }

    @Test
    fun `PENDINGセッションのコードは交換できない`() = runTest {
        sessionRepository.save(
            AuthSession(
                sessionId = SessionId("pending-1"),
                applicationId = ApplicationId("app-1"),
                redirectUri = "https://app.example.com/callback",
                state = "state-1",
                status = AuthSessionStatus.PENDING,
                createdAtEpochMs = 1000000L,
                expiresAtEpochMs = 1600000L,
                authorizationCode = "pending-code",
            ),
        ).valueOrThrow()

        val err = useCase.execute(RedeemAuthorizationCodeInput("pending-code", 1200000L)).errOrThrow()

        assertTrue(err is AuthSessionNotCompletedErr, "unexpected err: $err")
    }

    @Test
    fun `期限切れセッションのコードは使えない`() = runTest {
        val err = useCase.execute(RedeemAuthorizationCodeInput(authorizationCode, 1600001L)).errOrThrow()

        assertTrue(err is AuthSessionExpiredErr, "unexpected err: $err")
    }

    @Test
    fun `空の認可コードはエラーになる`() = runTest {
        val err = useCase.execute(RedeemAuthorizationCodeInput("", 1200000L)).errOrThrow()

        assertTrue(err is AuthorizationCodeInvalidErr, "unexpected err: $err")
    }
}
