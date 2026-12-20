package net.kigawa.keruta.kidi.domain.consensus

import kotlinx.serialization.Serializable

/**
 * 分散合意の状態。
 *
 * 確定ログ（[committed]）は append-only。保留提案（[pending]）は揮発的で、
 * quorum 未達のまま view change /再送の対象になる（後続フェーズ）。
 */
@Serializable
data class ConsensusState(
    val committed: List<ConsensusLogEntry> = emptyList(),
    val pending: Map<Long, PendingProposal> = emptyMap(),
    /** 適用済みのシーケンス番号（ApplyConsensusOperationsUseCase が進めるウォーターマーク） */
    val appliedThrough: Long = 0L,
) {
    /** 次に確定するシーケンス番号（1 始まり）。 */
    val nextSequence: Long
        get() = committed.size + 1L
}
