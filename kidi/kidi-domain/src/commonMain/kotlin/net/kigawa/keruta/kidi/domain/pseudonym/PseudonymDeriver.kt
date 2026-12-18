package net.kigawa.keruta.kidi.domain.pseudonym

import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.identity.GlobalId
import net.kigawa.keruta.kidi.domain.identity.ServiceScopedId

/**
 * GlobalId と ApplicationId から ServiceScopedId を導出するポート。
 *
 * 想定実装は HMAC-SHA256（鍵=GlobalId、メッセージ=ApplicationId）。
 * 鍵素材を扱う実装は infra 層で提供する（Phase 2）。
 * 入力が不正な場合は例外を投げず、呼び出し側（usecase）で検証する。
 */
interface PseudonymDeriver {
    fun derive(globalId: GlobalId, applicationId: ApplicationId): ServiceScopedId
}
