package net.kigawa.keruta.kidi.domain.consensus

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.OperatorAlreadyExistsErr
import net.kigawa.keruta.kidi.domain.err.OperatorNotFoundErr
import net.kigawa.keruta.kidi.domain.operator.Operator
import net.kigawa.kodel.api.err.Res

/**
 * 事業者レジストリのポート（kidi-design §3）。
 *
 * 合意の quorum と leader 判定は **active な事業者のみ**を数える。
 * 事業者単位で 1 つずつ数え、ノード数は関与しない。
 * 確定したオペレーションの適用先（ApplyConsensusOperationsUseCase）にもなる。
 * 実装は後続フェーズで分散レジストリにする。
 */
interface OperatorRegistry {

    /** active な事業者 ID の集合を返す。 */
    fun activeOperatorIds(): Res<Set<String>, KidiErr>

    /**
     * 事業者を登録する。
     * 同一内容の再登録は冪等。同一 ID で異なる内容の場合は [OperatorAlreadyExistsErr]。
     */
    fun register(operator: Operator): Res<Unit, KidiErr>

    /** 事業者を失効させる。既に失効済みなら冪等。存在しなければ [OperatorNotFoundErr]。 */
    fun revoke(operatorId: String): Res<Unit, KidiErr>
}
