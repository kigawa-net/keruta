package net.kigawa.keruta.kidi.usecase.privacy

import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceFailedErr
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceRequestInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredential
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredentialBlinder
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceIdGenerator
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceState
import net.kigawa.kodel.api.err.Res

/**
 * ブラインド発行の開始入力（端末側）。
 *
 * @param credential 発行を受けたい匿名資格情報（秘密・エポック・主張）
 */
data class StartCredentialIssuanceInput(
    val credential: AnonymousCredential,
)

/**
 * 匿名資格情報のブラインド発行要求を生成する（kidi-privacy.md §3-3 手順 1）。
 *
 * 資格情報の秘密や主張の値を要求に含めない。発行側へ送るのはブラインド化
 * コミットメント・要求する主張名・エポックのみで、途中状態
 * （[CredentialIssuanceState]）は端末のみが保持する。
 */
interface StartCredentialIssuanceUseCase {
    suspend fun execute(input: StartCredentialIssuanceInput): Res<CredentialIssuanceState, KidiErr>
}

class StartCredentialIssuanceUseCaseImpl(
    private val blinder: AnonymousCredentialBlinder,
    private val issuanceIdGenerator: CredentialIssuanceIdGenerator,
) : StartCredentialIssuanceUseCase {
    override suspend fun execute(
        input: StartCredentialIssuanceInput,
    ): Res<CredentialIssuanceState, KidiErr> {
        val credential = input.credential
        if (!isValidCredential(credential)) {
            return Res.Err(CredentialIssuanceRequestInvalidErr())
        }
        val requestId = issuanceIdGenerator.generate()
        if (requestId.value.isBlank()) {
            return Res.Err(CredentialIssuanceRequestInvalidErr())
        }

        val state = when (val blinded = blinder.blind(credential, requestId)) {
            is Res.Err -> return Res.Err(
                CredentialIssuanceFailedErr(blinded.err.message ?: "credential blinding failed", blinded.err),
            )
            is Res.Ok -> blinded.value
        }

        val request = state.request
        if (
            state.credential != credential ||
            request.requestId != requestId ||
            request.blindedCommitment.isBlank() ||
            request.epoch != credential.epoch ||
            request.claimNames != credential.claims.map { it.name } ||
            state.blindingSecret.isBlank()
        ) {
            return Res.Err(CredentialIssuanceFailedErr("blinder returned an inconsistent issuance state"))
        }
        return Res.Ok(state)
    }

    private fun isValidCredential(credential: AnonymousCredential): Boolean {
        if (credential.credentialSecret.isBlank()) {
            return false
        }
        val names = credential.claims.map { it.name }
        return credential.claims.none { it.name.isBlank() || it.value.isBlank() } &&
            names.size == names.toSet().size
    }
}
