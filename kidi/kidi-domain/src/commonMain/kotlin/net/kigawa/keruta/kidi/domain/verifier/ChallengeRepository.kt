package net.kigawa.keruta.kidi.domain.verifier

import net.kigawa.keruta.kidi.domain.err.ChallengeNotFoundErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * チャレンジの保存ポート。
 *
 * チャレンジは 1 回限りのため、検証成功後に [delete] で消費する
 * （kidi-identity-lifecycle.md §3 の「1 回限り」に相当する性質）。
 */
interface ChallengeRepository {

    /** チャレンジを保存する。 */
    fun save(challenge: Challenge): Res<Unit, KidiErr>

    /** チャレンジを参照する。存在しなければ [ChallengeNotFoundErr] ではなく null を返す。 */
    fun find(challengeId: ChallengeId): Res<Challenge?, KidiErr>

    /** チャレンジを削除する（消費）。 */
    fun delete(challengeId: ChallengeId): Res<Unit, KidiErr>
}
