package net.kigawa.keruta.kidi.domain.jwt

import kotlinx.serialization.Serializable

/**
 * 署名済み JWT（compact serialization の文字列）。
 */
@Serializable
data class SignedJwt(val value: String)
