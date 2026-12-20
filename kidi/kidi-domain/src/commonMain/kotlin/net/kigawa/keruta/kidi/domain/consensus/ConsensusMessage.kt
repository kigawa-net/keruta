package net.kigawa.keruta.kidi.domain.consensus

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 分散合意のメッセージ（kidi-protocols.md §3-3 の 2 フェーズ）。
 *
 * view change（リーダー切替）は後続フェーズ。本フェーズは単一 view で扱う。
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
) : ConsensusMessage

/** 提案の受理投票。 */
@Serializable
@SerialName("prepare")
data class Prepare(
    val sequence: Long,
    val senderId: String,
) : ConsensusMessage

/** 確定の投票。 */
@Serializable
@SerialName("commit")
data class Commit(
    val sequence: Long,
    val senderId: String,
) : ConsensusMessage
