package net.kigawa.keruta.kidi.domain.consensus

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * エポック管理のポート（kidi-protocols.md §2-2）。
 *
 * active 事業者の集合が変わると新エポックが宣言され、DKG と JWKS 更新の
 * 基点になる（実際の再鍵成は後続フェーズ）。
 */
interface EpochStore {

    /** 現在のエポックを返す。 */
    fun current(): Res<Long, KidiErr>

    /**
     * エポックを [epoch] へ進める。
     * 現在以下の値は無視する（冪等・後退しない）。
     */
    fun advanceTo(epoch: Long): Res<Unit, KidiErr>
}
