package net.kigawa.keruta.kidi.domain.verifier

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 認証チャレンジ（署名応答方式）の保存ポート。
 *
 * チャレンジは 1 回限りのため、検証成功後に [delete] で消費する。
 */
interface AuthChallengeRepository {

    /** 認証チャレンジを保存する。 */
    fun save(challenge: AuthChallenge): Res<Unit, KidiErr>

    /** 認証チャレンジを参照する。存在しなければ null を返す。 */
    fun find(challengeId: ChallengeId): Res<AuthChallenge?, KidiErr>

    /** 認証チャレンジを削除する（消費）。 */
    fun delete(challengeId: ChallengeId): Res<Unit, KidiErr>
}
