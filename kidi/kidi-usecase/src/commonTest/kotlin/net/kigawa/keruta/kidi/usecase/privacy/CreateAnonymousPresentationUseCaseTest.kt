package net.kigawa.keruta.kidi.usecase.privacy

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.PresentationDisclosureInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationDisclosureMismatchErr
import net.kigawa.keruta.kidi.domain.err.PresentationEpochInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationPredicateInvalidErr
import net.kigawa.keruta.kidi.domain.err.PresentationPredicateUnsatisfiedErr
import net.kigawa.keruta.kidi.domain.err.PresentationProofInvalidErr
import net.kigawa.keruta.kidi.domain.err.RevocationWitnessInvalidErr
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredential
import net.kigawa.keruta.kidi.domain.privacy.AnonymousPresentation
import net.kigawa.keruta.kidi.domain.privacy.AttributeClaim
import net.kigawa.keruta.kidi.domain.privacy.ClaimPredicate
import net.kigawa.keruta.kidi.domain.privacy.DisclosureRequest
import net.kigawa.keruta.kidi.domain.privacy.PredicateOperator
import net.kigawa.keruta.kidi.domain.privacy.PresentationChallenge
import net.kigawa.keruta.kidi.domain.privacy.PresentationContext
import net.kigawa.keruta.kidi.domain.privacy.PresentationId
import net.kigawa.keruta.kidi.domain.privacy.RevocationWitness
import net.kigawa.keruta.kidi.usecase.FakeAnonymousProofGenerator
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class CreateAnonymousPresentationUseCaseTest {

    private val proofGenerator = FakeAnonymousProofGenerator()
    private val useCase = CreateAnonymousPresentationUseCaseImpl(proofGenerator)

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

    private val credential = AnonymousCredential(
        credentialSecret = "top-secret",
        epoch = 3L,
        claims = listOf(
            AttributeClaim(name = "email_verified", value = "true"),
            AttributeClaim(name = "department", value = "engineering"),
        ),
    )

    private val witness = RevocationWitness(epoch = 3L, version = 1L, value = "witness-1")

    private fun input(
        credential: AnonymousCredential = this.credential,
        challenge: PresentationChallenge = this.challenge,
        revocationWitness: RevocationWitness = this.witness,
    ) = CreateAnonymousPresentationInput(credential, challenge, revocationWitness)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `要求された主張だけが開示され秘密や余分な主張は含まれない`() = runTest {
        val presentation = useCase.execute(
            input(credential, challenge),
        ).valueOrThrow()

        assertEquals(PresentationId("presentation-1"), presentation.presentationId)
        assertEquals(3L, presentation.epoch)
        assertEquals("proof-1", presentation.proof)
        assertEquals(
            listOf(AttributeClaim(name = "email_verified", value = "true")),
            presentation.disclosedClaims,
        )
        assertEquals(listOf(AttributeClaim(name = "email_verified", value = "true")), proofGenerator.lastDisclosedClaims)
        assertEquals(credential, proofGenerator.lastCredential)
        assertEquals(challenge, proofGenerator.lastChallenge)
        assertEquals(witness, proofGenerator.lastRevocationWitness)

        val json = Json.encodeToString<AnonymousPresentation>(presentation)
        assertFalse(json.contains("top-secret"), json)
        assertFalse(json.contains("department"), json)
        assertFalse(json.contains("engineering"), json)
    }

    @Test
    fun `要求が空なら主張を開示しない`() = runTest {
        val presentation = useCase.execute(
            input(
                credential,
                challenge.copy(disclosureRequest = DisclosureRequest()),
            ),
        ).valueOrThrow()

        assertTrue(presentation.disclosedClaims.isEmpty())
        assertTrue(proofGenerator.lastDisclosedClaims?.isEmpty() == true)
    }

    @Test
    fun `資格情報に無い要求主張はエラーになりproofを生成しない`() = runTest {
        val err = useCase.execute(
            input(
                credential,
                challenge.copy(
                    disclosureRequest = DisclosureRequest(
                        claimNames = listOf("email_verified", "phone_verified"),
                    ),
                ),
            ),
        ).errOrThrow()

        assertTrue(err is PresentationDisclosureMismatchErr, "unexpected err: $err")
        assertNull(proofGenerator.lastCredential)
    }

    @Test
    fun `エポックが一致しない資格情報は使えない`() = runTest {
        val err = useCase.execute(
            input(credential.copy(epoch = 2L), challenge),
        ).errOrThrow()

        assertTrue(err is PresentationEpochInvalidErr, "unexpected err: $err")
        assertNull(proofGenerator.lastCredential)
    }

    @Test
    fun `空の秘密はエラーになる`() = runTest {
        val err = useCase.execute(
            input(credential.copy(credentialSecret = " "), challenge),
        ).errOrThrow()

        assertTrue(err is PresentationProofInvalidErr, "unexpected err: $err")
        assertNull(proofGenerator.lastCredential)
    }

    @Test
    fun `資格情報に空または重複した主張があるとエラーになる`() = runTest {
        val blankErr = useCase.execute(
            input(
                credential.copy(
                    claims = listOf(
                        AttributeClaim(name = "email_verified", value = "true"),
                        AttributeClaim(name = " ", value = "x"),
                    ),
                ),
                challenge,
            ),
        ).errOrThrow()
        val duplicateErr = useCase.execute(
            input(
                credential.copy(
                    claims = listOf(
                        AttributeClaim(name = "email_verified", value = "true"),
                        AttributeClaim(name = "email_verified", value = "false"),
                    ),
                ),
                challenge,
            ),
        ).errOrThrow()

        assertTrue(blankErr is PresentationDisclosureInvalidErr, "unexpected err: $blankErr")
        assertTrue(duplicateErr is PresentationDisclosureInvalidErr, "unexpected err: $duplicateErr")
        assertNull(proofGenerator.lastCredential)
    }

    @Test
    fun `チャレンジの開示要求に空または重複した主張名があるとエラーになる`() = runTest {
        val blankErr = useCase.execute(
            input(
                credential,
                challenge.copy(disclosureRequest = DisclosureRequest(claimNames = listOf(" "))),
            ),
        ).errOrThrow()
        val duplicateErr = useCase.execute(
            input(
                credential,
                challenge.copy(
                    disclosureRequest = DisclosureRequest(
                        claimNames = listOf("email_verified", "email_verified"),
                    ),
                ),
            ),
        ).errOrThrow()

        assertTrue(blankErr is PresentationDisclosureInvalidErr, "unexpected err: $blankErr")
        assertTrue(duplicateErr is PresentationDisclosureInvalidErr, "unexpected err: $duplicateErr")
        assertNull(proofGenerator.lastCredential)
    }

    @Test
    fun `proof生成が失敗したらエラーを伝播する`() = runTest {
        proofGenerator.failWith = PresentationProofInvalidErr("proof generation failed")

        val err = useCase.execute(input(credential, challenge)).errOrThrow()

        assertTrue(err is PresentationProofInvalidErr, "unexpected err: $err")
        assertEquals("proof generation failed", err.message)
    }

    @Test
    fun `空のproofはエラーになる`() = runTest {
        proofGenerator.proof = " "

        val err = useCase.execute(input(credential, challenge)).errOrThrow()

        assertTrue(err is PresentationProofInvalidErr, "unexpected err: $err")
    }

    @Test
    fun `述語を満たす主張で値を開示せずに提示を生成できる`() = runTest {
        val predicateChallenge = challenge.copy(
            disclosureRequest = DisclosureRequest(
                predicates = listOf(
                    ClaimPredicate(
                        name = "birth_year",
                        operator = PredicateOperator.GREATER_THAN_OR_EQUAL,
                        values = listOf("2008"),
                    ),
                ),
            ),
        )
        val credentialWithYear = credential.copy(
            claims = credential.claims + AttributeClaim(name = "birth_year", value = "2010"),
        )

        val presentation = useCase.execute(
            input(credentialWithYear, predicateChallenge),
        ).valueOrThrow()

        assertTrue(presentation.disclosedClaims.isEmpty())
        assertEquals(credentialWithYear, proofGenerator.lastCredential)
        assertEquals(predicateChallenge, proofGenerator.lastChallenge)

        val json = Json.encodeToString<AnonymousPresentation>(presentation)
        assertFalse(json.contains("2010"), json)
        assertFalse(json.contains("birth_year"), json)
    }

    @Test
    fun `述語を満たさない主張では提示を生成しない`() = runTest {
        val predicate = ClaimPredicate(
            name = "birth_year",
            operator = PredicateOperator.GREATER_THAN_OR_EQUAL,
            values = listOf("2008"),
        )
        val predicateChallenge = challenge.copy(disclosureRequest = DisclosureRequest(predicates = listOf(predicate)))
        val unsatisfied = listOf(
            AttributeClaim(name = "birth_year", value = "2007"),
            AttributeClaim(name = "birth_year", value = "twenty"),
        )

        for (claim in unsatisfied) {
            val err = useCase.execute(
                input(credential.copy(claims = listOf(claim)), predicateChallenge),
            ).errOrThrow()

            assertTrue(err is PresentationPredicateUnsatisfiedErr, "unexpected err: $err")
        }
        val missingErr = useCase.execute(
            input(credential.copy(claims = emptyList()), predicateChallenge),
        ).errOrThrow()

        assertTrue(missingErr is PresentationPredicateUnsatisfiedErr, "unexpected err: $missingErr")
        assertNull(proofGenerator.lastCredential)
    }

    @Test
    fun `EQUALSとIN_SETの述語を評価できる`() = runTest {
        val equalsChallenge = challenge.copy(
            disclosureRequest = DisclosureRequest(
                predicates = listOf(ClaimPredicate(name = "region", operator = PredicateOperator.EQUALS, values = listOf("jp"))),
            ),
        )
        val inSetChallenge = challenge.copy(
            disclosureRequest = DisclosureRequest(
                predicates = listOf(ClaimPredicate(name = "region", operator = PredicateOperator.IN_SET, values = listOf("jp", "us"))),
            ),
        )
        val matching = credential.copy(claims = listOf(AttributeClaim(name = "region", value = "jp")))

        useCase.execute(input(matching, equalsChallenge)).valueOrThrow()
        useCase.execute(input(matching, inSetChallenge)).valueOrThrow()

        val mismatched = matching.copy(claims = listOf(AttributeClaim(name = "region", value = "us")))
        val err = useCase.execute(
            input(mismatched, equalsChallenge),
        ).errOrThrow()

        assertTrue(err is PresentationPredicateUnsatisfiedErr, "unexpected err: $err")
    }

    @Test
    fun `整形式でない述語はエラーになりproofを生成しない`() = runTest {
        val malformedChallenge = challenge.copy(
            disclosureRequest = DisclosureRequest(
                predicates = listOf(
                    ClaimPredicate(
                        name = "birth_year",
                        operator = PredicateOperator.GREATER_THAN_OR_EQUAL,
                        values = listOf("abc"),
                    ),
                ),
            ),
        )

        val err = useCase.execute(
            input(credential, malformedChallenge),
        ).errOrThrow()

        assertTrue(err is PresentationPredicateInvalidErr, "unexpected err: $err")
        assertNull(proofGenerator.lastCredential)
    }

    @Test
    fun `失効witnessのエポックがチャレンジと一致しないとエラーになる`() = runTest {
        val err = useCase.execute(
            input(revocationWitness = witness.copy(epoch = 2L)),
        ).errOrThrow()

        assertTrue(err is RevocationWitnessInvalidErr, "unexpected err: $err")
        assertNull(proofGenerator.lastCredential)
    }

    @Test
    fun `空の失効witnessはエラーになりproofを生成しない`() = runTest {
        val blankValueErr = useCase.execute(
            input(revocationWitness = witness.copy(value = " ")),
        ).errOrThrow()
        val negativeVersionErr = useCase.execute(
            input(revocationWitness = witness.copy(version = -1L)),
        ).errOrThrow()

        assertTrue(blankValueErr is RevocationWitnessInvalidErr, "unexpected err: $blankValueErr")
        assertTrue(negativeVersionErr is RevocationWitnessInvalidErr, "unexpected err: $negativeVersionErr")
        assertNull(proofGenerator.lastCredential)
    }
}
