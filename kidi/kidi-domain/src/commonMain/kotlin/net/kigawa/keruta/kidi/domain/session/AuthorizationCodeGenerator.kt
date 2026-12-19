package net.kigawa.keruta.kidi.domain.session

/**
 * 認可コード（authorization_code）を生成するポート。
 *
 * 1回限りの交換に使うため、実装は暗号学的乱数で高エントロピーな値を生成する
 * （infra 層で提供する）。
 */
interface AuthorizationCodeGenerator {

    /** 認可コードを生成する。 */
    fun generate(): String
}
