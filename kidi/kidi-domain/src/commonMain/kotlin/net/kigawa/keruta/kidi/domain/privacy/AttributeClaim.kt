package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 検証済みの主張（属性の名前と値）。
 *
 * 属性の値は端末（Identity Client）と検証の間だけ扱い、ネットワークの永続状態には
 * 残さない（kidi-design.md §12）。選択的属性開示では要求された主張だけを提示に含める。
 */
@Serializable
data class AttributeClaim(
    val name: String,
    val value: String,
)
