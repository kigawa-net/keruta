package net.kigawa.keruta.kidi.usecase.privacy

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceFailedErr
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceRequestInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredential
import net.kigawa.keruta.kidi.domain.privacy.AttributeClaim
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceId
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceRequest
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceState
import net.kigawa.keruta.kidi.usecase.FakeAnonymousCredentialBlinder
import net.kigawa.keruta.kidi.usecase.FakeCredentialIssuanceIdGenerator
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class StartCredentialIssuanceUseCaseTest {

    private val blinder = FakeAnonymousCredentialBlinder()
    private val useCase = StartCredentialIssuanceUseCaseImpl(
        blinder = blinder,
        issuanceIdGenerator = FakeCredentialIssuanceIdGenerator("issuance-1"),
    )

    private val credential = AnonymousCredential(
        credentialSecret = "top-secret",
        epoch = 3L,
        claims = listOf(
            AttributeClaim(name = "email_verified", value = "true"),
            AttributeClaim(name = "department", value = "engineering"),
        ),
    )

    private fun input(credential: AnonymousCredential = this.credential) = StartCredentialIssuanceInput(credential)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `要求に秘密や属性値が含まれず途中状態に資格情報が保持される`() = runTest {
        val state = useCase.execute(input()).valueOrThrow()

        assertEquals(credential, state.credential)
        assertEquals(
            CredentialIssuanceRequest(
                requestId = CredentialIssuanceId("issuance-1"),
                blindedCommitment = "blinded-issuance-1",
                claimNames = listOf("email_verified", "department"),
                epoch = 3L,
            ),
            state.request,
        )
        assertEquals("blinding-secret-1", state.blindingSecret)
        assertEquals(credential, blinder.lastCredential)
        assertEquals(CredentialIssuanceId("issuance-1"), blinder.lastRequestId)

        val requestJson = Json.encodeToString(state.request)
        assertFalse(requestJson.contains("top-secret"), requestJson)
        assertFalse(requestJson.contains("engineering"), requestJson)
        assertFalse(requestJson.contains("\"true\""), requestJson)
    }

    @Test
    fun `主張が空でも発行要求を生成できる`() = runTest {
        val state = useCase.execute(input(credential.copy(claims = emptyList()))).valueOrThrow()

        assertTrue(state.request.claimNames.isEmpty())
    }

    @Test
    fun `空の秘密はエラーになりブラインドしない`() = runTest {
        val err = useCase.execute(input(credential.copy(credentialSecret = " "))).errOrThrow()

        assertTrue(err is CredentialIssuanceRequestInvalidErr, "unexpected err: $err")
        assertNull(blinder.lastCredential)
    }

    @Test
    fun `空または重複した主張があるとエラーになりブラインドしない`() = runTest {
        val blankNameErr = useCase.execute(
            input(
                credential.copy(
                    claims = listOf(
                        AttributeClaim(name = "email_verified", value = "true"),
                        AttributeClaim(name = " ", value = "x"),
                    ),
                ),
            ),
        ).errOrThrow()
        val blankValueErr = useCase.execute(
            input(
                credential.copy(
                    claims = listOf(AttributeClaim(name = "email_verified", value = " ")),
                ),
            ),
        ).errOrThrow()
        val duplicateErr = useCase.execute(
            input(
                credential.copy(
                    claims = listOf(
                        AttributeClaim(name = "email_verified", value = "true"),
                        AttributeClaim(name = "email_verified", value = "false"),
                    ),
                ),
            ),
        ).errOrThrow()

        assertTrue(blankNameErr is CredentialIssuanceRequestInvalidErr, "unexpected err: $blankNameErr")
        assertTrue(blankValueErr is CredentialIssuanceRequestInvalidErr, "unexpected err: $blankValueErr")
        assertTrue(duplicateErr is CredentialIssuanceRequestInvalidErr, "unexpected err: $duplicateErr")
        assertNull(blinder.lastCredential)
    }

    @Test
    fun `生成された要求IDが空ならエラーになりブラインドしない`() = runTest {
        val blankIdUseCase = StartCredentialIssuanceUseCaseImpl(
            blinder = blinder,
            issuanceIdGenerator = FakeCredentialIssuanceIdGenerator(" "),
        )

        val err = blankIdUseCase.execute(input()).errOrThrow()

        assertTrue(err is CredentialIssuanceRequestInvalidErr, "unexpected err: $err")
        assertNull(blinder.lastCredential)
    }

    @Test
    fun `ブラインド処理の失敗はCredentialIssuanceFailedErrになる`() = runTest {
        blinder.blindFailWith = CredentialIssuanceFailedErr("blinding failed")

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is CredentialIssuanceFailedErr, "unexpected err: $err")
        assertEquals("blinding failed", err.message)
    }

    @Test
    fun `ブラインド結果の要求が資格情報と不整合ならエラーになる`() = runTest {
        val validState = CredentialIssuanceState(
            credential = credential,
            request = CredentialIssuanceRequest(
                requestId = CredentialIssuanceId("issuance-1"),
                blindedCommitment = "blinded-issuance-1",
                claimNames = listOf("email_verified"),
                epoch = 3L,
            ),
            blindingSecret = "blinding-secret-1",
        )
        val invalidStates = listOf(
            validState.copy(request = validState.request.copy(requestId = CredentialIssuanceId("other"))),
            validState.copy(request = validState.request.copy(epoch = 2L)),
            validState.copy(request = validState.request.copy(blindedCommitment = " ")),
            validState.copy(request = validState.request.copy(claimNames = listOf("email_verified", "extra"))),
            validState.copy(credential = credential.copy(credentialSecret = "other-secret")),
            validState.copy(blindingSecret = " "),
        )

        for (invalidState in invalidStates) {
            blinder.stateOverride = invalidState

            val err = useCase.execute(input()).errOrThrow()

            assertTrue(err is CredentialIssuanceFailedErr, "unexpected err: $err")
        }
    }
}
