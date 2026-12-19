package net.kigawa.keruta.kidi.domain.identity

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * Identity のレジストリポート。
 *
 * Identity の保存と参照を抽象する。Phase 3 ではポートの定義のみを行い、
 * 分散レジストリ（P2P ネットワーク）の実装は後続フェーズで提供する。
 *
 * Credential の追加・失効は本ポートの呼び出し側ユースケースが
 * [net.kigawa.keruta.kidi.domain.revocation] の失効記録と組み合わせて行う。
 */
interface IdentityRepository {

    /** Identity を保存する。同一 GlobalId の既存 Identity は上書きする。 */
    fun save(identity: Identity): Res<Unit, KidiErr>

    /** GlobalId で Identity を検索する。見つからない場合は `Res.Ok(null)` を返す。 */
    fun find(globalId: GlobalId): Res<Identity?, KidiErr>
}
