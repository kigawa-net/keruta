package net.kigawa.keruta.kidi.usecase.verifier

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.err.ChallengeValidityInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.PublicKeyInvalidErr
import net.kigawa.keruta.kidi.domain.err.VerifierKindUnsupportedErr
import net.kigawa.keruta.kidi.usecase.FakeChallengeIdGenerator
import net.kigawa.keruta.kidi.usecase.FakeRegistrationChallengeRepository
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class StartRegistrationUseCaseTest {

    private val registrationChallengeRepository = FakeRegistrationChallengeRepository()
    private val useCase = StartRegistrationUseCaseImpl(
        registrationChallengeRepository = registrationChallengeRepository,
        challengeIdGenerator = FakeChallengeIdGenerator("challenge-1"),
    )

    private fun input(
        kind: CredentialKind = CredentialKind.PUBLIC_KEY,
        algorithm: String = "EdDSA",
        publicKey: String = "pk-base64url",
        currentTimeMs: Long = 1000000L,
        validForMs: Long = 600000L,
    ) = StartRegistrationInput(kind, algorithm, publicKey, currentTimeMs, validForMs)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `登録チャレンジが保存される`() = runTest {
        val challenge = useCase.execute(input()).valueOrThrow()

        assertEquals("challenge-1", challenge.challengeId.value)
        assertEquals(CredentialKind.PUBLIC_KEY, challenge.kind)
        assertEquals("EdDSA", challenge.algorithm)
        assertEquals("pk-base64url", challenge.publicKey)
        assertEquals(1600000L, challenge.expiresAtEpochMs)
        assertEquals(challenge, registrationChallengeRepository.saved["challenge-1"])
    }

    @Test
    fun `PASSKEYも対応する`() = runTest {
        val challenge = useCase.execute(input(kind = CredentialKind.PASSKEY)).valueOrThrow()

        assertEquals(CredentialKind.PASSKEY, challenge.kind)
    }

    @Test
    fun `未対応の種別はエラーになる`() = runTest {
        val kinds = listOf(CredentialKind.EMAIL, CredentialKind.OTP, CredentialKind.EXTERNAL)

        for (kind in kinds) {
            val err = useCase.execute(input(kind = kind)).errOrThrow()
            assertTrue(err is VerifierKindUnsupportedErr, "unexpected err for $kind: $err")
        }
        assertTrue(registrationChallengeRepository.saved.isEmpty())
    }

    @Test
    fun `空の公開鍵やアルゴリズムはエラーになる`() = runTest {
        val blankKey = useCase.execute(input(publicKey = "  ")).errOrThrow()
        assertTrue(blankKey is PublicKeyInvalidErr, "unexpected err: $blankKey")

        val blankAlg = useCase.execute(input(algorithm = "")).errOrThrow()
        assertTrue(blankAlg is PublicKeyInvalidErr, "unexpected err: $blankAlg")

        assertTrue(registrationChallengeRepository.saved.isEmpty())
    }

    @Test
    fun `有効期限が正でなければエラーになる`() = runTest {
        val err = useCase.execute(input(validForMs = 0L)).errOrThrow()

        assertTrue(err is ChallengeValidityInvalidErr, "unexpected err: $err")
        assertTrue(registrationChallengeRepository.saved.isEmpty())
    }
}
