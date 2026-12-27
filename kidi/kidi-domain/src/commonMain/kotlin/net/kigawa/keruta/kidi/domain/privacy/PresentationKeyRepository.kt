package net.kigawa.keruta.kidi.domain.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * エポックごとの匿名提示の公開検証材料を取得するポート。
 *
 * 公開検証材料はエポックに紐付く公開情報のみ（kidi-privacy.md §6、
 * kidi-protocols.md §2-2）。見つからない場合は null を返す。
 */
interface PresentationKeyRepository {

    fun find(epoch: Long): Res<String?, KidiErr>
}
