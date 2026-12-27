package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 匿名資格情報のブラインド発行応答（発行側から端末へ返す）。
 *
 * 発行側はブラインド署名だけを返し、資格情報の秘密や属性値は学習しない
 * （kidi-privacy.md §3-3）。要求 ID とエポックで要求と対応付ける。
 *
 * @param requestId 対応する発行要求の識別子
 * @param blindSignature 発行側のブラインド署名（公開検証材料へ変換可能）
 * @param epoch 発行したエポック
 */
@Serializable
data class CredentialIssuanceResponse(
    val requestId: CredentialIssuanceId,
    val blindSignature: String,
    val epoch: Long,
)
