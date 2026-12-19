package net.kigawa.keruta.kidi.infra.verifier

import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class HmacCredentialIdDeriverTest {

    private val key = "deriver-test-key".encodeToByteArray()
    private val deriver = HmacCredentialIdDeriver(key)

    @Test
    fun `同一の鍵と入力で常に同じcredentialIdが返る`() {
        val first = deriver.derive(CredentialKind.EMAIL, "user@example.com")
        val second = deriver.derive(CredentialKind.EMAIL, "user@example.com")

        assertEquals(first, second)
        assertEquals(first, HmacCredentialIdDeriver(key).derive(CredentialKind.EMAIL, "user@example.com"))
    }

    @Test
    fun `鍵が異なれば異なるcredentialIdが返る`() {
        val other = HmacCredentialIdDeriver("another-key".encodeToByteArray())
            .derive(CredentialKind.EMAIL, "user@example.com")

        assertNotEquals(deriver.derive(CredentialKind.EMAIL, "user@example.com"), other)
    }

    @Test
    fun `種別が異なれば異なるcredentialIdが返る`() {
        val email = deriver.derive(CredentialKind.EMAIL, "user@example.com")
        val otp = deriver.derive(CredentialKind.OTP, "user@example.com")

        assertNotEquals(email, otp)
    }

    @Test
    fun `属性が異なれば異なるcredentialIdが返る`() {
        val first = deriver.derive(CredentialKind.EMAIL, "user1@example.com")
        val second = deriver.derive(CredentialKind.EMAIL, "user2@example.com")

        assertNotEquals(first, second)
    }

    @Test
    fun `出力は43文字のBase64url`() {
        val credentialId = deriver.derive(CredentialKind.EMAIL, "user@example.com")

        assertEquals(43, credentialId.length)
        assertTrue(
            credentialId.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' },
            "unexpected value: $credentialId",
        )
    }
}
