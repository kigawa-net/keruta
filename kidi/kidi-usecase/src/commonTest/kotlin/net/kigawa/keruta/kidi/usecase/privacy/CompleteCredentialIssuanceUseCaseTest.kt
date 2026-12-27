package net.kigawa.keruta.kidi.usecase.privacy

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceFailedErr
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceRequestInvalidErr
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceResponseInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredential
import net.kigawa.keruta.kidi.domain.privacy.AttributeClaim
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceId
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceRequest
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceResponse
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceState
import net.kigawa.keruta.kidi.usecase.FakeAnonymousCredentialBlinder
import net.kigawa.keruta.kidi.usecase.FakeAnonymousCredentialIssuer
import net.kigawa.keruta.kidi.usecase.FakeCredentialIssuanceIdGenerator
import net.kigawa.keruta.kidi.usecase.FakeEpochStore
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class CompleteCredentialIssuanceUseCaseTest {

    private val blinder = FakeAnonymousCredentialBlinder()
    private val useCase = CompleteCredentialIssuanceUseCaseImpl(blinder)

    private val credential = AnonymousCredential(
        credentialSecret = "top-secret",
        epoch = 3L,
        claims = listOf(AttributeClaim(name = "email_verified", value = "true")),
    )

    private val request = CredentialIssuanceRequest(
        requestId = CredentialIssuanceId("issuance-1"),
        blindedCommitment = "blinded-1",
        claimNames = listOf("email_verified"),
        epoch = 3L,
    )

    private val state = CredentialIssuanceState(
        credential = credential,
        request = request,
        blindingSecret = "blinding-secret-1",
    )

    private val response = CredentialIssuanceResponse(
        requestId = CredentialIssuanceId("issuance-1"),
        blindSignature = "blind-signature-1",
        epoch = 3L,
    )

    private fun input(
        state: CredentialIssuanceState = this.state,
        response: CredentialIssuanceResponse = this.response,
    ) = CompleteCredentialIssuanceInput(state, response)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `対応する応答で匿名資格情報が確定する`() = runTest {
        val issued = useCase.execute(input()).valueOrThrow()

        assertEquals(credential, issued)
        assertEquals(state, blinder.lastState)
        assertEquals(response, blinder.lastResponse)
    }

    @Test
    fun `応答の要求IDやエポックが一致しないとエラーになりアンブラインドしない`() = runTest {
        val wrongIdErr = useCase.execute(
            input(response = response.copy(requestId = CredentialIssuanceId("other"))),
        ).errOrThrow()
        val wrongEpochErr = useCase.execute(
            input(response = response.copy(epoch = 2L)),
        ).errOrThrow()
        val blankSignatureErr = useCase.execute(
            input(response = response.copy(blindSignature = " ")),
        ).errOrThrow()

        assertTrue(wrongIdErr is CredentialIssuanceResponseInvalidErr, "unexpected err: $wrongIdErr")
        assertTrue(wrongEpochErr is CredentialIssuanceResponseInvalidErr, "unexpected err: $wrongEpochErr")
        assertTrue(blankSignatureErr is CredentialIssuanceResponseInvalidErr, "unexpected err: $blankSignatureErr")
        assertNull(blinder.lastState)
    }

    @Test
    fun `途中状態が不整合ならエラーになりアンブラインドしない`() = runTest {
        val invalidStates = listOf(
            state.copy(credential = credential.copy(credentialSecret = " ")),
            state.copy(blindingSecret = " "),
            state.copy(request = request.copy(requestId = CredentialIssuanceId(" "))),
            state.copy(request = request.copy(blindedCommitment = " ")),
            state.copy(request = request.copy(epoch = 2L)),
            state.copy(request = request.copy(claimNames = listOf("email_verified", "extra"))),
            state.copy(
                credential = credential.copy(
                    claims = listOf(
                        AttributeClaim(name = "email_verified", value = "true"),
                        AttributeClaim(name = "email_verified", value = "false"),
                    ),
                ),
                request = request.copy(claimNames = listOf("email_verified", "email_verified")),
            ),
            state.copy(
                credential = credential.copy(
                    claims = listOf(AttributeClaim(name = "email_verified", value = " ")),
                ),
            ),
        )

        for (invalidState in invalidStates) {
            val err = useCase.execute(input(state = invalidState)).errOrThrow()

            assertTrue(err is CredentialIssuanceRequestInvalidErr, "unexpected err: $err")
        }
        assertNull(blinder.lastState)
    }

    @Test
    fun `アンブラインド処理の失敗はCredentialIssuanceFailedErrになる`() = runTest {
        blinder.unblindFailWith = CredentialIssuanceFailedErr("unblind failed")

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is CredentialIssuanceFailedErr, "unexpected err: $err")
        assertEquals("unblind failed", err.message)
    }

    @Test
    fun `アンブラインド結果が元の資格情報と一致しない場合はエラーになる`() = runTest {
        val mismatchedCredentials = listOf(
            credential.copy(credentialSecret = "other-secret"),
            credential.copy(epoch = 2L),
            credential.copy(claims = listOf(AttributeClaim(name = "email_verified", value = "false"))),
        )

        for (mismatched in mismatchedCredentials) {
            blinder.unblindCredentialOverride = mismatched

            val err = useCase.execute(input()).errOrThrow()

            assertTrue(err is CredentialIssuanceResponseInvalidErr, "unexpected err: $err")
        }
    }

    @Test
    fun `開始から発行完了までの2往復フローで同じ資格情報が確定する`() = runTest {
        val issuer = FakeAnonymousCredentialIssuer()
        val startUseCase = StartCredentialIssuanceUseCaseImpl(
            blinder = blinder,
            issuanceIdGenerator = FakeCredentialIssuanceIdGenerator("issuance-1"),
        )
        val issueUseCase = IssueAnonymousCredentialUseCaseImpl(
            issuer = issuer,
            epochStore = FakeEpochStore(initialEpoch = 3L),
        )

        val started = startUseCase.execute(StartCredentialIssuanceInput(credential)).valueOrThrow()
        val issued = issueUseCase.execute(IssueAnonymousCredentialInput(started.request)).valueOrThrow()
        val completed = useCase.execute(CompleteCredentialIssuanceInput(started, issued)).valueOrThrow()

        assertEquals(credential, completed)
        assertEquals(started.request, issuer.lastRequest)
        val issuerRequestJson = Json.encodeToString(issuer.lastRequest)
        assertFalse(issuerRequestJson.contains("top-secret"), issuerRequestJson)
        assertFalse(issuerRequestJson.contains("\"true\""), issuerRequestJson)
    }
}
