package net.kigawa.keruta.kidi.domain.verifier

import kotlinx.serialization.Serializable

/**
 * 認証チャレンジの識別子。
 */
@Serializable
data class ChallengeId(val value: String)
