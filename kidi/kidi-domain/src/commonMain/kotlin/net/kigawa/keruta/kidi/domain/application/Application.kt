package net.kigawa.keruta.kidi.domain.application

import kotlinx.serialization.Serializable

/**
 * kidi に登録されたアプリケーション（OIDC のクライアント）。
 *
 * applicationId は JWT の aud にも使われる（kidi-design.md §10）。
 * 認証フローで使う redirect_uri のホワイトリストを持つ。
 */
@Serializable
data class Application(
    val applicationId: ApplicationId,
    val name: String,
    val redirectUris: List<String>,
)
