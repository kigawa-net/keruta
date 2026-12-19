package net.kigawa.keruta.kidi.infra.verifier

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SecureRandomChallengeCodeGeneratorTest {

    private val generator = SecureRandomChallengeCodeGenerator()

    @Test
    fun `コードは6桁数字で0以上1000000未満`() {
        repeat(1000) {
            val code = generator.generate()

            assertEquals(6, code.length, "unexpected code: $code")
            assertTrue(code.all { it in '0'..'9' }, "unexpected code: $code")
            assertTrue(code.toInt() in 0..999999, "unexpected code: $code")
        }
    }

    @Test
    fun `連続生成で同じコードが返り続けることはない`() {
        val codes = (0 until 1000).map { generator.generate() }

        assertTrue(codes.distinct().size > 1, "codes must vary")
    }
}
