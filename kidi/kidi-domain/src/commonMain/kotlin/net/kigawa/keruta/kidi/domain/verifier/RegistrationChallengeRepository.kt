package net.kigawa.keruta.kidi.domain.verifier

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 登録チャレンジの保存ポート。
 *
 * チャレンジは 1 回限りのため、所有証明の成功後に [delete] で消費する。
 */
interface RegistrationChallengeRepository {

    /** 登録チャレンジを保存する。 */
    fun save(challenge: RegistrationChallenge): Res<Unit, KidiErr>

    /** 登録チャレンジを参照する。存在しなければ null を返す。 */
    fun find(challengeId: ChallengeId): Res<RegistrationChallenge?, KidiErr>

    /** 登録チャレンジを削除する（消費）。 */
    fun delete(challengeId: ChallengeId): Res<Unit, KidiErr>
}
