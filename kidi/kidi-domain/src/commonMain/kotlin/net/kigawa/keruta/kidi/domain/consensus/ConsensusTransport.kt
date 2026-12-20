package net.kigawa.keruta.kidi.domain.consensus

import net.kigawa.keruta.kidi.domain.err.ConsensusTransportErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * 分散合意のメッセージ広送ポート。
 *
 * P2P トランスポート（kidi-design §15 の `network/`）を抽象する。
 * 実装は後続フェーズで提供する。失敗時は [ConsensusTransportErr] に変換される。
 */
interface ConsensusTransport {

    /** メッセージをネットワーク全体へ広送する。 */
    fun broadcast(message: ConsensusMessage): Res<Unit, KidiErr>
}
