package net.kigawa.keruta.kidi.domain.verifier

import kotlinx.serialization.json.Json
import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VerifierModelTest {

    private val challenge = Challenge(
        challengeId = ChallengeId("challenge-1"),
        credentialId = "credential-1",
        kind = CredentialKind.EMAIL,
        codeHash = "hash-1",
        expiresAtEpochMs = 1797530700000,
    )

    @Test
    fun `Challengeのフィールド名でシリアライズされる`() {
        val json = Json.encodeToString(challenge)

        assertTrue(json.contains("\"challengeId\":{\"value\":\"challenge-1\"}"), json)
        assertTrue(json.contains("\"credentialId\":\"credential-1\""), json)
        assertTrue(json.contains("\"kind\":\"EMAIL\""), json)
        assertTrue(json.contains("\"codeHash\":\"hash-1\""), json)
        assertTrue(json.contains("\"expiresAtEpochMs\":1797530700000"), json)
    }

    @Test
    fun `ChallengeはJSONから等価に戻る`() {
        val decoded = Json.decodeFromString<Challenge>(Json.encodeToString(challenge))

        assertEquals(challenge, decoded)
    }

    @Test
    fun `AuthenticationProofのフィールド名でシリアライズされる`() {
        val proof = AuthenticationProof(
            credentialId = "credential-1",
            kind = CredentialKind.OTP,
            issuedAtEpochMs = 1797530400000,
        )

        val json = Json.encodeToString(proof)

        assertTrue(json.contains("\"credentialId\":\"credential-1\""), json)
        assertTrue(json.contains("\"kind\":\"OTP\""), json)
        assertTrue(json.contains("\"issuedAtEpochMs\":1797530400000"), json)
        assertEquals(proof, Json.decodeFromString(json))
    }

    @Test
    fun `VerifierBindingのフィールド名でシリアライズされる`() {
        val binding = VerifierBinding(
            credentialId = "credential-1",
            kind = CredentialKind.PASSKEY,
            operatorId = "operator-d",
        )

        val json = Json.encodeToString(binding)

        assertTrue(json.contains("\"credentialId\":\"credential-1\""), json)
        assertTrue(json.contains("\"kind\":\"PASSKEY\""), json)
        assertTrue(json.contains("\"operatorId\":\"operator-d\""), json)
        assertEquals(binding, Json.decodeFromString(json))
    }
}
