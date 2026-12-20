package net.kigawa.keruta.kidi.usecase.verifier

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.err.ChallengeExpiredErr
import net.kigawa.keruta.kidi.domain.err.ChallengeNotFoundErr
import net.kigawa.keruta.kidi.domain.err.CredentialAlreadyRegisteredErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.SignatureInvalidErr
import net.kigawa.keruta.kidi.domain.verifier.ChallengeId
import net.kigawa.keruta.kidi.domain.verifier.PublicKeyCredential
import net.kigawa.keruta.kidi.domain.verifier.RegistrationChallenge
import net.kigawa.keruta.kidi.usecase.FakeCredentialIdDeriver
import net.kigawa.keruta.kidi.usecase.FakePublicKeyCredentialRepository
import net.kigawa.keruta.kidi.usecase.FakeRegistrationChallengeRepository
import net.kigawa.keruta.kidi.usecase.FakeSignatureVerifier
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class CompleteRegistrationUseCaseTest {

    private val registrationChallengeRepository = FakeRegistrationChallengeRepository()
    private val publicKeyCredentialRepository = FakePublicKeyCredentialRepository()
    private val signatureVerifier = FakeSignatureVerifier()
    private val useCase = CompleteRegistrationUseCaseImpl(
        registrationChallengeRepository = registrationChallengeRepository,
        publicKeyCredentialRepository = publicKeyCredentialRepository,
        signatureVerifier = signatureVerifier,
        credentialIdDeriver = FakeCredentialIdDeriver(),
    )

    private val challengeId = ChallengeId("challenge-1")

    private fun seedChallenge(expiresAtEpochMs: Long = 1300000L) {
        registrationChallengeRepository.save(
            RegistrationChallenge(
                challengeId = challengeId,
                kind = CredentialKind.PUBLIC_KEY,
                algorithm = "EdDSA",
                publicKey = "pk-base64url",
                expiresAtEpochMs = expiresAtEpochMs,
            ),
        ).valueOrThrow()
    }

    private fun input(
        challengeId: ChallengeId = this.challengeId,
        signature: String = "signature-1",
        currentTimeMs: Long = 1000000L,
    ) = CompleteRegistrationInput(challengeId, signature, currentTimeMs)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `所有証明に成功すると公開鍵資格情報が登録される`() = runTest {
        seedChallenge()

        val credential = useCase.execute(input()).valueOrThrow()

        assertEquals("PUBLIC_KEY:pk-base64url", credential.credentialId)
        assertEquals(CredentialKind.PUBLIC_KEY, credential.kind)
        assertEquals("EdDSA", credential.algorithm)
        assertEquals("pk-base64url", credential.publicKey)
        assertEquals(credential, publicKeyCredentialRepository.saved["PUBLIC_KEY:pk-base64url"])
        assertTrue(registrationChallengeRepository.saved.isEmpty(), "challenge must be consumed")
        // 検証はチャレンジ ID をメッセージとして行う
        assertEquals("challenge-1", signatureVerifier.lastMessage)
    }

    @Test
    fun `誤署名はエラーになり登録もチャレンジ消費もされない`() = runTest {
        seedChallenge()
        signatureVerifier.failWith = SignatureInvalidErr("bad signature")

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is SignatureInvalidErr, "unexpected err: $err")
        assertTrue(publicKeyCredentialRepository.saved.isEmpty())
        assertTrue(registrationChallengeRepository.saved.containsKey("challenge-1"))
    }

    @Test
    fun `期限切れはエラーになる`() = runTest {
        seedChallenge(expiresAtEpochMs = 1000000L)

        val err = useCase.execute(input(currentTimeMs = 1000000L)).errOrThrow()

        assertTrue(err is ChallengeExpiredErr, "unexpected err: $err")
        assertTrue(registrationChallengeRepository.saved.containsKey("challenge-1"))
    }

    @Test
    fun `不明なチャレンジIDはエラーになる`() = runTest {
        val err = useCase.execute(input(challengeId = ChallengeId("unknown"))).errOrThrow()

        assertTrue(err is ChallengeNotFoundErr, "unexpected err: $err")
    }

    @Test
    fun `空の署名はエラーになる`() = runTest {
        seedChallenge()

        val err = useCase.execute(input(signature = "")).errOrThrow()

        assertTrue(err is SignatureInvalidErr, "unexpected err: $err")
        assertTrue(registrationChallengeRepository.saved.containsKey("challenge-1"))
    }

    @Test
    fun `同一公開鍵の重複登録はエラーになる`() = runTest {
        seedChallenge()
        publicKeyCredentialRepository.save(
            PublicKeyCredential(
                credentialId = "PUBLIC_KEY:pk-base64url",
                kind = CredentialKind.PUBLIC_KEY,
                algorithm = "EdDSA",
                publicKey = "pk-base64url",
            ),
        ).valueOrThrow()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is CredentialAlreadyRegisteredErr, "unexpected err: $err")
        assertTrue(registrationChallengeRepository.saved.containsKey("challenge-1"))
    }

    @Test
    fun `検証済みチャレンジの再使用はエラーになる`() = runTest {
        seedChallenge()
        useCase.execute(input()).valueOrThrow()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is ChallengeNotFoundErr, "unexpected err: $err")
    }
}
