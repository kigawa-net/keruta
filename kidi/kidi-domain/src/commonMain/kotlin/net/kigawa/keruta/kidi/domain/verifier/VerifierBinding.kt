package net.kigawa.keruta.kidi.domain.verifier

import kotlinx.serialization.Serializable
import net.kigawa.keruta.kidi.domain.credential.CredentialKind

/**
 * 認証手段と担当事業者の関連付け（kidi-design.md §8「Verifier の選択制」）。
 *
 * Identity が保持する参照は識別子のみで、属性値は持たない（kidi-design.md §12）。
 * 追加・変更・削除はユーザー自身が行い、分散合意で記録する（後続フェーズ）。
 *
 * @param credentialId 認証の識別子
 * @param kind 認証手段の種類
 * @param operatorId 担当事業者（Operator.id）
 */
@Serializable
data class VerifierBinding(
    val credentialId: String,
    val kind: CredentialKind,
    val operatorId: String,
)
