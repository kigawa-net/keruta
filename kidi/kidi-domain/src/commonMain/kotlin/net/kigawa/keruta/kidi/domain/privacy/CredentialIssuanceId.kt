package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 匿名資格情報のブラインド発行要求を識別する 1 回限りの識別子。
 *
 * 要求と応答の取り違えを防ぐために用いる（kidi-privacy.md §3-3）。
 */
@Serializable
data class CredentialIssuanceId(val value: String)
