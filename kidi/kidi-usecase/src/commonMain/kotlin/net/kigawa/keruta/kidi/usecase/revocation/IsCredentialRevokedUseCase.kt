package net.kigawa.keruta.kidi.usecase.revocation

import net.kigawa.keruta.kidi.domain.err.CredentialIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.revocation.CredentialRevocationRepository
import net.kigawa.kodel.api.err.Res

/**
 * 認証情報が失効済みかどうかを照会する。
 *
 * 認証証明の検証や JWT 発行の検証フローから呼び出される。
 * 未失効の場合は `Res.Ok(false)` を返す（未登録の credentialId も false）。
 */
data class IsCredentialRevokedInput(
    val credentialId: String,
)

interface IsCredentialRevokedUseCase {
    suspend fun execute(input: IsCredentialRevokedInput): Res<Boolean, KidiErr>
}

class IsCredentialRevokedUseCaseImpl(
    private val revocationRepository: CredentialRevocationRepository,
) : IsCredentialRevokedUseCase {
    override suspend fun execute(input: IsCredentialRevokedInput): Res<Boolean, KidiErr> {
        if (input.credentialId.isBlank()) {
            return Res.Err(CredentialIdInvalidErr())
        }

        return when (val found = revocationRepository.findRevocation(input.credentialId)) {
            is Res.Err -> found.convert()
            is Res.Ok -> Res.Ok(found.value != null)
        }
    }
}
