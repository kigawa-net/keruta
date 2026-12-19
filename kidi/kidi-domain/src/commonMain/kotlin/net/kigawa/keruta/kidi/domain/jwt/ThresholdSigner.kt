package net.kigawa.keruta.kidi.domain.jwt

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.ThresholdSignErr
import net.kigawa.kodel.api.err.Res

/**
 * 閾値署名のポート。
 *
 * Verifier Network のノード群による t-of-n 閾値署名を抽象する。
 * 鍵の分散生成（DKG）や部分署名の収集・合成プロトコルは後続フェーズで設計する
 * （kidi-design.md「13. 今後の設計項目」の「JWT 発行・閾値署名プロトコル」）。
 * 本ポートは発行側（JwtIssuer）から見ると「署名と検証だけを提供する」抽象として定義する。
 */
interface ThresholdSigner {

    /** メッセージに閾値署名を付与する。失敗時は [ThresholdSignErr] を返す。 */
    fun sign(message: String): Res<ThresholdSignature, KidiErr>

    /** 閾値署名を検証する。 */
    fun verify(message: String, signature: ThresholdSignature): Res<Unit, KidiErr>
}
