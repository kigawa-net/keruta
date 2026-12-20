package net.kigawa.keruta.kidi.domain.verifier

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 署名検証ポート。
 *
 * 登録済みの公開鍵で [message] に対する [signature] を検証する。
 * 署名が不正な場合は Err を返す（呼び出し側で SignatureInvalidErr に変換される）。
 *
 * 実装は後続フェーズで提供する（[net.kigawa.keruta.kidi.domain.jwt.JwtIssuer] と同じ扱い）。
 * KMP 共通コードで利用できる署名ライブラリの選定が未確定のため、
 * 本フェーズはポートとテスト用 Fake だけで定義する。
 */
interface SignatureVerifier {

    /** 署名を検証する。不正な場合は Err を返す。 */
    fun verify(
        algorithm: String,
        publicKey: String,
        message: String,
        signature: String,
    ): Res<Unit, KidiErr>
}
