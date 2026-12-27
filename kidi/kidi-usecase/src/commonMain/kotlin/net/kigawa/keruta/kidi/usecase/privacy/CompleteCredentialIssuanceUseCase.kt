package net.kigawa.keruta.kidi.usecase.privacy

import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceFailedErr
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceRequestInvalidErr
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceResponseInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredential
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredentialBlinder
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceResponse
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceState
import net.kigawa.kodel.api.err.Res

/**
 * ブラインド発行の完了入力（端末側）。
 *
 * @param state 端末のみが保持する発行途中の状態
 * @param response 発行側から受け取ったブラインド署名応答
 */
data class CompleteCredentialIssuanceInput(
    val state: CredentialIssuanceState,
    val response: CredentialIssuanceResponse,
)

/**
 * 発行応答を検証・アンブラインドして匿名資格情報を確定する（kidi-privacy.md §3-3 手順 3）。
 *
 * 応答が要求 ID・エポックと対応し、署名が空でないことを確認したうえで
 * [AnonymousCredentialBlinder.unblind] を呼ぶ。確定した資格情報の秘密・エポック・
 * 主張が途中状態と一致しない場合は受け付けない。
 */
interface CompleteCredentialIssuanceUseCase {
    suspend fun execute(input: CompleteCredentialIssuanceInput): Res<AnonymousCredential, KidiErr>
}

class CompleteCredentialIssuanceUseCaseImpl(
    private val blinder: AnonymousCredentialBlinder,
) : CompleteCredentialIssuanceUseCase {
    override suspend fun execute(
        input: CompleteCredentialIssuanceInput,
    ): Res<AnonymousCredential, KidiErr> {
        val state = input.state
        val response = input.response
        if (!isValidState(state)) {
            return Res.Err(CredentialIssuanceRequestInvalidErr())
        }
        if (
            response.requestId != state.request.requestId ||
            response.epoch != state.request.epoch ||
            response.blindSignature.isBlank()
        ) {
            return Res.Err(CredentialIssuanceResponseInvalidErr())
        }

        val credential = when (val unblinded = blinder.unblind(state, response)) {
            is Res.Err -> return Res.Err(
                CredentialIssuanceFailedErr(unblinded.err.message ?: "credential unblinding failed", unblinded.err),
            )
            is Res.Ok -> unblinded.value
        }
        if (
            credential.credentialSecret != state.credential.credentialSecret ||
            credential.epoch != state.credential.epoch ||
            credential.claims != state.credential.claims
        ) {
            return Res.Err(CredentialIssuanceResponseInvalidErr())
        }
        return Res.Ok(credential)
    }

    private fun isValidState(state: CredentialIssuanceState): Boolean {
        val credential = state.credential
        val request = state.request
        if (credential.credentialSecret.isBlank() || state.blindingSecret.isBlank()) {
            return false
        }
        val names = credential.claims.map { it.name }
        if (credential.claims.any { it.name.isBlank() || it.value.isBlank() } || names.size != names.toSet().size) {
            return false
        }
        return request.requestId.value.isNotBlank() &&
            request.blindedCommitment.isNotBlank() &&
            request.epoch == credential.epoch &&
            request.claimNames == names
    }
}
