package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 提示で開示を要求する主張名の集合（kidi-privacy.md §5）。
 *
 * 検証に必要な最小の主張名のみを指定する。端末は要求された主張名だけを開示し、
 * 要求にない主張を含めてはならない。
 */
@Serializable
data class DisclosureRequest(
    val claimNames: List<String> = emptyList(),
)
