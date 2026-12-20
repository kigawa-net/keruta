package net.kigawa.keruta.kidi.domain.verifier

import kotlinx.serialization.Serializable
import net.kigawa.keruta.kidi.domain.credential.CredentialKind

/**
 * 署名応答方式の認証情報（公開鍵資格情報）。
 *
 * Verifier が永続状態に保持してよいのは識別子と公開検証材料のみ
 * （kidi-design.md §6・§12）。**秘密鍵はユーザー側（端末・認証器）が保持し、
 * ネットワーク側は [publicKey] だけを保持する。**
 *
 * @param credentialId 認証の識別子（公開鍵から導出）
 * @param kind 認証手段の種類（PUBLIC_KEY / PASSKEY）
 * @param algorithm 署名アルゴリズム（例: "EdDSA", "ES256"）
 * @param publicKey 公開検証材料（Base64url 等のエンコード文字列）
 */
@Serializable
data class PublicKeyCredential(
    val credentialId: String,
    val kind: CredentialKind,
    val algorithm: String,
    val publicKey: String,
)
