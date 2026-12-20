package net.kigawa.keruta.kidi.domain.consensus

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 分散合意の状態保存ポート。
 *
 * 確定ログと保留提案を保持する。実装は後続フェーズで分散レジストリにする
 * （kidi-design §13）。本フェーズは単一ストアの抽象として定義する。
 */
interface ConsensusStateRepository {

    /** 現在の合意状態を読み込む。 */
    fun load(): Res<ConsensusState, KidiErr>

    /** 合意状態を保存する。確定ログは append-only として扱う。 */
    fun save(state: ConsensusState): Res<Unit, KidiErr>
}
