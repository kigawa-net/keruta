package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 匿名資格情報のブラインド発行要求（端末から発行側へ送る）。
 *
 * 端末の秘密（credentialSecret）や属性の値は含めない（kidi-privacy.md §3-3）。
 * 発行側が見るのはブラインド化されたコミットメント、要求する主張名、エポックのみ。
 * 要求する主張名も値ではなく、発行側が証明する主張名の一覧にすぎない。
 *
 * @param requestId 要求の 1 回限りの識別子
 * @param blindedCommitment 資格情報の内容を隠したブラインド化コミットメント
 * @param claimNames 発行を要求する主張名（値は含まない）
 * @param epoch 発行を要求するエポック（発行時の現エポックに一致する必要がある）
 */
@Serializable
data class CredentialIssuanceRequest(
    val requestId: CredentialIssuanceId,
    val blindedCommitment: String,
    val claimNames: List<String> = emptyList(),
    val epoch: Long,
)
