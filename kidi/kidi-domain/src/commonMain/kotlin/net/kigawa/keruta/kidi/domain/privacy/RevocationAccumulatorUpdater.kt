package net.kigawa.keruta.kidi.domain.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 失効アキュムレータを更新するポート（暗号処理は後続フェーズで実装）。
 *
 * 同じ credentialId の再追加は **冪等** でなければならない（同じ累積値・版を返す）。
 * これにより、合意適用の再試行などで同じ失効が繰り返し適用されても状態が変わらない。
 */
interface RevocationAccumulatorUpdater {

    /** エポックの空の初期アキュムレータ（版 0）を作る。 */
    fun initial(epoch: Long): Res<RevocationAccumulator, KidiErr>

    /**
     * 失効した [credentialId] をアキュムレータへ追加した結果を返す。
     * 既に追加済みの場合は [accumulator] をそのまま返す。
     */
    fun add(accumulator: RevocationAccumulator, credentialId: String): Res<RevocationAccumulator, KidiErr>
}
