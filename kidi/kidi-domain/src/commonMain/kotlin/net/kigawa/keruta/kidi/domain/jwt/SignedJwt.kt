package net.kigawa.keruta.kidi.domain.jwt

/**
 * 署名済み JWT（compact serialization の文字列）。
 */
data class SignedJwt(val value: String)
