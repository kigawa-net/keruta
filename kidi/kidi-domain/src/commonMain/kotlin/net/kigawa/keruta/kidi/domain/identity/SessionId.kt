package net.kigawa.keruta.kidi.domain.identity

import kotlinx.serialization.Serializable

/**
 * セッション単位の識別子。セッション終了とともに無効化される。
 */
@Serializable
data class SessionId(val value: String)
