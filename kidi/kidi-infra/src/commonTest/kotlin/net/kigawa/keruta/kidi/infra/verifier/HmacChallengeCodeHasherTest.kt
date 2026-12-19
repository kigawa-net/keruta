package net.kigawa.keruta.kidi.infra.verifier

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class HmacChallengeCodeHasherTest {

    private val key = "hasher-test-key".encodeToByteArray()
    private val hasher = HmacChallengeCodeHasher(key)

    @Test
    fun `同一の鍵とコードで常に同じハッシュが返る`() {
        val first = hasher.hash("123456")
        val second = hasher.hash("123456")

        assertEquals(first, second)
        assertEquals(first, HmacChallengeCodeHasher(key).hash("123456"))
    }

    @Test
    fun `コードの平文は返らない`() {
        val hash = hasher.hash("123456")

        assertNotEquals("123456", hash)
        assertFalse(hash.contains("123456"))
    }

    @Test
    fun `鍵が異なれば異なるハッシュが返る`() {
        val other = HmacChallengeCodeHasher("another-key".encodeToByteArray()).hash("123456")

        assertNotEquals(hasher.hash("123456"), other)
    }

    @Test
    fun `コードが異なれば異なるハッシュが返る`() {
        assertNotEquals(hasher.hash("123456"), hasher.hash("123457"))
    }

    @Test
    fun `出力は43文字のBase64url`() {
        val hash = hasher.hash("123456")

        assertEquals(43, hash.length)
        assertTrue(
            hash.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' },
            "unexpected value: $hash",
        )
    }
}
