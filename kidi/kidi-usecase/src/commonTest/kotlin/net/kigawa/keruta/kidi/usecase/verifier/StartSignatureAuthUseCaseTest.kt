package net.kigawa.keruta.kidi.usecase.verifier

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.err.ChallengeValidityInvalidErr
import net.kigawa.keruta.kidi.domain.err.CredentialIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.CredentialNotFoundErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.verifier.PublicKeyCredential
import net.kigawa.keruta.kidi.usecase.FakeAuthChallengeRepository
import net.kigawa.keruta.kidi.usecase.FakeChallengeIdGenerator
import net.kigawa.keruta.kidi.usecase.FakePublicKeyCredentialRepository
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class StartSignatureAuthUseCaseTest {

    private val publicKeyCredentialRepository = FakePublicKeyCredentialRepository()
    private val authChallengeRepository = FakeAuthChallengeRepository()
    private val useCase = StartSignatureAuthUseCaseImpl(
        publicKeyCredentialRepository = publicKeyCredentialRepository,
        authChallengeRepository = authChallengeRepository,
        challengeIdGenerator = FakeChallengeIdGenerator("challenge-1"),
    )

    private val credentialId = "PUBLIC_KEY:pk-base64url"

    private fun seedCredential(kind: CredentialKind = CredentialKind.PUBLIC_KEY) {
        publicKeyCredentialRepository.save(
            PublicKeyCredential(
                credentialId = credentialId,
                kind = kind,
                algorithm = "EdDSA",
                publicKey = "pk-base64url",
            ),
        ).valueOrThrow()
    }

    private fun input(
        credentialId: String = this.credentialId,
        currentTimeMs: Long = 1000000L,
        validForMs: Long = 300000L,
    ) = StartSignatureAuthInput(credentialId, currentTimeMs, validForMs)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `登録済み認証情報で認証チャレンジが保存される`() = runTest {
        seedCredential()

        val challenge = useCase.execute(input()).valueOrThrow()

        assertEquals("challenge-1", challenge.challengeId.value)
        assertEquals(credentialId, challenge.credentialId)
        assertEquals(CredentialKind.PUBLIC_KEY, challenge.kind)
        assertEquals(1300000L, challenge.expiresAtEpochMs)
        assertEquals(challenge, authChallengeRepository.saved["challenge-1"])
    }

    @Test
    fun `不明なcredentialIdはエラーになる`() = runTest {
        val err = useCase.execute(input(credentialId = "unknown")).errOrThrow()

        assertTrue(err is CredentialNotFoundErr, "unexpected err: $err")
        assertTrue(authChallengeRepository.saved.isEmpty())
    }

    @Test
    fun `空のcredentialIdはエラーになる`() = runTest {
        val err = useCase.execute(input(credentialId = "")).errOrThrow()

        assertTrue(err is CredentialIdInvalidErr, "unexpected err: $err")
        assertTrue(authChallengeRepository.saved.isEmpty())
    }

    @Test
    fun `有効期限が正でなければエラーになる`() = runTest {
        seedCredential()

        val err = useCase.execute(input(validForMs = 0L)).errOrThrow()

        assertTrue(err is ChallengeValidityInvalidErr, "unexpected err: $err")
        assertTrue(authChallengeRepository.saved.isEmpty())
    }
}
