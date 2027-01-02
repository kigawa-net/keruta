package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.json.Json
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PrivacyModelTest {

    private val challenge = PresentationChallenge(
        presentationId = PresentationId("presentation-1"),
        nonce = "nonce-1",
        context = PresentationContext(
            audience = ApplicationId("app-1"),
            requestDigest = "digest-1",
        ),
        disclosureRequest = DisclosureRequest(claimNames = listOf("email_verified")),
        epoch = 1L,
        expiresAtEpochMs = 1797530700000,
    )

    private val presentation = AnonymousPresentation(
        presentationId = PresentationId("presentation-1"),
        epoch = 1L,
        proof = "proof-1",
        disclosedClaims = listOf(AttributeClaim(name = "email_verified", value = "true")),
    )

    @Test
    fun `PresentationChallengeのフィールド名でシリアライズされる`() {
        val json = Json.encodeToString(challenge)

        assertTrue(json.contains("\"presentationId\":{\"value\":\"presentation-1\"}"), json)
        assertTrue(json.contains("\"nonce\":\"nonce-1\""), json)
        assertTrue(
            json.contains("\"context\":{\"audience\":{\"value\":\"app-1\"},\"requestDigest\":\"digest-1\"}"),
            json,
        )
        assertTrue(json.contains("\"disclosureRequest\":{\"claimNames\":[\"email_verified\"]}"), json)
        assertTrue(json.contains("\"epoch\":1"), json)
        assertTrue(json.contains("\"expiresAtEpochMs\":1797530700000"), json)
        assertEquals(challenge, Json.decodeFromString(json))
    }

    @Test
    fun `AnonymousPresentationのフィールド名でシリアライズされる`() {
        val json = Json.encodeToString(presentation)

        assertTrue(json.contains("\"presentationId\":{\"value\":\"presentation-1\"}"), json)
        assertTrue(json.contains("\"epoch\":1"), json)
        assertTrue(json.contains("\"proof\":\"proof-1\""), json)
        assertTrue(json.contains("\"disclosedClaims\":[{\"name\":\"email_verified\",\"value\":\"true\"}]"), json)
        assertEquals(presentation, Json.decodeFromString(json))
    }

    @Test
    fun `AnonymousPresentationに相関識別子や秘密が含まれない`() {
        val json = Json.encodeToString(presentation)

        assertFalse(json.contains("credentialId"), json)
        assertFalse(json.contains("globalId"), json)
        assertFalse(json.contains("credentialSecret"), json)
        assertFalse(json.contains("serviceScopedId"), json)
    }

    @Test
    fun `VerifiedAnonymousProofは主張名だけを持ち属性値を含まない`() {
        val verified = VerifiedAnonymousProof(
            presentationId = PresentationId("presentation-1"),
            epoch = 1L,
            disclosedClaimNames = listOf("email_verified"),
            verifiedAtEpochMs = 1797530400000,
        )

        val json = Json.encodeToString(verified)

        assertTrue(json.contains("\"disclosedClaimNames\":[\"email_verified\"]"), json)
        assertTrue(json.contains("\"verifiedAtEpochMs\":1797530400000"), json)
        assertFalse(json.contains("\"disclosedClaims\""), json)
        assertFalse(json.contains("credentialId"), json)
        assertFalse(json.contains("globalId"), json)
        assertEquals(verified, Json.decodeFromString(json))
    }

    @Test
    fun `CredentialIssuanceRequestのフィールド名でシリアライズされ秘密や属性値を含まない`() {
        val request = CredentialIssuanceRequest(
            requestId = CredentialIssuanceId("issuance-1"),
            blindedCommitment = "blinded-1",
            claimNames = listOf("email_verified"),
            epoch = 2L,
        )

        val json = Json.encodeToString(request)

        assertTrue(json.contains("\"requestId\":{\"value\":\"issuance-1\"}"), json)
        assertTrue(json.contains("\"blindedCommitment\":\"blinded-1\""), json)
        assertTrue(json.contains("\"claimNames\":[\"email_verified\"]"), json)
        assertTrue(json.contains("\"epoch\":2"), json)
        assertFalse(json.contains("credentialSecret"), json)
        assertFalse(json.contains("\"true\""), json)
        assertEquals(request, Json.decodeFromString(json))
    }

    @Test
    fun `CredentialIssuanceStateとResponseはJSONから等価に戻る`() {
        val credential = AnonymousCredential(
            credentialSecret = "secret-1",
            epoch = 2L,
            claims = listOf(AttributeClaim(name = "email_verified", value = "true")),
        )
        val request = CredentialIssuanceRequest(
            requestId = CredentialIssuanceId("issuance-1"),
            blindedCommitment = "blinded-1",
            claimNames = listOf("email_verified"),
            epoch = 2L,
        )
        val state = CredentialIssuanceState(
            credential = credential,
            request = request,
            blindingSecret = "blinding-1",
        )
        val response = CredentialIssuanceResponse(
            requestId = CredentialIssuanceId("issuance-1"),
            blindSignature = "signature-1",
            epoch = 2L,
        )

        assertEquals(state, Json.decodeFromString(Json.encodeToString(state)))
        val responseJson = Json.encodeToString(response)
        assertTrue(responseJson.contains("\"requestId\":{\"value\":\"issuance-1\"}"), responseJson)
        assertTrue(responseJson.contains("\"blindSignature\":\"signature-1\""), responseJson)
        assertTrue(responseJson.contains("\"epoch\":2"), responseJson)
        assertEquals(response, Json.decodeFromString(responseJson))
    }

    @Test
    fun `AnonymousCredentialとAttributeClaimはJSONから等価に戻る`() {
        val credential = AnonymousCredential(
            credentialSecret = "secret-1",
            epoch = 2L,
            claims = listOf(AttributeClaim(name = "email_verified", value = "true")),
        )

        assertEquals(credential, Json.decodeFromString(Json.encodeToString(credential)))
        assertEquals(
            DisclosureRequest(claimNames = listOf("email_verified")),
            Json.decodeFromString(Json.encodeToString(DisclosureRequest(claimNames = listOf("email_verified")))),
        )
    }

    @Test
    fun `ClaimPredicateのフィールド名でシリアライズされる`() {
        val predicate = ClaimPredicate(
            name = "birth_year",
            operator = PredicateOperator.GREATER_THAN_OR_EQUAL,
            values = listOf("2008"),
        )

        val json = Json.encodeToString(predicate)

        assertTrue(json.contains("\"name\":\"birth_year\""), json)
        assertTrue(json.contains("\"operator\":\"GREATER_THAN_OR_EQUAL\""), json)
        assertTrue(json.contains("\"values\":[\"2008\"]"), json)
        assertEquals(predicate, Json.decodeFromString(json))
    }

    @Test
    fun `DisclosureRequestは述語を含めてシリアライズされる`() {
        val request = DisclosureRequest(
            claimNames = listOf("email_verified"),
            predicates = listOf(
                ClaimPredicate(
                    name = "birth_year",
                    operator = PredicateOperator.GREATER_THAN_OR_EQUAL,
                    values = listOf("2008"),
                ),
            ),
        )

        val json = Json.encodeToString(request)

        assertTrue(json.contains("\"claimNames\":[\"email_verified\"]"), json)
        assertTrue(
            json.contains("\"predicates\":[{\"name\":\"birth_year\",\"operator\":\"GREATER_THAN_OR_EQUAL\",\"values\":[\"2008\"]}]"),
            json,
        )
        assertEquals(request, Json.decodeFromString(json))
    }

    @Test
    fun `VerifiedAnonymousProofは充足した述語名を記録し値を含まない`() {
        val verified = VerifiedAnonymousProof(
            presentationId = PresentationId("presentation-1"),
            epoch = 1L,
            disclosedClaimNames = listOf("email_verified"),
            satisfiedPredicates = listOf("birth_year"),
            verifiedAtEpochMs = 1797530400000,
        )

        val json = Json.encodeToString(verified)

        assertTrue(json.contains("\"satisfiedPredicates\":[\"birth_year\"]"), json)
        assertFalse(json.contains("2008"), json)
        assertFalse(json.contains("2010"), json)
        assertEquals(verified, Json.decodeFromString(json))
    }

    @Test
    fun `RevocationAccumulatorとRevocationWitnessはJSONから等価に戻る`() {
        val accumulator = RevocationAccumulator(epoch = 2L, version = 1L, value = "acc-2-v1")
        val witness = RevocationWitness(epoch = 2L, version = 1L, value = "witness-1")

        val accumulatorJson = Json.encodeToString(accumulator)
        assertTrue(accumulatorJson.contains("\"epoch\":2"), accumulatorJson)
        assertTrue(accumulatorJson.contains("\"version\":1"), accumulatorJson)
        assertTrue(accumulatorJson.contains("\"value\":\"acc-2-v1\""), accumulatorJson)
        assertEquals(accumulator, Json.decodeFromString(accumulatorJson))

        val witnessJson = Json.encodeToString(witness)
        assertFalse(witnessJson.contains("credentialId"), witnessJson)
        assertFalse(witnessJson.contains("credentialSecret"), witnessJson)
        assertEquals(witness, Json.decodeFromString(witnessJson))
    }

    @Test
    fun `VerifiedAnonymousProofは失効アキュムレータの版を記録する`() {
        val verified = VerifiedAnonymousProof(
            presentationId = PresentationId("presentation-1"),
            epoch = 2L,
            disclosedClaimNames = listOf("email_verified"),
            satisfiedPredicates = emptyList(),
            revocationVersion = 2L,
            verifiedAtEpochMs = 1797530400000,
        )

        val json = Json.encodeToString(verified)

        assertTrue(json.contains("\"revocationVersion\":2"), json)
        assertEquals(verified, Json.decodeFromString(json))
    }
}
