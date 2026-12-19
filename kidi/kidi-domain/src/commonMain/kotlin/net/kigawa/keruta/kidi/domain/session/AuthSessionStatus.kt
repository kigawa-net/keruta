package net.kigawa.keruta.kidi.domain.session

/**
 * 認証セッションの状態。
 */
enum class AuthSessionStatus {
    /** 認証要求を受け付け、ユーザーの認証（Verifier Network）を待っている */
    PENDING,

    /** 認証が完了し、認可コードと JWT を格納している */
    COMPLETED,
}
