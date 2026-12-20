package net.kigawa.keruta.kidi.domain.verifier

import kotlinx.serialization.Serializable
import net.kigawa.keruta.kidi.domain.credential.CredentialKind

/**
 * 公開鍵の登録チャレンジ。
 *
 * 登録希望者が公開鍵の所有証明（署名）を行うためのチャレンジ。
 * [publicKey]・[algorithm] は公開検証材料であり、永続状態に保持してよい
 * （kidi-design.md §12）。所有証明が成功するまで PublicKeyCredential には保存しない。
 *
 * @param challengeId チャレンジ識別子（署名対象のメッセージ）
 * @param kind 認証手段の種類（PUBLIC_KEY / PASSKEY）
 * @param algorithm 署名アルゴリズム
 * @param publicKey 登録予定の公開鍵
 * @param expiresAtEpochMs 有効期限（ms）
 */
@Serializable
data class RegistrationChallenge(
    val challengeId: ChallengeId,
    val kind: CredentialKind,
    val algorithm: String,
    val publicKey: String,
    val expiresAtEpochMs: Long,
)
