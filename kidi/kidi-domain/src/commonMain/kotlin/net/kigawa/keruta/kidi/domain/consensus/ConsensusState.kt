package net.kigawa.keruta.kidi.domain.consensus

import kotlinx.serialization.Serializable

/**
 * 分散合意の状態。
 *
 * 確定ログ（[committed]）は append-only。保留提案（[pending]）は揮発的で、
 * view change が確定すると破棄される。
 *
 * @param view 現在の view（leader の世代。0 始まり）
 * @param pending 保留中の提案（シーケンス → 提案）
 * @param appliedThrough 適用済みのシーケンス番号（ApplyConsensusOperationsUseCase が進めるウォーターマーク）
 * @param lastProgressAtEpochMs 最後に状態が進んだ時刻（ms）。view change の timeout 判定に使う
 * @param viewChangeVotes view change の投票（対象 view → 投票した事業者）
 */
@Serializable
data class ConsensusState(
    val committed: List<ConsensusLogEntry> = emptyList(),
    val pending: Map<Long, PendingProposal> = emptyMap(),
    val appliedThrough: Long = 0L,
    val view: Long = 0L,
    val lastProgressAtEpochMs: Long = 0L,
    val viewChangeVotes: Map<Long, Set<String>> = emptyMap(),
) {
    /** 次に確定するシーケンス番号（1 始まり）。 */
    val nextSequence: Long
        get() = committed.size + 1L

    /** 対象 view の投票集合（無ければ空）。 */
    fun votesFor(targetView: Long): Set<String> = viewChangeVotes[targetView] ?: emptySet()
}
