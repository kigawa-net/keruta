package net.kigawa.keruta.kidi.domain.verifier

import kotlinx.serialization.Serializable
import net.kigawa.keruta.kidi.domain.credential.CredentialKind

/**
 * 認証証明。
 *
 * Verifier Network 内で認証が完了したことを表し、JWT 発行の検証工程
 * （kidi-protocols.md §2-3）への入力として扱う。属性値は含まない。
 *
 * @param credentialId 認証の識別子
 * @param kind 認証手段の種類
 * @param issuedAtEpochMs 証明の発行時刻（ms）
 */
@Serializable
data class AuthenticationProof(
    val credentialId: String,
    val kind: CredentialKind,
    val issuedAtEpochMs: Long,
)
