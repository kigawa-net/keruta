package net.kigawa.keruta.kidi.domain.privacy

/**
 * 1 回限りの提示識別子を生成するポート。
 */
interface PresentationIdGenerator {

    fun generate(): PresentationId
}
