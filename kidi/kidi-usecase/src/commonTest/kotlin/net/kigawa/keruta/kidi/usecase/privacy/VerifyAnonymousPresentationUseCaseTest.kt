package net.kigawa.keruta.kidi.usecase.privacy

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.PresentationChallengeExpiredErr
import net.kigawa.keruta.kidi.domain.err.PresentationChallengeNotFoundErr
import net.kigawa.keruta.kidi.domain.err.PresentationDisclosureMismatchErr
import net.kigawa.keruta.kidi.domain.err.PresentationEpochInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationKeyNotFoundErr
import net.kigawa.keruta.kidi.domain.err.PresentationProofInvalidErr
import net.kigawa.keruta.kidi.domain.err.RevocationAccumulatorInvalidErr
import net.kigawa.keruta.kidi.domain.err.RevocationAccumulatorNotFoundErr
import net.kigawa.keruta.kidi.domain.privacy.AnonymousPresentation
import net.kigawa.keruta.kidi.domain.privacy.AttributeClaim
import net.kigawa.keruta.kidi.domain.privacy.ClaimPredicate
import net.kigawa.keruta.kidi.domain.privacy.DisclosureRequest
import net.kigawa.keruta.kidi.domain.privacy.PredicateOperator
import net.kigawa.keruta.kidi.domain.privacy.PresentationChallenge
import net.kigawa.keruta.kidi.domain.privacy.PresentationContext
import net.kigawa.keruta.kidi.domain.privacy.PresentationId
import net.kigawa.keruta.kidi.domain.privacy.RevocationAccumulator
import net.kigawa.keruta.kidi.usecase.FakeAnonymousProofVerifier
import net.kigawa.keruta.kidi.usecase.FakeEpochStore
import net.kigawa.keruta.kidi.usecase.FakePresentationChallengeRepository
import net.kigawa.keruta.kidi.usecase.FakePresentationKeyRepository
import net.kigawa.keruta.kidi.usecase.FakeRevocationAccumulatorRepository
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class VerifyAnonymousPresentationUseCaseTest {

    private val challengeRepository = FakePresentationChallengeRepository()
    private val proofVerifier = FakeAnonymousProofVerifier()
    private val keyRepository = FakePresentationKeyRepository(mapOf(3L to "epoch-3-key"))
    private val accumulator = RevocationAccumulator(epoch = 3L, version = 1L, value = "accumulator-1")
    private val accumulatorRepository = FakeRevocationAccumulatorRepository(listOf(accumulator))
    private val epochStore = FakeEpochStore(initialEpoch = 3L)
    private val useCase = VerifyAnonymousPresentationUseCaseImpl(
        challengeRepository = challengeRepository,
        proofVerifier = proofVerifier,
        keyRepository = keyRepository,
        revocationAccumulatorRepository = accumulatorRepository,
        epochStore = epochStore,
    )

    private val challenge = PresentationChallenge(
        presentationId = PresentationId("presentation-1"),
        nonce = "nonce-1",
        context = PresentationContext(
            audience = ApplicationId("app-1"),
            requestDigest = "digest-1",
        ),
        disclosureRequest = DisclosureRequest(claimNames = listOf("email_verified")),
        epoch = 3L,
        expiresAtEpochMs = 1300000L,
    )

    private val presentation = AnonymousPresentation(
        presentationId = PresentationId("presentation-1"),
        epoch = 3L,
        proof = "proof-1",
        disclosedClaims = listOf(AttributeClaim(name = "email_verified", value = "true")),
    )

    private fun seedChallenge(challenge: PresentationChallenge = this.challenge) {
        challengeRepository.save(challenge).also { result ->
            if (result is Res.Err) fail("failed to seed challenge: ${result.err.message}")
        }
    }

    private fun input(
        presentation: AnonymousPresentation = this.presentation,
        currentTimeMs: Long = 1000000L,
    ) = VerifyAnonymousPresentationInput(presentation, currentTimeMs)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `正常な提示が検証されチャレンジが消費される`() = runTest {
        seedChallenge()

        val verified = useCase.execute(input()).valueOrThrow()

        assertEquals(PresentationId("presentation-1"), verified.presentationId)
        assertEquals(3L, verified.epoch)
        assertEquals(listOf("email_verified"), verified.disclosedClaimNames)
        assertEquals(1000000L, verified.verifiedAtEpochMs)
        assertTrue(challengeRepository.saved.isEmpty(), "challenge must be consumed")
        assertEquals("epoch-3-key", proofVerifier.lastVerificationKey)
        assertEquals(1L, verified.revocationVersion)
        assertEquals(challenge, proofVerifier.lastChallenge)
        assertEquals(presentation, proofVerifier.lastPresentation)
        assertEquals(accumulator, proofVerifier.lastRevocationAccumulator)
        assertEquals(1, proofVerifier.verifyCount)

        val json = Json.encodeToString(verified)
        assertFalse(json.contains("true"), json)
        assertFalse(json.contains("credentialId"), json)
        assertFalse(json.contains("globalId"), json)
    }

    @Test
    fun `開示要求が空なら開示なしで検証できる`() = runTest {
        val emptyDisclosureChallenge = challenge.copy(disclosureRequest = DisclosureRequest())
        seedChallenge(emptyDisclosureChallenge)
        val emptyDisclosurePresentation = presentation.copy(disclosedClaims = emptyList())

        val verified = useCase.execute(input(presentation = emptyDisclosurePresentation)).valueOrThrow()

        assertTrue(verified.disclosedClaimNames.isEmpty())
    }

    @Test
    fun `空のpresentationIdはエラーになる`() = runTest {
        val err = useCase.execute(
            input(presentation = presentation.copy(presentationId = PresentationId(" "))),
        ).errOrThrow()

        assertTrue(err is PresentationChallengeNotFoundErr, "unexpected err: $err")
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `空のproofはエラーになりチャレンジは残る`() = runTest {
        seedChallenge()

        val err = useCase.execute(input(presentation = presentation.copy(proof = " "))).errOrThrow()

        assertTrue(err is PresentationProofInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("presentation-1"))
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `不明なチャレンジIDはエラーになる`() = runTest {
        val err = useCase.execute(
            input(presentation = presentation.copy(presentationId = PresentationId("unknown"))),
        ).errOrThrow()

        assertTrue(err is PresentationChallengeNotFoundErr, "unexpected err: $err")
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `期限切れのチャレンジはエラーになり残る`() = runTest {
        seedChallenge()

        val err = useCase.execute(input(currentTimeMs = 1300000L)).errOrThrow()

        assertTrue(err is PresentationChallengeExpiredErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("presentation-1"))
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `提示とチャレンジのエポックが一致しないとエラーになる`() = runTest {
        seedChallenge()

        val err = useCase.execute(input(presentation = presentation.copy(epoch = 2L))).errOrThrow()

        assertTrue(err is PresentationEpochInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("presentation-1"))
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `現エポックが進んだ古いチャレンジはエラーになる`() = runTest {
        seedChallenge()
        epochStore.advanceTo(4L)

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is PresentationEpochInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("presentation-1"))
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `チャレンジと現エポックが一致しないとエラーになる`() = runTest {
        seedChallenge(challenge.copy(epoch = 2L))
        val stalePresentation = presentation.copy(epoch = 2L)

        val err = useCase.execute(input(presentation = stalePresentation)).errOrThrow()

        assertTrue(err is PresentationEpochInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("presentation-1"))
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `要求された主張が開示されていないとエラーになる`() = runTest {
        seedChallenge()

        val err = useCase.execute(input(presentation = presentation.copy(disclosedClaims = emptyList()))).errOrThrow()

        assertTrue(err is PresentationDisclosureMismatchErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("presentation-1"))
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `要求外の主張を開示するとエラーになる`() = runTest {
        seedChallenge()

        val err = useCase.execute(
            input(
                presentation = presentation.copy(
                    disclosedClaims = presentation.disclosedClaims + AttributeClaim("department", "engineering"),
                ),
            ),
        ).errOrThrow()

        assertTrue(err is PresentationDisclosureMismatchErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("presentation-1"))
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `要求と異なる主張名を開示するとエラーになる`() = runTest {
        seedChallenge()

        val err = useCase.execute(
            input(
                presentation = presentation.copy(
                    disclosedClaims = listOf(AttributeClaim("phone_verified", "true")),
                ),
            ),
        ).errOrThrow()

        assertTrue(err is PresentationDisclosureMismatchErr, "unexpected err: $err")
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `開示主張の重複や空の値はエラーになる`() = runTest {
        seedChallenge()
        val duplicateErr = useCase.execute(
            input(
                presentation = presentation.copy(
                    disclosedClaims = listOf(
                        AttributeClaim("email_verified", "true"),
                        AttributeClaim("email_verified", "true"),
                    ),
                ),
            ),
        ).errOrThrow()
        val blankValueErr = useCase.execute(
            input(
                presentation = presentation.copy(
                    disclosedClaims = listOf(AttributeClaim("email_verified", " ")),
                ),
            ),
        ).errOrThrow()

        assertTrue(duplicateErr is PresentationDisclosureMismatchErr, "unexpected err: $duplicateErr")
        assertTrue(blankValueErr is PresentationDisclosureMismatchErr, "unexpected err: $blankValueErr")
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `現エポックの検証鍵がないとエラーになる`() = runTest {
        seedChallenge()
        keyRepository.keys.clear()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is PresentationKeyNotFoundErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("presentation-1"))
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `proof検証に失敗するとエラーになりチャレンジは残る`() = runTest {
        seedChallenge()
        proofVerifier.failWith = PresentationProofInvalidErr("bad proof")

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is PresentationProofInvalidErr, "unexpected err: $err")
        assertEquals("bad proof", err.message)
        assertTrue(challengeRepository.saved.containsKey("presentation-1"))
        assertEquals(1, proofVerifier.verifyCount)
    }

    @Test
    fun `検証成功後の再利用はエラーになる`() = runTest {
        seedChallenge()
        useCase.execute(input()).valueOrThrow()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is PresentationChallengeNotFoundErr, "unexpected err: $err")
        assertEquals(1, proofVerifier.verifyCount)
    }

    @Test
    fun `述語付きチャレンジの検証結果に充足した述語名が記録される`() = runTest {
        val predicateChallenge = challenge.copy(
            disclosureRequest = DisclosureRequest(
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
            ),
        )
        seedChallenge(predicateChallenge)
        val predicatePresentation = presentation.copy(disclosedClaims = emptyList())

        val verified = useCase.execute(input(presentation = predicatePresentation)).valueOrThrow()

        assertTrue(verified.disclosedClaimNames.isEmpty())
        assertEquals(listOf("birth_year", "region"), verified.satisfiedPredicates)

        val json = Json.encodeToString(verified)
        assertFalse(json.contains("2008"), json)
        assertFalse(json.contains("jp"), json)
    }

    @Test
    fun `現エポックの失効アキュムレータがないとエラーになりチャレンジは残る`() = runTest {
        seedChallenge()
        accumulatorRepository.saved.clear()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is RevocationAccumulatorNotFoundErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("presentation-1"))
        assertEquals(0, proofVerifier.verifyCount)
    }

    @Test
    fun `失効アキュムレータが不整合ならエラーになりチャレンジは残る`() = runTest {
        seedChallenge()
        accumulatorRepository.save(accumulator.copy(value = " ")).valueOrThrow()

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is RevocationAccumulatorInvalidErr, "unexpected err: $err")
        assertTrue(challengeRepository.saved.containsKey("presentation-1"))
        assertEquals(0, proofVerifier.verifyCount)
    }
}
