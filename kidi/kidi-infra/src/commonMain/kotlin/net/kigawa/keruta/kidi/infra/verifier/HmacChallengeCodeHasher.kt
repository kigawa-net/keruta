package net.kigawa.keruta.kidi.infra.verifier

import net.kigawa.keruta.kidi.domain.verifier.ChallengeCodeHasher
import org.kotlincrypto.macs.hmac.sha2.HmacSHA256
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * [ChallengeCodeHasher] の HMAC-SHA256 実装。
 *
 * `hash = Base64url(HMAC-SHA256(鍵 = サーバー側の鍵, メッセージ = code))`
 *
 * - コードの平文は保存せず、ハッシュ（公開検証材料）だけを保存する（kidi-design.md §6・§12）
 * - 鍵付き HMAC により、チャレンジ保存先が漏えいしても 6 桁コードの総当たりで復元されにくい
 * - 鍵はコンストラクタで注入する
 */
@OptIn(ExperimentalEncodingApi::class)
class HmacChallengeCodeHasher(private val key: ByteArray) : ChallengeCodeHasher {

    override fun hash(code: String): String {
        val mac = HmacSHA256(key)
        mac.update(code.encodeToByteArray())
        return BASE64_URL_SAFE.encode(mac.doFinal())
    }

    private companion object {
        /** Base64url・パディングなし。32 バイトダイジェストは 43 文字になる */
        private val BASE64_URL_SAFE = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    }
}
