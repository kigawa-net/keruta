package net.kigawa.keruta.kidi.domain.identity

import kotlinx.serialization.Serializable

/**
 * kidi ネットワーク全体で一意の識別子。
 *
 * 認証情報を変更しても変化しない。アプリケーション・Authenticator には開示せず、
 * 保持するのは Identity Client（ユーザー端末上のコンポーネント）のみ。
 * 仮名ID（ServiceScopedId）導出の鍵素材として用いるため、高エントロピーな値を保持する。
 */
@Serializable
data class GlobalId(val value: String)
