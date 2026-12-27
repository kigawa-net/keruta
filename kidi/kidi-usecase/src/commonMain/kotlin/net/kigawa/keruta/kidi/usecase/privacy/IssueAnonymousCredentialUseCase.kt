package net.kigawa.keruta.kidi.usecase.privacy

import net.kigawa.keruta.kidi.domain.consensus.EpochStore
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceEpochInvalidErr
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceFailedErr
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceRequestInvalidErr
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceResponseInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredentialIssuer
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceRequest
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceResponse
import net.kigawa.kodel.api.err.Res

/**
 * 匿名資格情報の発行入力（発行側）。
 *
 * @param request 端末から受け取ったブラインド発行要求
 */
data class IssueAnonymousCredentialInput(
    val request: CredentialIssuanceRequest,
)

/**
 * ブラインド発行要求を検証し、発行側のブラインド署名応答を返す（kidi-privacy.md §3-3 手順 2）。
 *
 * 要求は端末の秘密や属性の値を含まない。発行できるのは現エポックの要求のみで、
 * 応答が要求 ID・エポックと対応することを確認する。失効済みエポックの要求や
 * 不正な要求には署名しない。
 */
interface IssueAnonymousCredentialUseCase {
    suspend fun execute(input: IssueAnonymousCredentialInput): Res<CredentialIssuanceResponse, KidiErr>
}

class IssueAnonymousCredentialUseCaseImpl(
    private val issuer: AnonymousCredentialIssuer,
    private val epochStore: EpochStore,
) : IssueAnonymousCredentialUseCase {
    override suspend fun execute(
        input: IssueAnonymousCredentialInput,
    ): Res<CredentialIssuanceResponse, KidiErr> {
        val request = input.request
        if (request.requestId.value.isBlank() || request.blindedCommitment.isBlank()) {
            return Res.Err(CredentialIssuanceRequestInvalidErr())
        }
        val claimNames = request.claimNames
        if (claimNames.any { it.isBlank() } || claimNames.size != claimNames.toSet().size) {
            return Res.Err(CredentialIssuanceRequestInvalidErr())
        }

        val currentEpoch = when (val current = epochStore.current()) {
            is Res.Err -> return current.convert()
            is Res.Ok -> current.value
        }
        if (request.epoch != currentEpoch) {
            return Res.Err(CredentialIssuanceEpochInvalidErr())
        }

        val response = when (val issued = issuer.issue(request)) {
            is Res.Err -> return Res.Err(
                CredentialIssuanceFailedErr(issued.err.message ?: "credential issuance failed", issued.err),
            )
            is Res.Ok -> issued.value
        }
        if (
            response.requestId != request.requestId ||
            response.epoch != request.epoch ||
            response.blindSignature.isBlank()
        ) {
            return Res.Err(CredentialIssuanceResponseInvalidErr())
        }
        return Res.Ok(response)
    }
}
