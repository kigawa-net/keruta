package net.kigawa.keruta.kidi.usecase

import net.kigawa.keruta.kidi.domain.err.CredentialAlreadyRevokedErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.identity.GlobalId
import net.kigawa.keruta.kidi.domain.identity.Identity
import net.kigawa.keruta.kidi.domain.identity.IdentityRepository
import net.kigawa.keruta.kidi.domain.revocation.CredentialRevocationRepository
import net.kigawa.keruta.kidi.domain.revocation.RevocationRecord
import net.kigawa.kodel.api.err.Res

/** テスト用のインメモリ実装。永続化は行わず、同一 JVM（メモリ）内でのみ状態を保持する。 */
internal class FakeIdentityRepository : IdentityRepository {

    val saved: MutableMap<String, Identity> = mutableMapOf()

    override fun save(identity: Identity): Res<Unit, KidiErr> {
        saved[identity.globalId.value] = identity
        return Res.Ok(Unit)
    }

    override fun find(globalId: GlobalId): Res<Identity?, KidiErr> = Res.Ok(saved[globalId.value])
}

/** テスト用のインメモリ実装。 */
internal class FakeCredentialRevocationRepository : CredentialRevocationRepository {

    val revoked: MutableMap<String, RevocationRecord> = mutableMapOf()

    override fun revoke(record: RevocationRecord): Res<RevocationRecord, KidiErr> {
        if (revoked.containsKey(record.credentialId)) {
            return Res.Err(CredentialAlreadyRevokedErr())
        }
        revoked[record.credentialId] = record
        return Res.Ok(record)
    }

    override fun findRevocation(credentialId: String): Res<RevocationRecord?, KidiErr> = Res.Ok(revoked[credentialId])
}
