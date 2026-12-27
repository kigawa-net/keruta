package net.kigawa.keruta.kidi.domain.privacy

/**
 * 提示チャレンジの使い捨て乱数（nonce）を生成するポート。
 */
interface PresentationNonceGenerator {

    fun generate(): String
}
