package net.kigawa.keruta.kidi.domain.revocation

import net.kigawa.keruta.kidi.domain.err.CredentialAlreadyRevokedErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * Credential 失効レジストリのポート。
 *
 * 認証情報の失効を記録し、失効済みかどうかを照会する。
 * 認証証明の発行フローではこの照会結果を検証に組み込む
 * （VerifyExternalAssertionUseCase が利用する）。
 * 分散レジストリ（P2P ネットワーク）の実装は後続フェーズで提供する。
 */
interface CredentialRevocationRepository {

    /** 認証情報を失効させる。既に失効済みの場合は [CredentialAlreadyRevokedErr] を返す。 */
    fun revoke(record: RevocationRecord): Res<RevocationRecord, KidiErr>

    /** 認証情報の失効記録を取得する。未失効なら `Res.Ok(null)` を返す。 */
    fun findRevocation(credentialId: String): Res<RevocationRecord?, KidiErr>
}
