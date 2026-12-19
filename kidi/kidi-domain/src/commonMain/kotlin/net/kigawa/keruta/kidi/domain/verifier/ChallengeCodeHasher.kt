package net.kigawa.keruta.kidi.domain.verifier

/**
 * チャレンジコードのハッシュ化ポート。
 *
 * Verifier が永続状態に保持してよいのは「公開検証材料」のみであり
 * （kidi-design.md §6・§12）、コードは平文ではなくこのハッシュだけを保存する。
 * 実装はサーバー側の鍵を用いた HMAC-SHA256 を想定する（infra 参照）。
 */
interface ChallengeCodeHasher {

    /** コードのハッシュを返す。 */
    fun hash(code: String): String
}
