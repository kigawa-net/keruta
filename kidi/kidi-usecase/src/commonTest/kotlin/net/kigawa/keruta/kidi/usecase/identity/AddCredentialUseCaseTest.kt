package net.kigawa.keruta.kidi.usecase.identity

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.credential.CredentialReference
import net.kigawa.keruta.kidi.domain.err.CredentialAlreadyRegisteredErr
import net.kigawa.keruta.kidi.domain.err.CredentialIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.GlobalIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.IdentityNotFoundErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.identity.GlobalId
import net.kigawa.keruta.kidi.domain.identity.Identity
import net.kigawa.keruta.kidi.domain.identity.IdentityKind
import net.kigawa.keruta.kidi.usecase.FakeIdentityRepository
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class AddCredentialUseCaseTest {

    private val globalId = GlobalId("global-1")
    private val repository = FakeIdentityRepository()
    private val useCase = AddCredentialUseCaseImpl(repository)

    private fun seed() {
        repository.save(
            Identity(globalId = globalId, kind = IdentityKind.USER),
        ).valueOrThrow()
    }

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `Credentialが追加される`() = runTest {
        seed()

        val updated = useCase.execute(
            AddCredentialInput(globalId, CredentialKind.EMAIL, "cred-1"),
        ).valueOrThrow()

        assertEquals(1, updated.credentials.size)
        assertEquals(CredentialReference(CredentialKind.EMAIL, "cred-1"), updated.credentials[0])
        assertEquals(updated, repository.find(globalId).valueOrThrow())
    }

    @Test
    fun `複数のCredentialを追加できる`() = runTest {
        seed()
        useCase.execute(AddCredentialInput(globalId, CredentialKind.EMAIL, "cred-1")).valueOrThrow()

        val updated = useCase.execute(
            AddCredentialInput(globalId, CredentialKind.PASSKEY, "cred-2"),
        ).valueOrThrow()

        assertEquals(2, updated.credentials.size)
    }

    @Test
    fun `同じcredentialIdを二重登録できない`() = runTest {
        seed()
        useCase.execute(AddCredentialInput(globalId, CredentialKind.EMAIL, "cred-1")).valueOrThrow()

        val err = useCase.execute(
            AddCredentialInput(globalId, CredentialKind.PASSKEY, "cred-1"),
        ).errOrThrow()

        assertTrue(err is CredentialAlreadyRegisteredErr, "unexpected err: $err")
    }

    @Test
    fun `存在しないIdentityには追加できない`() = runTest {
        val err = useCase.execute(
            AddCredentialInput(GlobalId("unknown"), CredentialKind.EMAIL, "cred-1"),
        ).errOrThrow()

        assertTrue(err is IdentityNotFoundErr, "unexpected err: $err")
    }

    @Test
    fun `空のGlobalIdはエラーになる`() = runTest {
        val err = useCase.execute(
            AddCredentialInput(GlobalId(""), CredentialKind.EMAIL, "cred-1"),
        ).errOrThrow()

        assertTrue(err is GlobalIdInvalidErr, "unexpected err: $err")
    }

    @Test
    fun `空のcredentialIdはエラーになる`() = runTest {
        seed()

        val err = useCase.execute(
            AddCredentialInput(globalId, CredentialKind.EMAIL, ""),
        ).errOrThrow()

        assertTrue(err is CredentialIdInvalidErr, "unexpected err: $err")
    }
}
