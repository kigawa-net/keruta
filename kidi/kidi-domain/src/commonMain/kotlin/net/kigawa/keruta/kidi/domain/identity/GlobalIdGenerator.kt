package net.kigawa.keruta.kidi.domain.identity

/**
 * GlobalId を生成するポート。
 *
 * 生成される GlobalId は高エントロピーな値（256 ビットのランダム値を Base64url エンコードした 43 文字）とする。
 * 実装は infra 層（Identity Client 側）で提供する。
 */
interface GlobalIdGenerator {
    fun generate(): GlobalId
}
