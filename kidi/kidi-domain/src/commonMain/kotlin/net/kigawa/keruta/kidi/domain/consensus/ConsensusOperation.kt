package net.kigawa.keruta.kidi.domain.consensus

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import net.kigawa.keruta.kidi.domain.operator.Operator
import net.kigawa.keruta.kidi.domain.verifier.VerifierBinding

/**
 * 分散合意で確定させるオペレーション（kidi-protocols.md §3-1 の管理対象）。
 *
 * 合意ログは append-only で、確定したオペレーションは巻き戻さない。
 * オペレーションに含まれるのは識別子と公開情報のみ（kidi-design.md §12）。
 */
@Serializable
sealed interface ConsensusOperation

/** 事業者の参加（Operator レコード全体を登録する）。 */
@Serializable
@SerialName("register_operator")
data class RegisterOperator(val operator: Operator) : ConsensusOperation

/** 事業者の失効（kidi-design.md §3 の重大変更に相当）。 */
@Serializable
@SerialName("revoke_operator")
data class RevokeOperator(val operatorId: String) : ConsensusOperation

/** VerifierBinding の追加（kidi-design.md §8）。 */
@Serializable
@SerialName("add_verifier_binding")
data class AddVerifierBinding(val binding: VerifierBinding) : ConsensusOperation

/** credential の失効（kidi-identity-lifecycle.md §6）。 */
@Serializable
@SerialName("revoke_credential")
data class RevokeCredential(val credentialId: String, val reason: String? = null) : ConsensusOperation

/** エポックの進行（kidi-protocols.md §2-2）。 */
@Serializable
@SerialName("advance_epoch")
data class AdvanceEpoch(val epoch: Long) : ConsensusOperation
