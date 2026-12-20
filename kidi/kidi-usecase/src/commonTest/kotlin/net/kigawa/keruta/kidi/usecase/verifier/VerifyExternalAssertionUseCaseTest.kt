package net.kigawa.keruta.kidi.usecase.verifier

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.err.CredentialRevokedErr
import net.kigawa.keruta.kidi.domain.err.ExternalAssertionInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.revocation.RevocationRecord
import net.kigawa.keruta.kidi.domain.verifier.ExternalIdentity
import net.kigawa.keruta.kidi.usecase.FakeCredentialIdDeriver
import net.kigawa.keruta.kidi.usecase.FakeCredentialRevocationRepository
import net.kigawa.keruta.kidi.usecase.FakeExternalAssertionVerifier
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class VerifyExternalAssertionUseCaseTest {

    private val externalAssertionVerifier = FakeExternalAssertionVerifier()
    private val credentialRevocationRepository = FakeCredentialRevocationRepository()
    private val useCase = VerifyExternalAssertionUseCaseImpl(
        externalAssertionVerifier = externalAssertionVerifier,
        credentialIdDeriver = FakeCredentialIdDeriver(),
        credentialRevocationRepository = credentialRevocationRepository,
    )

    private fun input(
        idToken: String = "id-token-1",
        currentTimeMs: Long = 1000000L,
    ) = VerifyExternalAssertionInput(idToken, currentTimeMs)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `検証成功で認証証明が発行される`() = runTest {
        val proof = useCase.execute(input()).valueOrThrow()

        // credentialId は KICP の IdentityId 形式（issuer:subject）から導出される
        assertEquals("EXTERNAL:https://id.example.com:subject-1", proof.credentialId)
        assertEquals(CredentialKind.EXTERNAL, proof.kind)
        assertEquals(1000000L, proof.issuedAtEpochMs)
        assertEquals("id-token-1", externalAssertionVerifier.lastToken)
    }

    @Test
    fun `アサーションの検証失敗はエラーになる`() = runTest {
        externalAssertionVerifier.failWith = ExternalAssertionInvalidErr("bad signature")

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is ExternalAssertionInvalidErr, "unexpected err: $err")
    }

    @Test
    fun `空のトークンはエラーになる`() = runTest {
        val err = useCase.execute(input(idToken = "  ")).errOrThrow()

        assertTrue(err is ExternalAssertionInvalidErr, "unexpected err: $err")
        assertNull(externalAssertionVerifier.lastToken, "verifier must not be called")
    }

    @Test
    fun `空のissuerやsubjectはエラーになる`() = runTest {
        externalAssertionVerifier.identity = ExternalIdentity(issuer = "", subject = "subject-1")

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is ExternalAssertionInvalidErr, "unexpected err: $err")
    }

    @Test
    fun `失効済みcredentialの証明は発行されない`() = runTest {
        credentialRevocationRepository.revoke(
            RevocationRecord(
                credentialId = "EXTERNAL:https://id.example.com:subject-1",
                revokedAtEpochMs = 900000L,
                reason = "compromised",
            ),
        ).valueOrThrow()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is CredentialRevokedErr, "unexpected err: $err")
    }
}
