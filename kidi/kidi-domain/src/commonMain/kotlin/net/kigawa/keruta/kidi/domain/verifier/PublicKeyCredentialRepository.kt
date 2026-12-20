package net.kigawa.keruta.kidi.domain.verifier

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 公開鍵資格情報の保存ポート。
 *
 * 保持するのは公開検証材料（[PublicKeyCredential.publicKey]）のみで、
 * 秘密鍵は扱わない（kidi-design.md §12）。
 */
interface PublicKeyCredentialRepository {

    /** 認証情報を保存する。 */
    fun save(credential: PublicKeyCredential): Res<Unit, KidiErr>

    /** credentialId で認証情報を参照する。存在しなければ null を返す。 */
    fun find(credentialId: String): Res<PublicKeyCredential?, KidiErr>
}
