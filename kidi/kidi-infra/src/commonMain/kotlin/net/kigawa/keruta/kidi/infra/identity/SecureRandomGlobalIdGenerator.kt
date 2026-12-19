package net.kigawa.keruta.kidi.infra.identity

import net.kigawa.keruta.kidi.domain.identity.GlobalId
import net.kigawa.keruta.kidi.domain.identity.GlobalIdGenerator
import org.kotlincrypto.random.CryptoRand
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * [GlobalIdGenerator] の暗号学的乱数実装。
 *
 * 256 ビット（32 バイト）のランダム値を Base64url（パディングなし・43 文字）でエンコードした文字列を
 * GlobalId として生成する。乱数源は KotlinCrypto の CryptoRand（各プラットフォームの
 * 暗号学的乱数源: /dev/urandom, Web Crypto の getRandomValues 等）。
 */
@OptIn(ExperimentalEncodingApi::class)
class SecureRandomGlobalIdGenerator : GlobalIdGenerator {

    override fun generate(): GlobalId = GlobalId(
        BASE64_URL_SAFE.encode(CryptoRand.Default.nextBytes(ByteArray(RANDOM_BYTES))),
    )

    private companion object {
        /** 256 ビットのランダム値。Base64url エンコード後は 43 文字になる */
        private const val RANDOM_BYTES = 32

        /** Base64url・パディングなし */
        private val BASE64_URL_SAFE = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    }
}
