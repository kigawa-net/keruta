package net.kigawa.keruta.kidi.usecase.identity

import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.credential.CredentialReference
import net.kigawa.keruta.kidi.domain.err.CredentialAlreadyRegisteredErr
import net.kigawa.keruta.kidi.domain.err.CredentialIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.GlobalIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.IdentityNotFoundErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.identity.GlobalId
import net.kigawa.keruta.kidi.domain.identity.Identity
import net.kigawa.keruta.kidi.domain.identity.IdentityRepository
import net.kigawa.kodel.api.err.Res

/**
 * Identity に認証情報の参照を追加する。
 *
 * credentialId は Verifier Network 内の識別子で、秘密情報を含まない。
 * 同一 credentialId の二重登録は [CredentialAlreadyRegisteredErr] で拒否する。
 */
data class AddCredentialInput(
    val globalId: GlobalId,
    val kind: CredentialKind,
    val credentialId: String,
)

interface AddCredentialUseCase {
    suspend fun execute(input: AddCredentialInput): Res<Identity, KidiErr>
}

class AddCredentialUseCaseImpl(
    private val identityRepository: IdentityRepository,
) : AddCredentialUseCase {
    override suspend fun execute(input: AddCredentialInput): Res<Identity, KidiErr> {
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
        if (identity.credentials.any { it.credentialId == input.credentialId }) {
            return Res.Err(CredentialAlreadyRegisteredErr())
        }

        val updated = identity.copy(
            credentials = identity.credentials + CredentialReference(
                kind = input.kind,
                credentialId = input.credentialId,
            ),
        )
        when (val saved = identityRepository.save(updated)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(updated)
    }
}
