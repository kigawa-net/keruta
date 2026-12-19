package net.kigawa.keruta.kidi.usecase.revocation

import net.kigawa.keruta.kidi.domain.err.CredentialIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.CredentialNotFoundErr
import net.kigawa.keruta.kidi.domain.err.GlobalIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.IdentityNotFoundErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.identity.GlobalId
import net.kigawa.keruta.kidi.domain.identity.IdentityRepository
import net.kigawa.keruta.kidi.domain.revocation.CredentialRevocationRepository
import net.kigawa.keruta.kidi.domain.revocation.RevocationRecord
import net.kigawa.kodel.api.err.Res

/**
 * Identity の認証情報（credentialId）を失効させる。
 *
 * 失効記録を [CredentialRevocationRepository] に保存し、Identity から
 * CredentialReference を除去する。照会は [IsCredentialRevokedUseCase] で行う。
 */
data class RevokeCredentialInput(
    val globalId: GlobalId,
    val credentialId: String,
    val currentTimeMs: Long,
    val reason: String? = null,
)

interface RevokeCredentialUseCase {
    suspend fun execute(input: RevokeCredentialInput): Res<RevocationRecord, KidiErr>
}

class RevokeCredentialUseCaseImpl(
    private val identityRepository: IdentityRepository,
    private val revocationRepository: CredentialRevocationRepository,
) : RevokeCredentialUseCase {
    override suspend fun execute(input: RevokeCredentialInput): Res<RevocationRecord, KidiErr> {
        if (input.globalId.value.isBlank()) {
            return Res.Err(GlobalIdInvalidErr())
        }
        if (input.credentialId.isBlank()) {
            return Res.Err(CredentialIdInvalidErr())
        }

        val identity = when (val found = identityRepository.find(input.globalId)) {
            is Res.Err -> return found.convert()
            is Res.Ok -> found.value ?: return Res.Err(IdentityNotFoundErr())
        }
        if (identity.credentials.none { it.credentialId == input.credentialId }) {
            return Res.Err(CredentialNotFoundErr())
        }

        val record = RevocationRecord(
            credentialId = input.credentialId,
            revokedAtEpochMs = input.currentTimeMs,
            reason = input.reason,
        )
        when (val saved = revocationRepository.revoke(record)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }

        val updated = identity.copy(
            credentials = identity.credentials.filterNot { it.credentialId == input.credentialId },
        )
        when (val saved = identityRepository.save(updated)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(record)
    }
}
