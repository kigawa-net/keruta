package net.kigawa.keruta.kidi.domain.session

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.identity.SessionId
import net.kigawa.kodel.api.err.Res

/**
 * 認証セッションのレジストリのポート。
 *
 * セッションの保存・参照・消費（削除）を抽象する。実装は後続フェーズで提供する。
 */
interface AuthSessionRepository {

    /** セッションを保存する。同一 sessionId の既存レコードは上書きする。 */
    fun save(session: AuthSession): Res<Unit, KidiErr>

    /** sessionId でセッションを検索する。見つからない場合は `Res.Ok(null)` を返す。 */
    fun find(sessionId: SessionId): Res<AuthSession?, KidiErr>

    /** 認可コードでセッションを検索する。見つからない場合は `Res.Ok(null)` を返す。 */
    fun findByAuthorizationCode(authorizationCode: String): Res<AuthSession?, KidiErr>

    /** セッションを削除する（交換後の消費・リプレイ防止に使う）。 */
    fun delete(sessionId: SessionId): Res<Unit, KidiErr>
}
