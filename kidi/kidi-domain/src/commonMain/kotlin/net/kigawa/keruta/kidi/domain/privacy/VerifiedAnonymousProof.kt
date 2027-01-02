package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 匿名提示の検証結果。
 *
 * 検証の監査・JWT 発行フローへ渡す証跡として、識別子と主張名だけを持つ
 * （kidi-privacy.md §5）。属性値は含めない。
 *
 * @param presentationId 検証したチャレンジの識別子
 * @param epoch 検証したエポック
 * @param disclosedClaimNames 開示された主張名（値は含まない）
 * @param satisfiedPredicates 満たしたことが証明された述語の主張名（値は含まない）
 * @param revocationVersion 失効確認に使ったアキュムレータの版
 * @param verifiedAtEpochMs 検証時刻（ms）
 */
@Serializable
data class VerifiedAnonymousProof(
    val presentationId: PresentationId,
    val epoch: Long,
    val disclosedClaimNames: List<String>,
    val satisfiedPredicates: List<String> = emptyList(),
    val revocationVersion: Long = 0L,
    val verifiedAtEpochMs: Long,
)
