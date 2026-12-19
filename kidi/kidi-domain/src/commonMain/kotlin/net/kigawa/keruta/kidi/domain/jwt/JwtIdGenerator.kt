package net.kigawa.keruta.kidi.domain.jwt

/**
 * JWT の jti（トークン一意識別子）を生成するポート。
 *
 * 実装は infra 層（暗号学的乱数）で提供する。
 */
interface JwtIdGenerator {

    /** jti 用の一意識別子を生成する。 */
    fun generate(): String
}
