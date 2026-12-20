package net.kigawa.keruta.kidi.domain.consensus

import kotlinx.serialization.Serializable

/**
 * 確定した合意ログのエントリ。
 *
 * @param sequence シーケンス番号（1 始まり。確定ログは append-only）
 * @param operation 確定したオペレーション
 * @param committedAtEpochMs 確定時刻（ms）
 */
@Serializable
data class ConsensusLogEntry(
    val sequence: Long,
    val operation: ConsensusOperation,
    val committedAtEpochMs: Long,
)
