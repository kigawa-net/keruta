package net.kigawa.keruta.kidi.domain.identity

import kotlinx.serialization.Serializable
import net.kigawa.keruta.kidi.domain.credential.CredentialReference

/**
 * kidi の主体。
 *
 * 認証情報を変更しても [globalId] は変化しない。
 *
 * @param globalId ネットワーク全体で一意の識別子
 * @param kind Identity の種類
 * @param credentials 認証情報の参照（秘密情報を含まない）
 */
@Serializable
data class Identity(
    val globalId: GlobalId,
    val kind: IdentityKind,
    val credentials: List<CredentialReference> = emptyList(),
)
