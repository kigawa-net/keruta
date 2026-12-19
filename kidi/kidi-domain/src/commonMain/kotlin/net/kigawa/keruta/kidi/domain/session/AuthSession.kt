package net.kigawa.keruta.kidi.domain.session

import kotlinx.serialization.Serializable
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.identity.SessionId
import net.kigawa.keruta.kidi.domain.jwt.SignedJwt

/**
 * Authenticator の認証セッション。
 *
 * 認証要求の受付（PENDING）から認証完了（COMPLETED）までの状態を保持する。
 * JWT は Verifier Network から受け取ったものを格納するだけで、Authenticator 自身は発行しない
 * （kidi-design.md §3 の制約）。認可コードは1回限りで、交換後にセッションは消費される。
 *
 * @param sessionId セッション単位の識別子
 * @param applicationId 認証要求を出したアプリケーション
 * @param redirectUri 認証完了後のリダイレクト先（登録済み URI のみ）
 * @param state CSRF 対策用の呼び出し元ノンス（透過的に保持）
 * @param status セッション状態
 * @param createdAtEpochMs 作成時刻（ms）
 * @param expiresAtEpochMs 有効期限（ms）。期限切れのセッションは使用できない
 * @param authorizationCode COMPLETED 時に発行される1回限りのコード
 * @param signedJwt Verifier Network から受け取った署名済み JWT
 */
@Serializable
data class AuthSession(
    val sessionId: SessionId,
    val applicationId: ApplicationId,
    val redirectUri: String,
    val state: String,
    val status: AuthSessionStatus,
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val authorizationCode: String? = null,
    val signedJwt: SignedJwt? = null,
)
