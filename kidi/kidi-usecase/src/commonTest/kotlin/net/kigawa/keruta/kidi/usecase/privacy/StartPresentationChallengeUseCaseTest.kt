package net.kigawa.keruta.kidi.usecase.privacy

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.PresentationContextInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationDisclosureInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationPredicateInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationValidityInvalidErr
import net.kigawa.keruta.kidi.domain.privacy.ClaimPredicate
import net.kigawa.keruta.kidi.domain.privacy.DisclosureRequest
import net.kigawa.keruta.kidi.domain.privacy.PredicateOperator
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

    @Test
    fun `述語付きのチャレンジを発行できる`() = runTest {
        val disclosureRequest = DisclosureRequest(
            predicates = listOf(
                ClaimPredicate(
                    name = "birth_year",
                    operator = PredicateOperator.GREATER_THAN_OR_EQUAL,
                    values = listOf("2008"),
                ),
                ClaimPredicate(
                    name = "region",
                    operator = PredicateOperator.IN_SET,
                    values = listOf("jp", "us"),
                ),
            ),
        )

        val challenge = useCase.execute(input(disclosureRequest = disclosureRequest)).valueOrThrow()

        assertEquals(disclosureRequest, challenge.disclosureRequest)
        assertNotNull(challengeRepository.saved["presentation-1"])
    }

    @Test
    fun `同一主張名と演算子の重複述語はエラーになり保存されない`() = runTest {
        val err = useCase.execute(
            input(
                disclosureRequest = DisclosureRequest(
                    predicates = listOf(
                        ClaimPredicate(
                            name = "birth_year",
                            operator = PredicateOperator.GREATER_THAN_OR_EQUAL,
                            values = listOf("2008"),
                        ),
                        ClaimPredicate(
                            name = "birth_year",
                            operator = PredicateOperator.GREATER_THAN_OR_EQUAL,
                            values = listOf("2010"),
                        ),
                    ),
                ),
            ),
        ).errOrThrow()

        assertTrue(err is PresentationPredicateInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.isEmpty())
    }

    @Test
    fun `同一主張名でも演算子が違えば許容される`() = runTest {
        val disclosureRequest = DisclosureRequest(
            predicates = listOf(
                ClaimPredicate(name = "region", operator = PredicateOperator.EQUALS, values = listOf("jp")),
                ClaimPredicate(name = "region", operator = PredicateOperator.IN_SET, values = listOf("jp", "us")),
            ),
        )

        useCase.execute(input(disclosureRequest = disclosureRequest)).valueOrThrow()

        assertNotNull(challengeRepository.saved["presentation-1"])
    }

    @Test
    fun `整形式でない述語はエラーになり保存されない`() = runTest {
        val malformed = listOf(
            ClaimPredicate(name = " ", operator = PredicateOperator.EQUALS, values = listOf("jp")),
            ClaimPredicate(name = "region", operator = PredicateOperator.EQUALS, values = listOf("jp", "us")),
            ClaimPredicate(name = "region", operator = PredicateOperator.IN_SET),
            ClaimPredicate(
                name = "birth_year",
                operator = PredicateOperator.GREATER_THAN_OR_EQUAL,
                values = listOf("abc"),
            ),
            ClaimPredicate(name = "birth_year", operator = PredicateOperator.LESS_THAN_OR_EQUAL),
        )

        for (predicate in malformed) {
            val err = useCase.execute(
                input(disclosureRequest = DisclosureRequest(predicates = listOf(predicate))),
            ).errOrThrow()

            assertTrue(err is PresentationPredicateInvalidErr, "unexpected err: $err")
        }
        assertTrue(challengeRepository.saved.isEmpty())
    }
}
