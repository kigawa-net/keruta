package net.kigawa.keruta.kidi.domain.err

sealed class KidiErr(message: String, cause: Throwable? = null) : Exception(message, cause)

class GlobalIdInvalidErr : KidiErr("GlobalId must not be blank")

class ApplicationIdInvalidErr : KidiErr("ApplicationId must not be blank")
