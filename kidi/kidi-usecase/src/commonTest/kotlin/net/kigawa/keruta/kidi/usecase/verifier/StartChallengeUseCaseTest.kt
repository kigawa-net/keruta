package net.kigawa.keruta.kidi.usecase.verifier

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.err.ChallengeDispatchErr
import net.kigawa.keruta.kidi.domain.err.ChallengeValidityInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.VerifierKindUnsupportedErr
import net.kigawa.keruta.kidi.domain.err.VerifierTargetInvalidErr
import net.kigawa.keruta.kidi.usecase.FakeChallengeCodeGenerator
import net.kigawa.keruta.kidi.usecase.FakeChallengeCodeHasher
import net.kigawa.keruta.kidi.usecase.FakeChallengeDispatcher
import net.kigawa.keruta.kidi.usecase.FakeChallengeIdGenerator
import net.kigawa.keruta.kidi.usecase.FakeChallengeRepository
import net.kigawa.keruta.kidi.usecase.FakeCredentialIdDeriver
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class StartChallengeUseCaseTest {

    private val challengeRepository = FakeChallengeRepository()
    private val challengeDispatcher = FakeChallengeDispatcher()
    private val useCase = StartChallengeUseCaseImpl(
        challengeRepository = challengeRepository,
        challengeDispatcher = challengeDispatcher,
        challengeCodeGenerator = FakeChallengeCodeGenerator("123456"),
        challengeCodeHasher = FakeChallengeCodeHasher(),
        credentialIdDeriver = FakeCredentialIdDeriver(),
        challengeIdGenerator = FakeChallengeIdGenerator("challenge-1"),
    )

    private fun input(
        kind: CredentialKind = CredentialKind.EMAIL,
        destination: String = "user@example.com",
        currentTimeMs: Long = 1000000L,
        validForMs: Long = 300000L,
    ) = StartChallengeInput(kind, destination, currentTimeMs, validForMs)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `EMAILでチャレンジが保存されdispatcherにコードが渡る`() = runTest {
        val challenge = useCase.execute(input()).valueOrThrow()

        assertEquals("challenge-1", challenge.challengeId.value)
        assertEquals("EMAIL:user@example.com", challenge.credentialId)
        assertEquals(CredentialKind.EMAIL, challenge.kind)
        assertEquals(1300000L, challenge.expiresAtEpochMs)
        assertEquals(challenge, challengeRepository.saved["challenge-1"])
        assertEquals(
            listOf(FakeChallengeDispatcher.Dispatched(CredentialKind.EMAIL, "user@example.com", "123456")),
            challengeDispatcher.dispatched,
        )
    }

    @Test
    fun `OTPも対応する`() = runTest {
        val challenge = useCase.execute(input(kind = CredentialKind.OTP)).valueOrThrow()

        assertEquals(CredentialKind.OTP, challenge.kind)
        assertEquals("OTP:user@example.com", challenge.credentialId)
        assertEquals(CredentialKind.OTP, challengeDispatcher.dispatched.single().kind)
    }

    @Test
    fun `保存されるのはコードのハッシュで平文コードは残らない`() = runTest {
        val challenge = useCase.execute(input()).valueOrThrow()
        val persisted = challengeRepository.saved.getValue("challenge-1")

        // 保存物・戻り値とも平文コードではなくハッシュが使われる
        assertEquals("hash:654321", challenge.codeHash)
        assertEquals(challenge, persisted)
        assertNotEquals("123456", persisted.codeHash)
        assertFalse(Json.encodeToString(persisted).contains("123456"))
    }

    @Test
    fun `属性は正規化され異なる大文字小文字でも同一credentialIdになる`() = runTest {
        val first = useCase.execute(input(destination = "user@example.com")).valueOrThrow()
        val second = useCase.execute(
            input(destination = "  User@Example.COM  ", currentTimeMs = 2000000L),
        ).valueOrThrow()

        assertEquals(first.credentialId, second.credentialId)
        // 配信先はトリムした元の表記のまま渡す
        assertEquals("User@Example.COM", challengeDispatcher.dispatched[1].destination)
    }

    @Test
    fun `未対応の種別はエラーになる`() = runTest {
        val kinds = listOf(CredentialKind.PASSKEY, CredentialKind.PUBLIC_KEY, CredentialKind.EXTERNAL)

        for (kind in kinds) {
            val err = useCase.execute(input(kind = kind)).errOrThrow()
            assertTrue(err is VerifierKindUnsupportedErr, "unexpected err for $kind: $err")
        }
        assertTrue(challengeRepository.saved.isEmpty())
        assertTrue(challengeDispatcher.dispatched.isEmpty())
    }

    @Test
    fun `空の属性はエラーになる`() = runTest {
        val err = useCase.execute(input(destination = "   ")).errOrThrow()

        assertTrue(err is VerifierTargetInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.isEmpty())
    }

    @Test
    fun `有効期限が正でなければエラーになる`() = runTest {
        val err = useCase.execute(input(validForMs = 0L)).errOrThrow()

        assertTrue(err is ChallengeValidityInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.isEmpty())
    }

    @Test
    fun `dispatcherの失敗でエラーになりチャレンジは残らない`() = runTest {
        challengeDispatcher.failWith = ChallengeDispatchErr("smtp unavailable")

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is ChallengeDispatchErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.isEmpty())
    }
}
