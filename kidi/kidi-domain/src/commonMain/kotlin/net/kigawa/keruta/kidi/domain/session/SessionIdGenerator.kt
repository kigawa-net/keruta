package net.kigawa.keruta.kidi.domain.session

import net.kigawa.keruta.kidi.domain.identity.SessionId

/**
 * SessionId を生成するポート。
 *
 * 実装は infra 層（暗号学的乱数）で提供する。
 */
interface SessionIdGenerator {

    /** 一意の SessionId を生成する。 */
    fun generate(): SessionId
}
