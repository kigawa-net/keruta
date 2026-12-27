package net.kigawa.keruta.kidi.usecase.privacy

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceEpochInvalidErr
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceFailedErr
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceRequestInvalidErr
import net.kigawa.keruta.kidi.domain.err.CredentialIssuanceResponseInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceId
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceRequest
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceResponse
import net.kigawa.keruta.kidi.usecase.FakeAnonymousCredentialIssuer
import net.kigawa.keruta.kidi.usecase.FakeEpochStore
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class IssueAnonymousCredentialUseCaseTest {

    private val issuer = FakeAnonymousCredentialIssuer()
    private val epochStore = FakeEpochStore(initialEpoch = 3L)
    private val useCase = IssueAnonymousCredentialUseCaseImpl(
        issuer = issuer,
        epochStore = epochStore,
    )

    private val request = CredentialIssuanceRequest(
        requestId = CredentialIssuanceId("issuance-1"),
        blindedCommitment = "blinded-1",
        claimNames = listOf("email_verified"),
        epoch = 3L,
    )

    private fun input(request: CredentialIssuanceRequest = this.request) = IssueAnonymousCredentialInput(request)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `現エポックの要求にブラインド署名の応答を返す`() = runTest {
        val response = useCase.execute(input()).valueOrThrow()

        assertEquals(CredentialIssuanceId("issuance-1"), response.requestId)
        assertEquals("blind-signature-1", response.blindSignature)
        assertEquals(3L, response.epoch)
        assertEquals(request, issuer.lastRequest)
    }

    @Test
    fun `主張名が空の要求でも発行できる`() = runTest {
        val response = useCase.execute(
            input(request.copy(claimNames = emptyList())),
        ).valueOrThrow()

        assertEquals(request.requestId, response.requestId)
    }

    @Test
    fun `空の要求IDやブラインドコミットメントはエラーになり署名しない`() = runTest {
        val blankIdErr = useCase.execute(
            input(request.copy(requestId = CredentialIssuanceId(" "))),
        ).errOrThrow()
        val blankCommitmentErr = useCase.execute(
            input(request.copy(blindedCommitment = " ")),
        ).errOrThrow()

        assertTrue(blankIdErr is CredentialIssuanceRequestInvalidErr, "unexpected err: $blankIdErr")
        assertTrue(blankCommitmentErr is CredentialIssuanceRequestInvalidErr, "unexpected err: $blankCommitmentErr")
        assertNull(issuer.lastRequest)
    }

    @Test
    fun `空または重複した主張名はエラーになり署名しない`() = runTest {
        val blankErr = useCase.execute(
            input(request.copy(claimNames = listOf("email_verified", " "))),
        ).errOrThrow()
        val duplicateErr = useCase.execute(
            input(request.copy(claimNames = listOf("email_verified", "email_verified"))),
        ).errOrThrow()

        assertTrue(blankErr is CredentialIssuanceRequestInvalidErr, "unexpected err: $blankErr")
        assertTrue(duplicateErr is CredentialIssuanceRequestInvalidErr, "unexpected err: $duplicateErr")
        assertNull(issuer.lastRequest)
    }

    @Test
    fun `古いエポックの要求はエラーになり署名しない`() = runTest {
        val err = useCase.execute(input(request.copy(epoch = 2L))).errOrThrow()

        assertTrue(err is CredentialIssuanceEpochInvalidErr, "unexpected err: $err")
        assertNull(issuer.lastRequest)
    }

    @Test
    fun `未来のエポックの要求はエラーになり署名しない`() = runTest {
        val err = useCase.execute(input(request.copy(epoch = 4L))).errOrThrow()

        assertTrue(err is CredentialIssuanceEpochInvalidErr, "unexpected err: $err")
        assertNull(issuer.lastRequest)
    }

    @Test
    fun `発行処理の失敗はCredentialIssuanceFailedErrになる`() = runTest {
        issuer.failWith = CredentialIssuanceFailedErr("issuer unavailable")

        val err = useCase.execute(input()).errOrThrow()

        assertTrue(err is CredentialIssuanceFailedErr, "unexpected err: $err")
        assertEquals("issuer unavailable", err.message)
    }

    @Test
    fun `応答が要求と対応しない場合はエラーになる`() = runTest {
        val invalidResponses = listOf(
            CredentialIssuanceResponse(
                requestId = CredentialIssuanceId("other"),
                blindSignature = "sig",
                epoch = 3L,
            ),
            CredentialIssuanceResponse(
                requestId = CredentialIssuanceId("issuance-1"),
                blindSignature = "sig",
                epoch = 2L,
            ),
            CredentialIssuanceResponse(
                requestId = CredentialIssuanceId("issuance-1"),
                blindSignature = " ",
                epoch = 3L,
            ),
        )

        for (invalidResponse in invalidResponses) {
            issuer.responseOverride = invalidResponse

            val err = useCase.execute(input()).errOrThrow()

            assertTrue(err is CredentialIssuanceResponseInvalidErr, "unexpected err: $err")
        }
    }
}
