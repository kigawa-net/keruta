package net.kigawa.keruta.kidi.domain.verifier

import kotlinx.serialization.Serializable

/**
 * 外部認証基盤（kise / KICP 連携先）で認証されたユーザーの識別子。
 *
 * KICP の `IdentityId`（`"{issuer}:{subject}"`、kicp.md §IdentityId）に対応する。
 * kidi では credentialId への導出に使う中間表現としてのみ保持し、
 * 属性値は含まない（kidi-design.md §12）。
 *
 * @param issuer ID トークンの発行者（idServer の issuer URL）
 * @param subject 発行者内のユーザー識別子
 */
@Serializable
data class ExternalIdentity(
    val issuer: String,
    val subject: String,
)
