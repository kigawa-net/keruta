package net.kigawa.keruta.kidi.domain.err

sealed class KidiErr(message: String, cause: Throwable? = null) : Exception(message, cause)

class GlobalIdInvalidErr : KidiErr("GlobalId must not be blank")

class ApplicationIdInvalidErr : KidiErr("ApplicationId must not be blank")

class CredentialIdInvalidErr : KidiErr("credentialId must not be blank")

class IdentityNotFoundErr : KidiErr("Identity not found")

class CredentialAlreadyRegisteredErr : KidiErr("Credential already registered")

class CredentialNotFoundErr : KidiErr("Credential not found")

class CredentialAlreadyRevokedErr : KidiErr("Credential already revoked")

class ServiceScopedIdInvalidErr : KidiErr("ServiceScopedId must not be blank")

class JwtValidityInvalidErr : KidiErr("JWT validity must be positive and exp must be after iat")

class JwtIssueErr(message: String, cause: Throwable? = null) : KidiErr(message, cause)

class ThresholdSignErr(message: String, cause: Throwable? = null) : KidiErr(message, cause)
