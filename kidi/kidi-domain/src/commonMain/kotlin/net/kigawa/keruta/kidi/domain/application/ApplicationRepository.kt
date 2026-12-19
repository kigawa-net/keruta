package net.kigawa.keruta.kidi.domain.application

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * アプリケーションレジストリのポート。
 *
 * Authenticator 層の責務（kidi-design.md §3「アプリケーション管理」）を支える。
 * 分散レジストリの実装は後続フェーズで提供する。
 */
interface ApplicationRepository {

    /** アプリケーションを保存する。同一 applicationId の既存レコードは上書きする。 */
    fun save(application: Application): Res<Unit, KidiErr>

    /** applicationId でアプリケーションを検索する。見つからない場合は `Res.Ok(null)` を返す。 */
    fun find(applicationId: ApplicationId): Res<Application?, KidiErr>
}
