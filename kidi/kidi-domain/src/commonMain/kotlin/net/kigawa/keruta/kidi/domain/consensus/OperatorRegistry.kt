package net.kigawa.keruta.kidi.domain.consensus

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 事業者レジストリのポート（kidi-design §3）。
 *
 * 合意の quorum と leader 判定は **active な事業者のみ**を数える。
 * 事業者単位で 1 つずつ数え、ノード数は関与しない。
 * 実装は後続フェーズで分散レジストリにする。
 */
interface OperatorRegistry {

    /** active な事業者 ID の集合を返す。 */
    fun activeOperatorIds(): Res<Set<String>, KidiErr>
}
