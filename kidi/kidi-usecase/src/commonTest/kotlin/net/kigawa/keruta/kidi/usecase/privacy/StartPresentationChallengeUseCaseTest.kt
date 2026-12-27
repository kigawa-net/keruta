package net.kigawa.keruta.kidi.usecase.privacy

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.PresentationContextInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationDisclosureInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationValidityInvalidErr
import net.kigawa.keruta.kidi.domain.privacy.DisclosureRequest
import net.kigawa.keruta.kidi.domain.privacy.PresentationContext
import net.kigawa.keruta.kidi.domain.privacy.PresentationId
import net.kigawa.keruta.kidi.usecase.FakeEpochStore
import net.kigawa.keruta.kidi.usecase.FakePresentationChallengeRepository
import net.kigawa.keruta.kidi.usecase.FakePresentationIdGenerator
import net.kigawa.keruta.kidi.usecase.FakePresentationNonceGenerator
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

class StartPresentationChallengeUseCaseTest {

    private val challengeRepository = FakePresentationChallengeRepository()
    private val epochStore = FakeEpochStore(initialEpoch = 3L)
    private val useCase = StartPresentationChallengeUseCaseImpl(
        challengeRepository = challengeRepository,
        presentationIdGenerator = FakePresentationIdGenerator("presentation-1"),
        presentationNonceGenerator = FakePresentationNonceGenerator("nonce-1"),
        epochStore = epochStore,
    )

    private val context = PresentationContext(
        audience = ApplicationId("app-1"),
        requestDigest = "digest-1",
    )

    private fun input(
        context: PresentationContext = this.context,
        disclosureRequest: DisclosureRequest = DisclosureRequest(claimNames = listOf("email_verified")),
        currentTimeMs: Long = 1000000L,
        validForMs: Long = 300000L,
    ) = StartPresentationChallengeInput(context, disclosureRequest, currentTimeMs, validForMs)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `現エポックと生成値でチャレンジが保存される`() = runTest {
        val challenge = useCase.execute(input()).valueOrThrow()

        assertEquals(PresentationId("presentation-1"), challenge.presentationId)
        assertEquals("nonce-1", challenge.nonce)
        assertEquals(context, challenge.context)
        assertEquals(DisclosureRequest(claimNames = listOf("email_verified")), challenge.disclosureRequest)
        assertEquals(3L, challenge.epoch)
        assertEquals(1300000L, challenge.expiresAtEpochMs)
        assertEquals(challenge, challengeRepository.saved["presentation-1"])
    }

    @Test
    fun `開示要求が空でもチャレンジを発行できる`() = runTest {
        val challenge = useCase.execute(input(disclosureRequest = DisclosureRequest())).valueOrThrow()

        assertTrue(challenge.disclosureRequest.claimNames.isEmpty())
        assertNotNull(challengeRepository.saved["presentation-1"])
    }

    @Test
    fun `空のaudienceはエラーになり保存されない`() = runTest {
        val err = useCase.execute(
            input(context = context.copy(audience = ApplicationId(" "))),
        ).errOrThrow()

        assertTrue(err is PresentationContextInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.isEmpty())
    }

    @Test
    fun `空のrequestDigestはエラーになり保存されない`() = runTest {
        val err = useCase.execute(
            input(context = context.copy(requestDigest = " ")),
        ).errOrThrow()

        assertTrue(err is PresentationContextInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.isEmpty())
    }

    @Test
    fun `空の主張名はエラーになり保存されない`() = runTest {
        val err = useCase.execute(
            input(disclosureRequest = DisclosureRequest(claimNames = listOf("email_verified", " "))),
        ).errOrThrow()

        assertTrue(err is PresentationDisclosureInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.isEmpty())
    }

    @Test
    fun `重複した主張名はエラーになり保存されない`() = runTest {
        val err = useCase.execute(
            input(
                disclosureRequest = DisclosureRequest(
                    claimNames = listOf("email_verified", "email_verified"),
                ),
            ),
        ).errOrThrow()

        assertTrue(err is PresentationDisclosureInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.isEmpty())
    }

    @Test
    fun `0以下の有効期間はエラーになり保存されない`() = runTest {
        val err = useCase.execute(input(validForMs = 0L)).errOrThrow()

        assertTrue(err is PresentationValidityInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.isEmpty())
    }
}
