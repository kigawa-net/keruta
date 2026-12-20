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

    @Test
    fun `PublicKeyCredentialのフィールド名でシリアライズされる`() {
        val credential = PublicKeyCredential(
            credentialId = "credential-1",
            kind = CredentialKind.PUBLIC_KEY,
            algorithm = "EdDSA",
            publicKey = "pk-base64url",
        )

        val json = Json.encodeToString(credential)

        assertTrue(json.contains("\"credentialId\":\"credential-1\""), json)
        assertTrue(json.contains("\"kind\":\"PUBLIC_KEY\""), json)
        assertTrue(json.contains("\"algorithm\":\"EdDSA\""), json)
        assertTrue(json.contains("\"publicKey\":\"pk-base64url\""), json)
        assertEquals(credential, Json.decodeFromString(json))
    }

    @Test
    fun `登録チャレンジはJSONから等価に戻る`() {
        val challenge = RegistrationChallenge(
            challengeId = ChallengeId("challenge-1"),
            kind = CredentialKind.PASSKEY,
            algorithm = "ES256",
            publicKey = "pk-base64url",
            expiresAtEpochMs = 1797530700000,
        )

        val json = Json.encodeToString(challenge)

        assertTrue(json.contains("\"algorithm\":\"ES256\""), json)
        assertTrue(json.contains("\"expiresAtEpochMs\":1797530700000"), json)
        assertEquals(challenge, Json.decodeFromString(json))
    }

    @Test
    fun `認証チャレンジはJSONから等価に戻る`() {
        val challenge = AuthChallenge(
            challengeId = ChallengeId("challenge-1"),
            credentialId = "credential-1",
            kind = CredentialKind.PUBLIC_KEY,
            expiresAtEpochMs = 1797530700000,
        )

        assertEquals(challenge, Json.decodeFromString(Json.encodeToString(challenge)))
    }
}
