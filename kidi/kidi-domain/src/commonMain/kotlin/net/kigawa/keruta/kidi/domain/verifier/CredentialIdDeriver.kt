package net.kigawa.keruta.kidi.domain.verifier

import net.kigawa.keruta.kidi.domain.credential.CredentialKind

/**
 * credentialId の導出ポート。
 *
 * Verifier は属性値（メールアドレス等）を永続状態に保持せず、
 * 属性から導出される credentialId だけで認証に対応する（kidi-design.md §12）。
 * 属性の正規化（trim・小文字化）は呼び出し側（usecase）で行う。
 */
interface CredentialIdDeriver {

    /** 属性から credentialId を導出する。種別を混ぜ、別種別で衝突しないようにする。 */
    fun derive(kind: CredentialKind, attribute: String): String
}
