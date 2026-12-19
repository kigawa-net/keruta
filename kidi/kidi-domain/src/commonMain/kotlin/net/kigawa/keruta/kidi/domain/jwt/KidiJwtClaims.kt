package net.kigawa.keruta.kidi.domain.jwt

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * kidi が発行する JWT のクレーム。
 *
 * JWT 仕様（RFC 7519）に従い [issuedAtEpochSec] / [expiresAtEpochSec] は秒（NumericDate）で保持する。
 * Global ID や個人情報は含めない。sub にはサービスごとに異なる仮名ID（ServiceScopedId）を入れる
 * （kidi-design.md §10）。
 *
 * @param issuer ネットワーク全体で共通の発行者（iss）
 * @param subject サービスごとに異なる仮名ID（sub）
 * @param audience 対象アプリケーション（aud）
 * @param permissions アプリケーションに許可された権限
 * @param issuedAtEpochSec 発行時刻（秒）
 * @param expiresAtEpochSec 失効時刻（秒）
 * @param jwtId トークンの一意識別子（jti）
 */
@Serializable
data class KidiJwtClaims(
    @SerialName("iss") val issuer: String,
    @SerialName("sub") val subject: String,
    @SerialName("aud") val audience: String,
    @SerialName("permissions") val permissions: List<String>,
    @SerialName("iat") val issuedAtEpochSec: Long,
    @SerialName("exp") val expiresAtEpochSec: Long,
    @SerialName("jti") val jwtId: String,
)
