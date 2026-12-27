package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 匿名提示のチャレンジを識別する 1 回限りの識別子。
 *
 * リクエストごとに新規発行され、提示間で共通する値を持たない（kidi-privacy.md §4）。
 */
@Serializable
data class PresentationId(val value: String)
