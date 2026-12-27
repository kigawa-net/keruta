package net.kigawa.keruta.kidi.domain.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 匿名提示の proof を検証するポート（検証者側）。
 *
 * 現エポックの公開検証材料（[verificationKey]）で [presentation] の proof を検証する。
 * 失効状態・エポックの暗号学的検証も実装側の責務とする（本フェーズはポートと
 * テスト用 Fake のみ）。検証に失敗した場合は Err を返す。
 */
interface AnonymousProofVerifier {

    fun verify(
        verificationKey: String,
        challenge: PresentationChallenge,
        presentation: AnonymousPresentation,
    ): Res<Unit, KidiErr>
}
