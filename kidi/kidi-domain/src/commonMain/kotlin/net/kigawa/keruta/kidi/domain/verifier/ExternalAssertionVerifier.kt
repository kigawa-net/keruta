package net.kigawa.keruta.kidi.domain.verifier

import net.kigawa.keruta.kidi.domain.err.ExternalAssertionInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 外部アサーション（ID トークン）の検証ポート。
 *
 * 外部 IdP（kise 等）が発行した ID トークンを検証し、認証済みの
 * [ExternalIdentity] を返す。署名検証には発行者の JWKS を使う
 * （kicp.md の `JwtVerifier` に相当する処理）。
 *
 * 実装は後続フェーズで提供する（[net.kigawa.keruta.kidi.domain.jwt.JwtIssuer] と同じ扱い）。
 * JWKS 取得・キャッシュ・署名検証の KMP 実装が未確定のため、
 * 本フェーズはポートとテスト用 Fake だけで定義する。
 */
interface ExternalAssertionVerifier {

    /** ID トークンを検証する。不正な場合は [ExternalAssertionInvalidErr] を返す。 */
    fun verify(idToken: String): Res<ExternalIdentity, KidiErr>
}
