package net.kigawa.keruta.kidi.domain.operator

import kotlinx.serialization.Serializable

/**
 * 独立した事業者（kidi-design.md §2・§3 の Operator レコード）。
 *
 * 事業者単位で権限（投票権・閾値署名資格）が付与され、[nodes] の数は
 * 権限計算に寄与しない（kidi-design.md §3「ノード数と事業者数の区別」）。
 *
 * @param id 事業者の識別子（`Operator.id`、票の単位）
 * @param publicKey 事業者自身の公開鍵（参加・署名の検証に使用）
 * @param nodes 運用するノードの集合（権限計算には使わない）
 * @param capabilities 提供できる機能（client / verifier-email / issuer など）
 * @param status 参加状態
 */
@Serializable
data class Operator(
    val id: String,
    val publicKey: String,
    val nodes: List<String> = emptyList(),
    val capabilities: Set<String> = emptySet(),
    val status: OperatorStatus = OperatorStatus.ACTIVE,
)
