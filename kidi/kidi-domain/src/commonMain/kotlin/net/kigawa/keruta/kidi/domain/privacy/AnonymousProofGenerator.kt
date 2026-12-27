package net.kigawa.keruta.kidi.domain.privacy

import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 匿名提示のゼロ知識証明（proof）を生成するポート（端末側）。
 *
 * 資格情報とチャレンジから、所有・有効性・開示主張を証明する proof を作る。
 * 具体的な暗号方式（BBS+ 等）の実装は後続フェーズで提供するため、
 * 本フェーズはポートとテスト用 Fake のみを定義する。
 */
interface AnonymousProofGenerator {

    /**
     * [credential] と [challenge] から proof を生成する。
     * [disclosedClaims] は要求された主張のみで、それ以外を含めてはならない。
     */
    fun generateProof(
        credential: AnonymousCredential,
        challenge: PresentationChallenge,
        disclosedClaims: List<AttributeClaim>,
    ): Res<String, KidiErr>
}
