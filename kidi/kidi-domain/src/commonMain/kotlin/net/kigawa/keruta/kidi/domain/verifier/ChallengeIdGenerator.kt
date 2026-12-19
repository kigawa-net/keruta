package net.kigawa.keruta.kidi.domain.verifier

/**
 * チャレンジ識別子の生成ポート。
 */
interface ChallengeIdGenerator {

    /** チャレンジ識別子を生成する。 */
    fun generate(): ChallengeId
}
