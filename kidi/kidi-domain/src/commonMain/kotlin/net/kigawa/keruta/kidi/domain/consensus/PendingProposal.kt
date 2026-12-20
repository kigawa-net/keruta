package net.kigawa.keruta.kidi.domain.consensus

import kotlinx.serialization.Serializable

/**
 * quorum 未達で確定を待っている保留中の提案。
 *
 * @param sequence シーケンス番号
 * @param operation 提案されたオペレーション
 * @param prepares 受理投票を送った事業者
 * @param commits 確定投票を送った事業者
 */
@Serializable
data class PendingProposal(
    val sequence: Long,
    val operation: ConsensusOperation,
    val prepares: Set<String> = emptySet(),
    val commits: Set<String> = emptySet(),
)
