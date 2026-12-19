package net.kigawa.keruta.kidi.usecase.application

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.err.ApplicationAlreadyExistsErr
import net.kigawa.keruta.kidi.domain.err.ApplicationIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.ApplicationNameInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.RedirectUriInvalidErr
import net.kigawa.keruta.kidi.usecase.FakeApplicationRepository
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class RegisterApplicationUseCaseTest {

    private val repository = FakeApplicationRepository()
    private val useCase = RegisterApplicationUseCaseImpl(repository)

    private fun input(
        applicationId: ApplicationId = ApplicationId("app-1"),
        name: String = "App One",
        redirectUris: List<String> = listOf("https://app.example.com/callback"),
    ) = RegisterApplicationInput(applicationId, name, redirectUris)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `アプリケーションが登録される`() = runTest {
        val application = useCase.execute(input()).valueOrThrow()

        assertEquals(ApplicationId("app-1"), application.applicationId)
        assertEquals("App One", application.name)
        assertEquals(listOf("https://app.example.com/callback"), application.redirectUris)
        assertEquals(application, repository.find(application.applicationId).valueOrThrow())
    }

    @Test
    fun `同じapplicationIdを二重登録できない`() = runTest {
        useCase.execute(input()).valueOrThrow()

        val err = useCase.execute(input(name = "Other")).errOrThrow()

        assertTrue(err is ApplicationAlreadyExistsErr, "unexpected err: $err")
    }

    @Test
    fun `空のapplicationIdはエラーになる`() = runTest {
        val err = useCase.execute(input(applicationId = ApplicationId(""))).errOrThrow()

        assertTrue(err is ApplicationIdInvalidErr, "unexpected err: $err")
    }

    @Test
    fun `空のnameはエラーになる`() = runTest {
        val err = useCase.execute(input(name = " ")).errOrThrow()

        assertTrue(err is ApplicationNameInvalidErr, "unexpected err: $err")
    }

    @Test
    fun `redirectUrisが空はエラーになる`() = runTest {
        val err = useCase.execute(input(redirectUris = emptyList())).errOrThrow()

        assertTrue(err is RedirectUriInvalidErr, "unexpected err: $err")
    }
}
