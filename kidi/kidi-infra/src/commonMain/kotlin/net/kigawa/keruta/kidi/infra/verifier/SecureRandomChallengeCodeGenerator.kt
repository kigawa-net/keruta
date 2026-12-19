package net.kigawa.keruta.kidi.infra.verifier

import net.kigawa.keruta.kidi.domain.verifier.ChallengeCodeGenerator
import org.kotlincrypto.random.CryptoRand

/**
 * [ChallengeCodeGenerator] の暗号学的乱数実装。
 *
 * 0 以上 1000000 未満の値を 6 桁数字（先頭 0埋め）で生成する。
 * 乱数源は KotlinCrypto の CryptoRand（各プラットフォームの暗号学的乱数源）。
 *
 * 32 ビット値をそのまま割ると偏りが生じるため、`1000000 の倍数で割り切れる最大値`
 * 未満の値だけを受け入れる棄却サンプリングで一様にする。
 */
class SecureRandomChallengeCodeGenerator : ChallengeCodeGenerator {

    override fun generate(): String {
        while (true) {
            val bytes = ByteArray(UINT_BYTES)
            CryptoRand.Default.nextBytes(bytes)
            val value =
                (bytes[0].toUInt() shl 24) or
                    (bytes[1].toUInt() shl 16) or
                    (bytes[2].toUInt() shl 8) or
                    bytes[3].toUInt()
            if (value < REJECTION_LIMIT) {
                return (value % CODE_SPACE).toString().padStart(CODE_DIGITS, '0')
            }
        }
    }

    private companion object {
        /** コードの桁数（6 桁 = 0 〜 999999） */
        private const val CODE_DIGITS = 6
        private const val CODE_SPACE = 1_000_000u

        /** 32 ビットの最大値 2^32 = 4294967296。1000000 で割り切れる最大値は 4294000000 */
        private const val REJECTION_LIMIT = 4_294_000_000u
        private const val UINT_BYTES = 4
    }
}
