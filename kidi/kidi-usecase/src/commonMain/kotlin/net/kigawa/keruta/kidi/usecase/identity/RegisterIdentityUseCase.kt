package net.kigawa.keruta.kidi.usecase.identity

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.identity.GlobalIdGenerator
import net.kigawa.keruta.kidi.domain.identity.Identity
import net.kigawa.keruta.kidi.domain.identity.IdentityKind
import net.kigawa.keruta.kidi.domain.identity.IdentityRepository
import net.kigawa.kodel.api.err.Res

/**
 * 新しい Identity を登録する。
 *
 * [GlobalIdGenerator] で GlobalId を生成し、[IdentityRepository] に保存する。
 * 認証情報は登録時に持たず、後から Credential 追加ユースケースで付与する。
 */
data class RegisterIdentityInput(
    val kind: IdentityKind,
)

interface RegisterIdentityUseCase {
    suspend fun execute(input: RegisterIdentityInput): Res<Identity, KidiErr>
}

class RegisterIdentityUseCaseImpl(
    private val globalIdGenerator: GlobalIdGenerator,
    private val identityRepository: IdentityRepository,
) : RegisterIdentityUseCase {
    override suspend fun execute(input: RegisterIdentityInput): Res<Identity, KidiErr> {
        val identity = Identity(globalId = globalIdGenerator.generate(), kind = input.kind)

        when (val saved = identityRepository.save(identity)) {
            is Res.Err -> return saved.convert()
            is Res.Ok -> Unit
        }

        return Res.Ok(identity)
    }
}
