package net.kigawa.keruta.kidi.usecase.pseudonym

import net.kigawa.keruta.kidi.domain.err.ApplicationIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.GlobalIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.identity.ServiceScopedId
import net.kigawa.keruta.kidi.domain.pseudonym.PseudonymDeriver
import net.kigawa.kodel.api.err.Res

/**
 * GlobalId と ApplicationId から ServiceScopedId（仮名ID）を導出する。
 *
 * 入力検証後、PseudonymDeriver に委譲する。
 * Global ID は呼び出し側（Identity Client）にのみ存在し、導出結果以外は返さない。
 */
interface DeriveServiceScopedIdUseCase {
    suspend fun execute(input: DeriveServiceScopedIdInput): Res<ServiceScopedId, KidiErr>
}

class DeriveServiceScopedIdUseCaseImpl(
    private val pseudonymDeriver: PseudonymDeriver,
) : DeriveServiceScopedIdUseCase {
    override suspend fun execute(input: DeriveServiceScopedIdInput): Res<ServiceScopedId, KidiErr> {
        if (input.globalId.value.isBlank()) {
            return Res.Err(GlobalIdInvalidErr())
        }
        if (input.applicationId.value.isBlank()) {
            return Res.Err(ApplicationIdInvalidErr())
        }
        return Res.Ok(pseudonymDeriver.derive(input.globalId, input.applicationId))
    }
}
