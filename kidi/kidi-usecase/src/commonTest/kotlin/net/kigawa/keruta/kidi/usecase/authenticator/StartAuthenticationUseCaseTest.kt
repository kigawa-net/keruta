package net.kigawa.keruta.kidi.usecase.authenticator

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.application.Application
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.err.ApplicationIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.ApplicationNotFoundErr
import net.kigawa.keruta.kidi.domain.err.AuthRequestInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.RedirectUriInvalidErr
import net.kigawa.keruta.kidi.domain.session.AuthSessionStatus
import net.kigawa.keruta.kidi.usecase.FakeApplicationRepository
import net.kigawa.keruta.kidi.usecase.FakeAuthSessionRepository
import net.kigawa.keruta.kidi.usecase.FakeSessionIdGenerator
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class StartAuthenticationUseCaseTest {

    private val applicationId = ApplicationId("app-1")
    private val redirectUri = "https://app.example.com/callback"
    private val applicationRepository = FakeApplicationRepository().apply {
        save(Application(applicationId, "App One", listOf(redirectUri))).valueOrThrow()
    }
    private val sessionRepository = FakeAuthSessionRepository()
    private val useCase = StartAuthenticationUseCaseImpl(
        applicationRepository,
        sessionRepository,
        FakeSessionIdGenerator("session-1"),
    )

    private fun input(
        applicationId: ApplicationId = this.applicationId,
        redirectUri: String = this.redirectUri,
        state: String = "state-1",
        currentTimeMs: Long = 1000000L,
        validForMs: Long = 600000L,
    ) = StartAuthenticationInput(applicationId, redirectUri, state, currentTimeMs, validForMs)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `登録済みアプリの認証要求でPENDINGセッションが作られる`() = runTest {
        val session = useCase.execute(input()).valueOrThrow()

        assertEquals("session-1", session.sessionId.value)
        assertEquals(applicationId, session.applicationId)
        assertEquals(redirectUri, session.redirectUri)
        assertEquals("state-1", session.state)
        assertEquals(AuthSessionStatus.PENDING, session.status)
        assertEquals(1000000L, session.createdAtEpochMs)
        assertEquals(1600000L, session.expiresAtEpochMs)
        assertEquals(session, sessionRepository.find(session.sessionId).valueOrThrow())
    }

    @Test
    fun `未登録アプリはエラーになる`() = runTest {
        val err = useCase.execute(input(applicationId = ApplicationId("unknown"))).errOrThrow()

        assertTrue(err is ApplicationNotFoundErr, "unexpected err: $err")
    }

    @Test
    fun `登録されていないredirectUriはエラーになる`() = runTest {
        val err = useCase.execute(input(redirectUri = "https://evil.example.com/callback")).errOrThrow()

        assertTrue(err is RedirectUriInvalidErr, "unexpected err: $err")
    }

    @Test
    fun `入力バリデーションでエラーになる`() = runTest {
        val blankApp = useCase.execute(input(applicationId = ApplicationId(""))).errOrThrow()
        assertTrue(blankApp is ApplicationIdInvalidErr, "unexpected err: $blankApp")

        val blankRedirect = useCase.execute(input(redirectUri = "")).errOrThrow()
        assertTrue(blankRedirect is AuthRequestInvalidErr, "unexpected err: $blankRedirect")

        val blankState = useCase.execute(input(state = "")).errOrThrow()
        assertTrue(blankState is AuthRequestInvalidErr, "unexpected err: $blankState")

        val negativeTtl = useCase.execute(input(validForMs = 0L)).errOrThrow()
        assertTrue(negativeTtl is AuthRequestInvalidErr, "unexpected err: $negativeTtl")
    }
}
