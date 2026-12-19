package net.kigawa.keruta.kidi.domain.jwt

import net.kigawa.keruta.kidi.domain.err.JwtIssueErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * JWT の発行ポート。
 *
 * [KidiJwtClaims] を compact serialization の JWT に変換し署名する。
 * 署名には [ThresholdSigner]（Verifier Network の閾値署名）を用いる。
 * 実装は後続フェーズで提供する。
 */
interface JwtIssuer {

    /** クレームを署名付き JWT に変換する。失敗時は [JwtIssueErr] を返す。 */
    fun issue(claims: KidiJwtClaims): Res<SignedJwt, KidiErr>
}
