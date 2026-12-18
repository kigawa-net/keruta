package net.kigawa.keruta.kidi.usecase.pseudonym

import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.identity.GlobalId

/**
 * ServiceScopedId（仮名ID）導出の入力。
 */
data class DeriveServiceScopedIdInput(
    val globalId: GlobalId,
    val applicationId: ApplicationId,
)
