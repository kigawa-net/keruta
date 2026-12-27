package net.kigawa.keruta.kidi.domain.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 提示チャレンジの保存・参照・削除ポート。
 *
 * チャレンジは 1 回限り・期限付きの揮発的な状態として扱い、永続化は前提としない
 * （kidi-privacy.md §4-1）。属性値や credentialId は保持しない。
 */
interface PresentationChallengeRepository {

    fun save(challenge: PresentationChallenge): Res<Unit, KidiErr>

    fun find(presentationId: PresentationId): Res<PresentationChallenge?, KidiErr>

    fun delete(presentationId: PresentationId): Res<Unit, KidiErr>
}
