package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 匿名資格情報。
 *
 * 認証成功後にユーザー端末（Identity Client）のみが保持する（kidi-privacy.md §3）。
 * ネットワークへは送らず、提示（[AnonymousPresentation]）に変換して使う。
 * 秘密（[credentialSecret]）と主張の値はネットワークの永続状態に残さない。
 *
 * @param credentialSecret 所有証明の秘密（端末から出ない）
 * @param epoch 発行時のエポック
 * @param claims 検証済みの主張（端末のみ保持）
 */
@Serializable
data class AnonymousCredential(
    val credentialSecret: String,
    val epoch: Long,
    val claims: List<AttributeClaim> = emptyList(),
)
