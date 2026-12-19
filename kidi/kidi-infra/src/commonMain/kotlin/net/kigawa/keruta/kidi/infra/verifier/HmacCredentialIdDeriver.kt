package net.kigawa.keruta.kidi.infra.verifier

import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.verifier.CredentialIdDeriver
import org.kotlincrypto.macs.hmac.sha2.HmacSHA256
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * [CredentialIdDeriver] の HMAC-SHA256 実装。
 *
 * `credentialId = Base64url(HMAC-SHA256(鍵 = サーバー側の鍵, メッセージ = kind + 改行 + 属性))`
 *
 * - 属性値そのものではなく導出結果だけを保持する（kidi-design.md §12）
 * - 種別をメッセージに混ぜ、別種別（email / OTP 等）で同一属性でも衝突しない
 * - 鍵はコンストラクタで注入する。再起動後も同じ属性から同じ credentialId を導出できる
 * - 属性の正規化（trim・小文字化）は呼び出し側（usecase）で行う
 */
@OptIn(ExperimentalEncodingApi::class)
class HmacCredentialIdDeriver(private val key: ByteArray) : CredentialIdDeriver {

    override fun derive(kind: CredentialKind, attribute: String): String {
        val mac = HmacSHA256(key)
        mac.update(kind.name.encodeToByteArray())
        mac.update(SEPARATOR)
        mac.update(attribute.encodeToByteArray())
        return BASE64_URL_SAFE.encode(mac.doFinal())
    }

    private companion object {
        /** kind と属性の区切り（属性に同じ文字列が含まれても一意になる） */
        private val SEPARATOR = byteArrayOf('\n'.code.toByte())

        /** Base64url・パディングなし。32 バイトダイジェストは 43 文字になる */
        private val BASE64_URL_SAFE = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    }
}
