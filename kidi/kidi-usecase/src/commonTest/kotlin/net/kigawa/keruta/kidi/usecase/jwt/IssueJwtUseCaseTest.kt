package net.kigawa.keruta.kidi.usecase.jwt

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.err.ApplicationIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.JwtValidityInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.ServiceScopedIdInvalidErr
import net.kigawa.keruta.kidi.domain.identity.ServiceScopedId
import net.kigawa.keruta.kidi.domain.jwt.JwtIdGenerator
import net.kigawa.keruta.kidi.domain.jwt.JwtIssuer
import net.kigawa.keruta.kidi.domain.jwt.KidiJwtClaims
import net.kigawa.keruta.kidi.domain.jwt.SignedJwt
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class IssueJwtUseCaseTest {

    private class FakeJwtIdGenerator(private val value: String = "jti-fixed") : JwtIdGenerator {
        override fun generate(): String = value
    }

    private class FakeJwtIssuer : JwtIssuer {
        var lastClaims: KidiJwtClaims? = null

        override fun issue(claims: KidiJwtClaims): Res<SignedJwt, KidiErr> {
            lastClaims = claims
            return Res.Ok(SignedJwt("signed:${claims.jwtId}"))
        }
    }

    private val issuer = "https://id.example.com"
    private val subject = ServiceScopedId("service-scoped-id")
    private val audience = ApplicationId("app-1")
    private val jwtIssuer = FakeJwtIssuer()
    private val useCase = IssueJwtUseCaseImpl(issuer, jwtIssuer, FakeJwtIdGenerator())

    private fun input(
        currentTimeMs: Long = 1797530400000L,
        validForMs: Long = 300000L,
        permissions: List<String> = listOf("read"),
        subject: ServiceScopedId = this.subject,
        audience: ApplicationId = this.audience,
    ) = IssueJwtInput(subject, audience, permissions, currentTimeMs, validForMs)

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    private fun <T> Res<T, KidiErr>.errOrThrow(): KidiErr = when (this) {
        is Res.Ok -> fail("Expected Err but got Ok")
        is Res.Err -> err
    }

    @Test
    fun `設計書の例と同じ時刻でiatとexpが秒に変換される`() = runTest {
        useCase.execute(input()).valueOrThrow()

        val claims = jwtIssuer.lastClaims!!
        assertEquals(1797530400L, claims.issuedAtEpochSec)
        assertEquals(1797530700L, claims.expiresAtEpochSec)
    }

    @Test
    fun `入力から正しいクレームが作られる`() = runTest {
        useCase.execute(input()).valueOrThrow()

        val claims = jwtIssuer.lastClaims!!
        assertEquals(issuer, claims.issuer)
        assertEquals("service-scoped-id", claims.subject)
        assertEquals("app-1", claims.audience)
        assertEquals(listOf("read"), claims.permissions)
        assertEquals("jti-fixed", claims.jwtId)
    }

    @Test
    fun `jtiはJwtIdGeneratorで生成される`() = runTest {
        val issuer2 = FakeJwtIssuer()
        val useCase2 = IssueJwtUseCaseImpl(issuer, issuer2, FakeJwtIdGenerator("jti-other"))

        useCase2.execute(input()).valueOrThrow()

        assertEquals("jti-other", issuer2.lastClaims!!.jwtId)
    }

    @Test
    fun `署名済みJWTが返る`() = runTest {
        val signed = useCase.execute(input()).valueOrThrow()

        assertEquals("signed:jti-fixed", signed.value)
    }

    @Test
    fun `validForMsが秒未満でもexpはiatより後になる`() = runTest {
        useCase.execute(input(currentTimeMs = 1797530400500L, validForMs = 100L)).valueOrThrow()

        val claims = jwtIssuer.lastClaims!!
        assertEquals(1797530400L, claims.issuedAtEpochSec)
        assertEquals(1797530401L, claims.expiresAtEpochSec)
        assertTrue(claims.expiresAtEpochSec > claims.issuedAtEpochSec)
    }

    @Test
    fun `空のsubjectはエラーになる`() = runTest {
        val err = useCase.execute(input(subject = ServiceScopedId(""))).errOrThrow()

        assertTrue(err is ServiceScopedIdInvalidErr, "unexpected err: $err")
    }

    @Test
    fun `空のaudienceはエラーになる`() = runTest {
        val err = useCase.execute(input(audience = ApplicationId(""))).errOrThrow()

        assertTrue(err is ApplicationIdInvalidErr, "unexpected err: $err")
    }

    @Test
    fun `validForMsが0以下はエラーになる`() = runTest {
        val err = useCase.execute(input(validForMs = 0L)).errOrThrow()

        assertTrue(err is JwtValidityInvalidErr, "unexpected err: $err")
    }
}
