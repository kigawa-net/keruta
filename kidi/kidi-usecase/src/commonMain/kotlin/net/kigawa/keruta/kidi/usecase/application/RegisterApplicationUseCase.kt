package net.kigawa.keruta.kidi.usecase.application

import net.kigawa.keruta.kidi.domain.application.Application
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.application.ApplicationRepository
import net.kigawa.keruta.kidi.domain.err.ApplicationAlreadyExistsErr
import net.kigawa.keruta.kidi.domain.err.ApplicationIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.ApplicationNameInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.RedirectUriInvalidErr
import net.kigawa.kodel.api.err.Res

/**
 * アプリケーションを kidi に登録する。
 *
 * applicationId は JWT の aud にもなる。redirectUris は認証フローで
 * リダイレクト先として受け付ける URI のホワイトリスト（空は不可）。
 * 既に登録済みの applicationId は [ApplicationAlreadyExistsErr] で拒否する。
 */
data class RegisterApplicationInput(
    val applicationId: ApplicationId,
    val name: String,
    val redirectUris: List<String>,
)

interface RegisterApplicationUseCase {
    suspend fun execute(input: RegisterApplicationInput): Res<Application, KidiErr>
}

class RegisterApplicationUseCaseImpl(
    private val applicationRepository: ApplicationRepository,
) : RegisterApplicationUseCase {
    override suspend fun execute(input: RegisterApplicationInput): Res<Application, KidiErr> {
        if (input.applicationId.value.isBlank()) {
            return Res.Err(ApplicationIdInvalidErr())
        }
        if (input.name.isBlank()) {
            return Res.Err(ApplicationNameInvalidErr())
        }
        if (input.redirectUris.isEmpty() || input.redirectUris.any { it.isBlank() }) {
            return Res.Err(RedirectUriInvalidErr())
        }

        when (val existing = applicationRepository.find(input.applicationId)) {
            is Res.Err -> return existing.convert()
            is Res.Ok -> if (existing.value != null) {
                return Res.Err(ApplicationAlreadyExistsErr())
            }
        }

        val application = Application(
            applicationId = input.applicationId,
            name = input.name,
            redirectUris = input.redirectUris,
        )
        when (val saved = applicationRepository.save(application)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(application)
    }
}
