package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * ブラインド発行の途中状態（端末のみが保持する）。
 *
 * 秘密や主張の値を含むため、発行側へ送ってはならない（kidi-privacy.md §3-3）。
 * 発行応答を受け取ったら [AnonymousCredentialBlinder.unblind] で資格情報を確定する。
 *
 * @param credential 確定前の匿名資格情報（秘密・エポック・主張）
 * @param request 発行側へ送ったブラインド発行要求
 * @param blindingSecret アンブラインドに使う端末側の秘密（発行側へ送らない）
 */
@Serializable
data class CredentialIssuanceState(
    val credential: AnonymousCredential,
    val request: CredentialIssuanceRequest,
    val blindingSecret: String,
)
