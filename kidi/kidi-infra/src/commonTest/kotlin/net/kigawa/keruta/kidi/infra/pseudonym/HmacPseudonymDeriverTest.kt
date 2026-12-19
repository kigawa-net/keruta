package net.kigawa.keruta.kidi.infra.pseudonym

import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.identity.GlobalId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class HmacPseudonymDeriverTest {

    private val deriver = HmacPseudonymDeriver()

    @Test
    fun `RFC4231 TC2 と同一の導出結果になる`() {
        // HMAC-SHA256(key = "Jefe", data = "what do ya want for nothing?")
        // = 5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843
        // → Base64url（パディングなし）
        val id = deriver.derive(GlobalId("Jefe"), ApplicationId("what do ya want for nothing?"))

        assertEquals("W9zBRr9gdU5qBCQmCJV1x1oAPwidJzmDnexYuWTsOEM", id.value)
    }

    @Test
    fun `同一入力で常に同じServiceScopedIdが返る`() {
        val first = deriver.derive(GlobalId("global-1"), ApplicationId("app-1"))
        val second = deriver.derive(GlobalId("global-1"), ApplicationId("app-1"))

        assertEquals(first, second)
    }

    @Test
    fun `別インスタンスでも同一入力なら同じServiceScopedIdが返る`() {
        val first = HmacPseudonymDeriver().derive(GlobalId("global-1"), ApplicationId("app-1"))
        val second = HmacPseudonymDeriver().derive(GlobalId("global-1"), ApplicationId("app-1"))

        assertEquals(first, second)
    }

    @Test
    fun `ApplicationIdが異なれば異なるServiceScopedIdが返る`() {
        val first = deriver.derive(GlobalId("global-1"), ApplicationId("app-1"))
        val second = deriver.derive(GlobalId("global-1"), ApplicationId("app-2"))

        assertNotEquals(first, second)
    }

    @Test
    fun `GlobalIdが異なれば異なるServiceScopedIdが返る`() {
        val first = deriver.derive(GlobalId("global-1"), ApplicationId("app-1"))
        val second = deriver.derive(GlobalId("global-2"), ApplicationId("app-1"))

        assertNotEquals(first, second)
    }

    @Test
    fun `出力は43文字のBase64url`() {
        val id = deriver.derive(GlobalId("global-1"), ApplicationId("app-1"))

        assertEquals(43, id.value.length)
        assertTrue(
            id.value.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' },
            "unexpected value: ${id.value}",
        )
    }
}
