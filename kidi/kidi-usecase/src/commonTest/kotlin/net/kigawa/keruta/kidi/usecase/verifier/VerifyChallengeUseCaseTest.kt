package net.kigawa.keruta.kidi.usecase.verifier

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.err.ChallengeCodeInvalidErr
import net.kigawa.keruta.kidi.domain.err.ChallengeExpiredErr
import net.kigawa.keruta.kidi.domain.err.ChallengeNotFoundErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.verifier.Challenge
import net.kigawa.keruta.kidi.domain.verifier.ChallengeId
import net.kigawa.keruta.kidi.usecase.FakeChallengeCodeHasher
import net.kigawa.keruta.kidi.usecase.FakeChallengeRepository
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class VerifyChallengeUseCaseTest {

    private val challengeRepository = FakeChallengeRepository()
    private val challengeCodeHasher = FakeChallengeCodeHasher()
    private val useCase = VerifyChallengeUseCaseImpl(challengeRepository, challengeCodeHasher)

    private val challengeId = ChallengeId("challenge-1")
    private val expiresAtEpochMs = 1300000L

    private fun seedChallenge(expiresAtEpochMs: Long = this.expiresAtEpochMs) {
        challengeRepository.save(
            Challenge(
                challengeId = challengeId,
                credentialId = "EMAIL:user@example.com",
                kind = CredentialKind.EMAIL,
                codeHash = challengeCodeHasher.hash("123456"),
                expiresAtEpochMs = expiresAtEpochMs,
            ),
        ).valueOrThrow()
    }

    private fun input(
        challengeId: ChallengeId = this.challengeId,
        code: String = "123456",
        currentTimeMs: Long = 1000000L,
    ) = VerifyChallengeInput(challengeId, code, currentTimeMs)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `正しいコードで認証証明が発行されチャレンジが消費される`() = runTest {
        seedChallenge()

        val proof = useCase.execute(input()).valueOrThrow()

        assertEquals("EMAIL:user@example.com", proof.credentialId)
        assertEquals(CredentialKind.EMAIL, proof.kind)
        assertEquals(1000000L, proof.issuedAtEpochMs)
        assertTrue(challengeRepository.saved.isEmpty(), "challenge must be consumed")
    }

    @Test
    fun `誤コードはエラーになりチャレンジは残る`() = runTest {
        seedChallenge()

        val err = useCase.execute(input(code = "999999")).errOrThrow()

        assertTrue(err is ChallengeCodeInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("challenge-1"))
    }

    @Test
    fun `空のコードはエラーになる`() = runTest {
        seedChallenge()

        val err = useCase.execute(input(code = "")).errOrThrow()

        assertTrue(err is ChallengeCodeInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("challenge-1"))
    }

    @Test
    fun `期限切れはエラーになる`() = runTest {
        seedChallenge(expiresAtEpochMs = 1000000L)

        val err = useCase.execute(input(currentTimeMs = 1000000L)).errOrThrow()

        assertTrue(err is ChallengeExpiredErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("challenge-1"))
    }

    @Test
    fun `不明なチャレンジIDはエラーになる`() = runTest {
        val err = useCase.execute(input(challengeId = ChallengeId("unknown"))).errOrThrow()

        assertTrue(err is ChallengeNotFoundErr, "unexpected err: $err")
    }

    @Test
    fun `検証済みチャレンジの再使用はエラーになる`() = runTest {
        seedChallenge()
        useCase.execute(input()).valueOrThrow()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is ChallengeNotFoundErr, "unexpected err: $err")
    }

    @Test
    fun `空のチャレンジIDはエラーになる`() = runTest {
        val err = useCase.execute(input(challengeId = ChallengeId(""))).errOrThrow()

        assertTrue(err is ChallengeNotFoundErr, "unexpected err: $err")
    }
}
