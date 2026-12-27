package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 匿名提示（検証者へ送る匿名認証証明）。
 *
 * credentialId / GlobalId / 安定仮名 / 要求外の属性 / 資格情報の秘密を含めない
 * （kidi-privacy.md §4-2）。開示するのは要求された主張だけである。
 *
 * @param presentationId チャレンジの 1 回限りの識別子
 * @param epoch 提示のエポック（現エポックのみ有効）
 * @param proof チャレンジに束縛されたゼロ知識証明
 * @param disclosedClaims 要求された主張のみ
 */
@Serializable
data class AnonymousPresentation(
    val presentationId: PresentationId,
    val epoch: Long,
    val proof: String,
    val disclosedClaims: List<AttributeClaim> = emptyList(),
)
