package net.kigawa.keruta.kidi.domain.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 匿名提示の proof を検証するポート（検証者側）。
 *
 * 現エポックの公開検証材料（[verificationKey]）と現時点の失効アキュムレータ
 * （[revocationAccumulator]）で [presentation] の proof を検証する。
 * 失効済み credential の提示や古い witness による提示は失敗する。
 * 検証に失敗した場合は Err を返す。
 */
interface AnonymousProofVerifier {

    fun verify(
        verificationKey: String,
        challenge: PresentationChallenge,
        presentation: AnonymousPresentation,
        revocationAccumulator: RevocationAccumulator,
    ): Res<Unit, KidiErr>
}
