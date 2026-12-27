package net.kigawa.keruta.kidi.domain.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 匿名資格情報のブラインド発行を行う発行側のポート。
 *
 * 発行要求に含まれるブラインド化コミットメントへブラインド署名して応答を返す。
 * 資格情報の秘密や属性値は要求に含まれないため、発行側はそれらを学習しない
 * （kidi-privacy.md §3-3）。具体的な暗号方式の実装は後続フェーズで提供する。
 */
interface AnonymousCredentialIssuer {

    /** 現エポックの鍵でブラインド署名し、応答を返す。 */
    fun issue(request: CredentialIssuanceRequest): Res<CredentialIssuanceResponse, KidiErr>
}
