package net.kigawa.keruta.kidi.domain.verifier

import kotlinx.serialization.Serializable
import net.kigawa.keruta.kidi.domain.credential.CredentialKind

/**
 * 認証チャレンジ。
 *
 * Verifier が永続状態として保持してよいのは識別子と公開検証材料のみ
 * （kidi-design.md §6・§12）。属性値（メールアドレス等）とコードの平文は
 * 含まず、コードは [codeHash]（ハッシュ）だけを保持する。
 *
 * @param challengeId チャレンジ識別子
 * @param credentialId 属性から導出された認証の識別子
 * @param kind 認証手段の種類
 * @param codeHash コードのハッシュ（公開検証材料）
 * @param expiresAtEpochMs 有効期限（ms）。期限切れのチャレンジは検証できない
 */
@Serializable
data class Challenge(
    val challengeId: ChallengeId,
    val credentialId: String,
    val kind: CredentialKind,
    val codeHash: String,
    val expiresAtEpochMs: Long,
)
