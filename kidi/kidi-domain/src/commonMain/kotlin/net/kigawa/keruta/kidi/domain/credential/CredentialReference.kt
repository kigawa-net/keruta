package net.kigawa.keruta.kidi.domain.credential

import kotlinx.serialization.Serializable

/**
 * 認証情報の参照。
 *
 * Verifier Network 内の識別子のみを保持し、秘密情報（パスワード、秘密鍵等）は含まない。
 */
@Serializable
data class CredentialReference(
    val kind: CredentialKind,
    val credentialId: String,
)
