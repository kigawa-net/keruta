package net.kigawa.keruta.kidi.usecase.revocation

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.credential.CredentialReference
import net.kigawa.keruta.kidi.domain.err.CredentialAlreadyRevokedErr
import net.kigawa.keruta.kidi.domain.err.CredentialIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.CredentialNotFoundErr
import net.kigawa.keruta.kidi.domain.err.GlobalIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.IdentityNotFoundErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.identity.GlobalId
import net.kigawa.keruta.kidi.domain.identity.Identity
import net.kigawa.keruta.kidi.domain.identity.IdentityKind
import net.kigawa.keruta.kidi.domain.revocation.RevocationRecord
import net.kigawa.keruta.kidi.usecase.FakeCredentialRevocationRepository
import net.kigawa.keruta.kidi.usecase.FakeIdentityRepository
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class RevokeCredentialUseCaseTest {

    private val globalId = GlobalId("global-1")
    private val credentialId = "cred-1"
    private val identityRepository = FakeIdentityRepository()
    private val revocationRepository = FakeCredentialRevocationRepository()
    private val useCase = RevokeCredentialUseCaseImpl(identityRepository, revocationRepository)

    private fun seed() {
        identityRepository.save(
            Identity(
                globalId = globalId,
                kind = IdentityKind.USER,
                credentials = listOf(CredentialReference(CredentialKind.EMAIL, credentialId)),
            ),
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
    fun `失効記録が保存されIdentityからCredentialが除去される`() = runTest {
        seed()

        val record = useCase.execute(
            RevokeCredentialInput(globalId, credentialId, currentTimeMs = 1000L, reason = "leaked"),
        ).valueOrThrow()

        assertEquals(RevocationRecord(credentialId, 1000L, "leaked"), record)
        assertEquals(record, revocationRepository.findRevocation(credentialId).valueOrThrow())

        val updated = identityRepository.find(globalId).valueOrThrow()
        assertTrue(updated!!.credentials.isEmpty())
    }

    @Test
    fun `失効後は失効済みと判定される`() = runTest {
        seed()
        useCase.execute(RevokeCredentialInput(globalId, credentialId, 1000L)).valueOrThrow()

        val found = revocationRepository.findRevocation(credentialId).valueOrThrow()

        assertFalse(found == null)
    }

    @Test
    fun `存在しないCredentialは失効できない`() = runTest {
        seed()

        val err = useCase.execute(
            RevokeCredentialInput(globalId, "unknown", 1000L),
        ).errOrThrow()

        assertTrue(err is CredentialNotFoundErr, "unexpected err: $err")
    }

    @Test
    fun `存在しないIdentityは失効できない`() = runTest {
        val err = useCase.execute(
            RevokeCredentialInput(GlobalId("unknown"), credentialId, 1000L),
        ).errOrThrow()

        assertTrue(err is IdentityNotFoundErr, "unexpected err: $err")
    }

    @Test
    fun `外部失効済みCredentialは再失効できない`() = runTest {
        seed()
        // Identity に参照が残っているが、既に失効記録がある状態（外部からの失効）
        revocationRepository.revoke(RevocationRecord(credentialId, 500L)).valueOrThrow()

        val err = useCase.execute(
            RevokeCredentialInput(globalId, credentialId, 1000L),
        ).errOrThrow()

        assertTrue(err is CredentialAlreadyRevokedErr, "unexpected err: $err")
    }

    @Test
    fun `入力バリデーションでエラーになる`() = runTest {
        seed()

        val blankGlobalId = useCase.execute(
            RevokeCredentialInput(GlobalId(""), credentialId, 1000L),
        ).errOrThrow()
        assertTrue(blankGlobalId is GlobalIdInvalidErr, "unexpected err: $blankGlobalId")

        val blankCredential = useCase.execute(
            RevokeCredentialInput(globalId, "", 1000L),
        ).errOrThrow()
        assertTrue(blankCredential is CredentialIdInvalidErr, "unexpected err: $blankCredential")
    }
}
