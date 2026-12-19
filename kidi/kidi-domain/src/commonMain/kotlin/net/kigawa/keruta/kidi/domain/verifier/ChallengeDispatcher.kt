package net.kigawa.keruta.kidi.domain.verifier

import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.err.ChallengeDispatchErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * チャレンジコードの配信ポート。
 *
 * メール送信等の外部副作用を抽象する。**[destination]（属性値）はこの呼び出しの
 * 間だけ渡る**ため、実装は永続状態に保存してはならない（kidi-design.md §12）。
 * 失敗時は [ChallengeDispatchErr] に変換される。
 */
interface ChallengeDispatcher {

    /** コードを [destination] 宛に配信する。 */
    fun dispatch(kind: CredentialKind, destination: String, code: String): Res<Unit, KidiErr>
}
