package net.kigawa.keruta.kidi.domain.verifier

import kotlinx.serialization.Serializable
import net.kigawa.keruta.kidi.domain.credential.CredentialKind

/**
 * 署名応答方式の認証チャレンジ。
 *
 * 登録済みの公開鍵で [challengeId]（署名対象メッセージ）に署名して応答する。
 * 検証は登録済み PublicKeyCredential の公開鍵で行う。
 *
 * @param challengeId チャレンジ識別子（署名対象のメッセージ）
 * @param credentialId 認証の識別子
 * @param kind 認証手段の種類（PUBLIC_KEY / PASSKEY）
 * @param expiresAtEpochMs 有効期限（ms）
 */
@Serializable
data class AuthChallenge(
    val challengeId: ChallengeId,
    val credentialId: String,
    val kind: CredentialKind,
    val expiresAtEpochMs: Long,
)
