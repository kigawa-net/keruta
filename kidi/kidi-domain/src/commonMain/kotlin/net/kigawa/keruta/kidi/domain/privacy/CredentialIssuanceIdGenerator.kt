package net.kigawa.keruta.kidi.domain.privacy

/**
 * 1 回限りのブラインド発行要求 ID を生成するポート。
 */
interface CredentialIssuanceIdGenerator {

    fun generate(): CredentialIssuanceId
}
