package net.kigawa.keruta.kidi.domain.verifier

/**
 * チャレンジコードの生成ポート。
 *
 * email / OTP でユーザーに配信するコードを生成する（6 桁数字を想定）。
 * 生成したコードの平文はユースケース内で dispatcher に渡すだけとし、
 * 永続状態には残さない。
 */
interface ChallengeCodeGenerator {

    /** コードを生成する。 */
    fun generate(): String
}
