package net.kigawa.keruta.kidi.domain.consensus

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 分散合意のメッセージ（kidi-protocols.md §3-3 の 2 フェーズ）。
 *
 * view は leader の世代。view change（Phase 8-4）で進み、メッセージは
 * 送信時点の view を持つ。view が [ConsensusState.view] より古いメッセージは無視され、
 * 未来の view のメッセージは拒否される。
 */
@Serializable
sealed interface ConsensusMessage

/** 提案（leader が次シーケンスのオペレーションを広送する）。 */
@Serializable
@SerialName("pre_prepare")
data class PrePrepare(
    val sequence: Long,
    val operation: ConsensusOperation,
    val senderId: String,
    val view: Long = 0L,
) : ConsensusMessage

/** 提案の受理投票。 */
@Serializable
@SerialName("prepare")
data class Prepare(
    val sequence: Long,
    val senderId: String,
    val view: Long = 0L,
) : ConsensusMessage

/** 確定の投票。 */
@Serializable
@SerialName("commit")
data class Commit(
    val sequence: Long,
    val senderId: String,
    val view: Long = 0L,
) : ConsensusMessage

/**
 * view change の投票（leader の切替要求）。
 *
 * timeout 経過後に [targetView]（= 現在の view + 1）への移行を提案する。
 * quorum が揃うと view が進み、保留提案は破棄される（新 leader が再提案する）。
 */
@Serializable
@SerialName("view_change")
data class ViewChange(
    val targetView: Long,
    val sequence: Long,
    val senderId: String,
) : ConsensusMessage
