package net.kigawa.keruta.kidi.domain.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * エポックごとの失効アキュムレータの最新状態を保持するポート。
 *
 * 保持するのは公開状態（エポック・版・累積値）のみで、失効した credentialId の
 * 一覧は含めない（kidi-privacy.md §6）。バージョン管理は epoch ごとに独立する。
 */
interface RevocationAccumulatorRepository {

    /** 現エポックの最新のアキュムレータを返す。未作成なら null。 */
    fun findCurrent(epoch: Long): Res<RevocationAccumulator?, KidiErr>

    /** アキュムレータを保存する。同じエポックの状態は置き換わる。 */
    fun save(accumulator: RevocationAccumulator): Res<Unit, KidiErr>
}
