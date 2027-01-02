package net.kigawa.keruta.kidi.domain.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 匿名提示のゼロ知識証明（proof）を生成するポート（端末側）。
 *
 * 資格情報とチャレンジから、所有・有効性・開示主張・失効されていないことを
 * 証明する proof を作る。具体的な暗号方式（BBS+ 等）の実装は後続フェーズで
 * 提供するため、本フェーズはポートとテスト用 Fake のみを定義する。
 */
interface AnonymousProofGenerator {

    /**
     * [credential] と [challenge] から proof を生成する。
     * [disclosedClaims] は要求された主張のみで、それ以外を含めてはならない。
     * [revocationWitness] は失効されていないことの証明に使う（現在の版の witness）。
     */
    fun generateProof(
        credential: AnonymousCredential,
        challenge: PresentationChallenge,
        disclosedClaims: List<AttributeClaim>,
        revocationWitness: RevocationWitness,
    ): Res<String, KidiErr>
}
