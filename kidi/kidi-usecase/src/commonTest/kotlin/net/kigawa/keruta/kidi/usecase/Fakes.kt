package net.kigawa.keruta.kidi.usecase

import net.kigawa.keruta.kidi.domain.application.Application
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.application.ApplicationRepository
import net.kigawa.keruta.kidi.domain.err.CredentialAlreadyRevokedErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.identity.GlobalId
import net.kigawa.keruta.kidi.domain.identity.Identity
import net.kigawa.keruta.kidi.domain.identity.IdentityRepository
import net.kigawa.keruta.kidi.domain.identity.SessionId
import net.kigawa.keruta.kidi.domain.revocation.CredentialRevocationRepository
import net.kigawa.keruta.kidi.domain.revocation.RevocationRecord
import net.kigawa.keruta.kidi.domain.session.AuthSession
import net.kigawa.keruta.kidi.domain.session.AuthSessionRepository
import net.kigawa.keruta.kidi.domain.session.AuthorizationCodeGenerator
import net.kigawa.keruta.kidi.domain.session.SessionIdGenerator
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

/** テスト用のインメモリ実装。 */
internal class FakeApplicationRepository : ApplicationRepository {

    val saved: MutableMap<String, Application> = mutableMapOf()

    override fun save(application: Application): Res<Unit, KidiErr> {
        saved[application.applicationId.value] = application
        return Res.Ok(Unit)
    }

    override fun find(applicationId: ApplicationId): Res<Application?, KidiErr> = Res.Ok(saved[applicationId.value])
}

/** テスト用のインメモリ実装。 */
internal class FakeAuthSessionRepository : AuthSessionRepository {

    val saved: MutableMap<String, AuthSession> = mutableMapOf()

    override fun save(session: AuthSession): Res<Unit, KidiErr> {
        saved[session.sessionId.value] = session
        return Res.Ok(Unit)
    }

    override fun find(sessionId: SessionId): Res<AuthSession?, KidiErr> = Res.Ok(saved[sessionId.value])

    override fun findByAuthorizationCode(authorizationCode: String): Res<AuthSession?, KidiErr> = Res.Ok(saved.values.firstOrNull { it.authorizationCode == authorizationCode })

    override fun delete(sessionId: SessionId): Res<Unit, KidiErr> {
        saved.remove(sessionId.value)
        return Res.Ok(Unit)
    }
}

/** テスト用。固定の SessionId を返す。 */
internal class FakeSessionIdGenerator(private val value: String = "session-1") : SessionIdGenerator {
    override fun generate(): SessionId = SessionId(value)
}

/** テスト用。固定の認可コードを返す。 */
internal class FakeAuthorizationCodeGenerator(private val value: String = "code-1") : AuthorizationCodeGenerator {
    override fun generate(): String = value
}
