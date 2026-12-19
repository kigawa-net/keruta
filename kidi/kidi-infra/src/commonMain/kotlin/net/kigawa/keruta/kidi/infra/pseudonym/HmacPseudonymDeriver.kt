package net.kigawa.keruta.kidi.infra.pseudonym

import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.identity.GlobalId
import net.kigawa.keruta.kidi.domain.identity.ServiceScopedId
import net.kigawa.keruta.kidi.domain.pseudonym.PseudonymDeriver
import org.kotlincrypto.macs.hmac.sha2.HmacSHA256
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * [PseudonymDeriver] の HMAC-SHA256 実装。
 *
 * `ServiceScopedId = Base64url(HMAC-SHA256(鍵 = GlobalId 文字列の UTF-8 バイト, メッセージ = ApplicationId 文字列の UTF-8 バイト))`
 *
 * - 鍵素材は GlobalId 文字列そのもの（高エントロピーな Base64url 43 文字を想定）
 * - 出力は HMAC-SHA256 の 32 バイトダイジェストを Base64url（パディングなし・43 文字）でエンコード
 * - 同一の GlobalId と ApplicationId の組に対して常に同じ値を返す（決定的）
 * - 鍵素材はこのインスタンス内で保持せず、呼び出しごとに導出を行う
 */
@OptIn(ExperimentalEncodingApi::class)
class HmacPseudonymDeriver : PseudonymDeriver {

    override fun derive(globalId: GlobalId, applicationId: ApplicationId): ServiceScopedId {
        val mac = HmacSHA256(globalId.value.encodeToByteArray())
        mac.update(applicationId.value.encodeToByteArray())
        return ServiceScopedId(BASE64_URL_SAFE.encode(mac.doFinal()))
    }

    private companion object {
        /** Base64url・パディングなし。32 バイトダイジェストは 43 文字になる */
        private val BASE64_URL_SAFE = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    }
}
