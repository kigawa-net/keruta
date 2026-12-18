package net.kigawa.keruta.kidi.domain.credential

/**
 * 認証情報の種類。
 */
enum class CredentialKind {
    EMAIL,
    OTP,
    PASSKEY,
    PUBLIC_KEY,
    EXTERNAL,
}
