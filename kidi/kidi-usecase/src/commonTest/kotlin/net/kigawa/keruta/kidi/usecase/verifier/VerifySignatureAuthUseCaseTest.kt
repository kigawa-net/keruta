package net.kigawa.keruta.kidi.usecase.verifier

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.err.ChallengeExpiredErr
import net.kigawa.keruta.kidi.domain.err.ChallengeNotFoundErr
import net.kigawa.keruta.kidi.domain.err.CredentialNotFoundErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.SignatureInvalidErr
import net.kigawa.keruta.kidi.domain.verifier.AuthChallenge
import net.kigawa.keruta.kidi.domain.verifier.ChallengeId
import net.kigawa.keruta.kidi.domain.verifier.PublicKeyCredential
import net.kigawa.keruta.kidi.usecase.FakeAuthChallengeRepository
import net.kigawa.keruta.kidi.usecase.FakePublicKeyCredentialRepository
import net.kigawa.keruta.kidi.usecase.FakeSignatureVerifier
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class VerifySignatureAuthUseCaseTest {

    private val authChallengeRepository = FakeAuthChallengeRepository()
    private val publicKeyCredentialRepository = FakePublicKeyCredentialRepository()
    private val signatureVerifier = FakeSignatureVerifier()
    private val useCase = VerifySignatureAuthUseCaseImpl(
        authChallengeRepository = authChallengeRepository,
        publicKeyCredentialRepository = publicKeyCredentialRepository,
        signatureVerifier = signatureVerifier,
    )

    private val challengeId = ChallengeId("challenge-1")
    private val credentialId = "PUBLIC_KEY:pk-base64url"

    private fun seedCredential() {
        publicKeyCredentialRepository.save(
            PublicKeyCredential(
                credentialId = credentialId,
                kind = CredentialKind.PUBLIC_KEY,
                algorithm = "EdDSA",
                publicKey = "pk-base64url",
            ),
        ).valueOrThrow()
    }

    private fun seedChallenge(expiresAtEpochMs: Long = 1300000L) {
        authChallengeRepository.save(
            AuthChallenge(
                challengeId = challengeId,
                credentialId = credentialId,
                kind = CredentialKind.PUBLIC_KEY,
                expiresAtEpochMs = expiresAtEpochMs,
            ),
        ).valueOrThrow()
    }

    private fun input(
        challengeId: ChallengeId = this.challengeId,
        signature: String = "signature-1",
        currentTimeMs: Long = 1000000L,
    ) = VerifySignatureAuthInput(challengeId, signature, currentTimeMs)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `正しい署名で認証証明が発行されチャレンジが消費される`() = runTest {
        seedCredential()
        seedChallenge()

        val proof = useCase.execute(input()).valueOrThrow()

        assertEquals(credentialId, proof.credentialId)
        assertEquals(CredentialKind.PUBLIC_KEY, proof.kind)
        assertEquals(1000000L, proof.issuedAtEpochMs)
        assertTrue(authChallengeRepository.saved.isEmpty(), "challenge must be consumed")
        // 検証はチャレンジ ID をメッセージとして行う
        assertEquals("challenge-1", signatureVerifier.lastMessage)
    }

    @Test
    fun `誤署名はエラーになりチャレンジは残る`() = runTest {
        seedCredential()
        seedChallenge()
        signatureVerifier.failWith = SignatureInvalidErr("bad signature")

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is SignatureInvalidErr, "unexpected err: $err")
        assertTrue(authChallengeRepository.saved.containsKey("challenge-1"))
    }

    @Test
    fun `空の署名はエラーになる`() = runTest {
        seedCredential()
        seedChallenge()

        val err = useCase.execute(input(signature = "")).errOrThrow()

        assertTrue(err is SignatureInvalidErr, "unexpected err: $err")
        assertTrue(authChallengeRepository.saved.containsKey("challenge-1"))
    }

    @Test
    fun `期限切れはエラーになる`() = runTest {
        seedCredential()
        seedChallenge(expiresAtEpochMs = 1000000L)

        val err = useCase.execute(input(currentTimeMs = 1000000L)).errOrThrow()

        assertTrue(err is ChallengeExpiredErr, "unexpected err: $err")
        assertTrue(authChallengeRepository.saved.containsKey("challenge-1"))
    }

    @Test
    fun `不明なチャレンジIDはエラーになる`() = runTest {
        val err = useCase.execute(input(challengeId = ChallengeId("unknown"))).errOrThrow()

        assertTrue(err is ChallengeNotFoundErr, "unexpected err: $err")
    }

    @Test
    fun `認証情報が失われている場合はエラーになる`() = runTest {
        seedChallenge()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is CredentialNotFoundErr, "unexpected err: $err")
        assertTrue(authChallengeRepository.saved.containsKey("challenge-1"))
    }

    @Test
    fun `検証済みチャレンジの再使用はエラーになる`() = runTest {
        seedCredential()
        seedChallenge()
        useCase.execute(input()).valueOrThrow()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is ChallengeNotFoundErr, "unexpected err: $err")
    }
}
