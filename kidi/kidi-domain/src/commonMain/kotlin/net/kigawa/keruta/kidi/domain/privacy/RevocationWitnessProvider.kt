package net.kigawa.keruta.kidi.domain.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 失効アキュムレータの非会員 witness を生成するポート（端末側）。
 *
 * 現在のアキュムレータと端末が保持する資格情報から、失効していないことを
 * 示す witness を作る。credential の秘密は端末から出ない。
 * 具体的な暗号方式の実装は後続フェーズで提供する。
 */
interface RevocationWitnessProvider {

    fun witness(
        accumulator: RevocationAccumulator,
        credential: AnonymousCredential,
    ): Res<RevocationWitness, KidiErr>
}
