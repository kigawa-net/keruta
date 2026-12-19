package net.kigawa.keruta.kidi.domain.revocation

import kotlinx.serialization.Serializable

/**
 * 認証情報の失効記録。
 *
 * 失効済みかどうかは本レコードの有無で判定する（保持期間は将来のフェーズで方針を決める）。
 */
@Serializable
data class RevocationRecord(
    val credentialId: String,
    val revokedAtEpochMs: Long,
    val reason: String? = null,
)
