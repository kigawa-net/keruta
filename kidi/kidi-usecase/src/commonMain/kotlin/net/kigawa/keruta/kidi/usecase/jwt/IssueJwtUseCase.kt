package net.kigawa.keruta.kidi.usecase.jwt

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

/**
 * アプリケーション用の JWT を発行する。
 *
 * 入力を検証し、[KidiJwtClaims] を構築して [JwtIssuer] に委譲する。
 * iat / exp は JWT 仕様（NumericDate）に従い秒に変換する（exp は繰り上げ、必ず iat より後）。
 * Global ID や個人情報はクレームに含めない。
 */
data class IssueJwtInput(
    val subject: ServiceScopedId,
    val audience: ApplicationId,
    val permissions: List<String>,
    val currentTimeMs: Long,
    val validForMs: Long,
)

interface IssueJwtUseCase {
    suspend fun execute(input: IssueJwtInput): Res<SignedJwt, KidiErr>
}

class IssueJwtUseCaseImpl(
    private val issuer: String,
    private val jwtIssuer: JwtIssuer,
    private val jwtIdGenerator: JwtIdGenerator,
) : IssueJwtUseCase {
    override suspend fun execute(input: IssueJwtInput): Res<SignedJwt, KidiErr> {
        if (input.subject.value.isBlank()) {
            return Res.Err(ServiceScopedIdInvalidErr())
        }
        if (input.audience.value.isBlank()) {
            return Res.Err(ApplicationIdInvalidErr())
        }
        if (input.validForMs <= 0) {
            return Res.Err(JwtValidityInvalidErr())
        }

        // JWT NumericDate（秒）に変換する。exp は繰り上げて必ず iat より後になるようにする
        val iat = input.currentTimeMs / 1000
        val exp = (input.currentTimeMs + input.validForMs + 999) / 1000
        if (exp <= iat) {
            return Res.Err(JwtValidityInvalidErr())
        }

        val claims = KidiJwtClaims(
            issuer = issuer,
            subject = input.subject.value,
            audience = input.audience.value,
            permissions = input.permissions,
            issuedAtEpochSec = iat,
            expiresAtEpochSec = exp,
            jwtId = jwtIdGenerator.generate(),
        )

        return when (val issued = jwtIssuer.issue(claims)) {
            is Res.Err -> issued.convert()
            is Res.Ok -> issued
        }
    }
}
