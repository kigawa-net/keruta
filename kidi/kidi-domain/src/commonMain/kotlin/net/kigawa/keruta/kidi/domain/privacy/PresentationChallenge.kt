package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 匿名提示のチャレンジ。
 *
 * 調整ノードがリクエストごとに新規発行し、揮発的に（1 回限り・期限付きで）保持する
 * （kidi-privacy.md §4-1）。属性値や credentialId は含まない。
 *
 * @param presentationId 1 回限りの提示識別子
 * @param nonce 使い捨て乱数（proof に束縛する）
 * @param context 束縛するリクエストの文脈（audience / requestDigest）
 * @param disclosureRequest 開示を要求する主張名
 * @param epoch 発行時の現エポック
 * @param expiresAtEpochMs 有効期限（ms）
 */
@Serializable
data class PresentationChallenge(
    val presentationId: PresentationId,
    val nonce: String,
    val context: PresentationContext,
    val disclosureRequest: DisclosureRequest,
    val epoch: Long,
    val expiresAtEpochMs: Long,
)
