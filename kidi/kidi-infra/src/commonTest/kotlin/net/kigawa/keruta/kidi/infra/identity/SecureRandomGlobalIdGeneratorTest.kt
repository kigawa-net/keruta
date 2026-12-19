package net.kigawa.keruta.kidi.infra.identity

import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.infra.pseudonym.HmacPseudonymDeriver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SecureRandomGlobalIdGeneratorTest {

    private val generator = SecureRandomGlobalIdGenerator()

    @Test
    fun `生成したGlobalIdは43文字のBase64url`() {
        val id = generator.generate()

        assertEquals(43, id.value.length)
        assertTrue(
            id.value.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' },
            "unexpected value: ${id.value}",
        )
    }

    @Test
    fun `生成したGlobalIdは毎回異なる`() {
        val values = (1..20).map { generator.generate().value }.toSet()

        assertEquals(20, values.size)
    }

    @Test
    fun `生成したGlobalIdはHmacPseudonymDeriverで導出できる`() {
        val id = generator.generate()

        val serviceScopedId = HmacPseudonymDeriver().derive(id, ApplicationId("app-1"))

        assertEquals(43, serviceScopedId.value.length)
    }
}
