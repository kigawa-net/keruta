package net.kigawa.keruta.kidi.domain.application

import kotlinx.serialization.Serializable

/**
 * 仮名IDの導出先となるアプリケーションの識別子。
 */
@Serializable
data class ApplicationId(val value: String)
