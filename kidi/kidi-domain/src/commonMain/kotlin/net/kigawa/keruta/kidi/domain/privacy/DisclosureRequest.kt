package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 提示で開示を要求する主張名と述語の集合（kidi-privacy.md §5）。
 *
 * 検証に必要な最小の主張名のみを指定する。端末は要求された主張名だけを開示し、
 * 要求にない主張を含めてはならない。
 * [predicates] は値を明かさずに条件を満たすことだけを証明する述語開示の要求。
 *
 * @param claimNames 開示を要求する主張名（値を明かす）
 * @param predicates 述語開示の要求（値を明かさず条件を満たすことを証明する）
 */
@Serializable
data class DisclosureRequest(
    val claimNames: List<String> = emptyList(),
    val predicates: List<ClaimPredicate> = emptyList(),
)
