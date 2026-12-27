package net.kigawa.keruta.kidi.domain.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 匿名資格情報のブラインド発行を行う端末側のポート。
 *
 * 発行側に秘密・属性値を渡さずに、発行要求の生成（blind）と、
 * 受け取ったブラインド署名の検証・アンブラインド（unblind）を行う。
 * 具体的な暗号方式（ブラインド署名等）の実装は後続フェーズで提供するため、
 * 本フェーズはポートとテスト用 Fake のみを定義する。
 */
interface AnonymousCredentialBlinder {

    /**
     * [credential] の内容を隠したブラインド発行要求と、端末のみが保持する
     * 途中状態を生成する。要求には秘密や属性値を含めてはならない。
     */
    fun blind(
        credential: AnonymousCredential,
        requestId: CredentialIssuanceId,
    ): Res<CredentialIssuanceState, KidiErr>

    /**
     * [response] のブラインド署名を検証・アンブラインドして資格情報を確定する。
     * 応答が要求と対応しない場合は Err を返す。
     */
    fun unblind(
        state: CredentialIssuanceState,
        response: CredentialIssuanceResponse,
    ): Res<AnonymousCredential, KidiErr>
}
