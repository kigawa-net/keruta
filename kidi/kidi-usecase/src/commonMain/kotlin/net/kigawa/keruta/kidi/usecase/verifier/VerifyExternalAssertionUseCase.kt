package net.kigawa.keruta.kidi.usecase.verifier

import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.err.CredentialRevokedErr
import net.kigawa.keruta.kidi.domain.err.ExternalAssertionInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.revocation.CredentialRevocationRepository
import net.kigawa.keruta.kidi.domain.verifier.AuthenticationProof
import net.kigawa.keruta.kidi.domain.verifier.CredentialIdDeriver
import net.kigawa.keruta.kidi.domain.verifier.ExternalAssertionVerifier
import net.kigawa.kodel.api.err.Res

/**
 * 外部アサーションの検証入力。
 *
 * @param idToken 外部 IdP（kise 等）が発行した ID トークン
 * @param currentTimeMs 現在時刻（ms）
 */
data class VerifyExternalAssertionInput(
    val idToken: String,
    val currentTimeMs: Long,
)

/**
 * 外部 IdP の ID トークンを検証し、認証証明を発行する。
 *
 * External Verifier（kidi-design.md §6）は外部認証基盤との連携を担い、
 * 検証そのものを外部 IdP に委ねる。credentialId は KICP の IdentityId 形式
 * （`"{issuer}:{subject}"`、kicp.md）から導出する（kidi-design.md §17 の
 * 「kise / kicp は External Verifier 連携の候補」に対する実装）。
 *
 * - 失効済み credential の証明は発行しない（CredentialRevocationRepository で照会）
 * - credential の登録・Identity への関連付けは本ユースケースの責務ではない
 *   （[net.kigawa.keruta.kidi.usecase.identity.AddCredentialUseCase] を使う）
 */
interface VerifyExternalAssertionUseCase {
    suspend fun execute(input: VerifyExternalAssertionInput): Res<AuthenticationProof, KidiErr>
}

class VerifyExternalAssertionUseCaseImpl(
    private val externalAssertionVerifier: ExternalAssertionVerifier,
    private val credentialIdDeriver: CredentialIdDeriver,
    private val credentialRevocationRepository: CredentialRevocationRepository,
) : VerifyExternalAssertionUseCase {
    override suspend fun execute(input: VerifyExternalAssertionInput): Res<AuthenticationProof, KidiErr> {
        if (input.idToken.isBlank()) {
            return Res.Err(ExternalAssertionInvalidErr())
        }

        val identity = when (val verified = externalAssertionVerifier.verify(input.idToken)) {
            is Res.Err -> return Res.Err(
                ExternalAssertionInvalidErr(verified.err.message ?: "external assertion is invalid", verified.err),
            )
            is Res.Ok -> verified.value
        }
        if (identity.issuer.isBlank() || identity.subject.isBlank()) {
            return Res.Err(ExternalAssertionInvalidErr())
        }

        // KICP の IdentityId 形式（issuer:subject）から導出する
        val credentialId = credentialIdDeriver.derive(
            CredentialKind.EXTERNAL,
            identity.issuer + IDENTITY_ID_SEPARATOR + identity.subject,
        )

        when (val revocation = credentialRevocationRepository.findRevocation(credentialId)) {
            is Res.Err -> return revocation.convert()
            is Res.Ok -> if (revocation.value != null) return Res.Err(CredentialRevokedErr())
        }

        return Res.Ok(
            AuthenticationProof(
                credentialId = credentialId,
                kind = CredentialKind.EXTERNAL,
                issuedAtEpochMs = input.currentTimeMs,
            ),
        )
    }

    private companion object {
        /** KICP IdentityId の issuer と subject の区切り（kicp.md §IdentityId） */
        private const val IDENTITY_ID_SEPARATOR = ":"
    }
}
