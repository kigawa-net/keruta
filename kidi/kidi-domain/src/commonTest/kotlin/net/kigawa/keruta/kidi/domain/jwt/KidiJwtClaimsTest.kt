package net.kigawa.keruta.kidi.domain.jwt

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KidiJwtClaimsTest {

    private val claims = KidiJwtClaims(
        issuer = "https://id.example.com",
        subject = "service-scoped-id",
        audience = "app-1",
        permissions = listOf("read"),
        issuedAtEpochSec = 1797530400,
        expiresAtEpochSec = 1797530700,
        jwtId = "jti-1",
    )

    @Test
    fun `JWT仕様のフィールド名でシリアライズされる`() {
        val json = Json.encodeToString(claims)

        assertTrue(json.contains("\"iss\":\"https://id.example.com\""), json)
        assertTrue(json.contains("\"sub\":\"service-scoped-id\""), json)
        assertTrue(json.contains("\"aud\":\"app-1\""), json)
        assertTrue(json.contains("\"permissions\":[\"read\"]"), json)
        assertTrue(json.contains("\"iat\":1797530400"), json)
        assertTrue(json.contains("\"exp\":1797530700"), json)
        assertTrue(json.contains("\"jti\":\"jti-1\""), json)
    }

    @Test
    fun `JSONから元のクレームに戻る`() {
        val json = Json.encodeToString(claims)

        val decoded = Json.decodeFromString<KidiJwtClaims>(json)

        assertEquals(claims, decoded)
    }
}
