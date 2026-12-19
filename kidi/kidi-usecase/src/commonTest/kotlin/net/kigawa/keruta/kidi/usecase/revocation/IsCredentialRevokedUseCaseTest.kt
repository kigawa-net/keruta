package net.kigawa.keruta.kidi.usecase.revocation

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.err.CredentialIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.revocation.RevocationRecord
import net.kigawa.keruta.kidi.usecase.FakeCredentialRevocationRepository
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class IsCredentialRevokedUseCaseTest {

    private val revocationRepository = FakeCredentialRevocationRepository()
    private val useCase = IsCredentialRevokedUseCaseImpl(revocationRepository)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `失効済みCredentialはtrue`() = runTest {
        revocationRepository.revoke(RevocationRecord("cred-1", 1000L))

        val revoked = useCase.execute(IsCredentialRevokedInput("cred-1")).valueOrThrow()

        assertTrue(revoked)
    }

    @Test
    fun `未失効Credentialはfalse`() = runTest {
        val revoked = useCase.execute(IsCredentialRevokedInput("cred-1")).valueOrThrow()

        assertFalse(revoked)
    }

    @Test
    fun `未知のcredentialIdはfalse`() = runTest {
        val revoked = useCase.execute(IsCredentialRevokedInput("unknown")).valueOrThrow()

        assertFalse(revoked)
    }

    @Test
    fun `空のcredentialIdはエラーになる`() = runTest {
        val err = useCase.execute(IsCredentialRevokedInput("")).errOrThrow()

        assertTrue(err is CredentialIdInvalidErr, "unexpected err: $err")
    }
}
