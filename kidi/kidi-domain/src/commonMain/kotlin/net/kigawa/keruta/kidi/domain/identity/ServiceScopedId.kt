package net.kigawa.keruta.kidi.domain.identity

import kotlinx.serialization.Serializable

/**
 * アプリケーション単位の仮名ID。
 *
 * `PseudonymDeriver.derive(GlobalId, ApplicationId)` で導出され、
 * Global ID と結び付かない。アプリケーションにはこの ID のみを公開する。
 */
@Serializable
data class ServiceScopedId(val value: String)
