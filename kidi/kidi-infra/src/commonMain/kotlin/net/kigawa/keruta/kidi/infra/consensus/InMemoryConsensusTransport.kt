package net.kigawa.keruta.kidi.infra.consensus

import net.kigawa.keruta.kidi.domain.consensus.ConsensusMessage
import net.kigawa.keruta.kidi.domain.consensus.ConsensusTransport
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.kodel.api.err.Res

/**
 * インメモリの [ConsensusTransport] 実装。
 *
 * プロセス内の「ネットワーク」を模し、登録されたハンドラへメッセージを配信する。
 * 配信はキューに取り込み、[drain] で空になるまで配送する（決定的な統合テストのため）。
 *
 * - 配信先は**登録ハンドラ全体**（送信者自身も含む）。受信側ユースケースの
 *   冪等処理（重複投票の排除）が吸収する
 * - 実 P2P トランスポート（TCP 等）は後続フェーズ。本実装は統合テストと
 *   ローカル開発で使う
 */
class InMemoryConsensusTransport : ConsensusTransport {

    private val handlers = mutableListOf<suspend (ConsensusMessage) -> Unit>()
    private val queue = ArrayDeque<ConsensusMessage>()

    /** 受信ハンドラを登録する（ノードごとに 1 つ）。 */
    fun subscribe(handler: suspend (ConsensusMessage) -> Unit) {
        handlers += handler
    }

    override fun broadcast(message: ConsensusMessage): Res<Unit, KidiErr> {
        queue.addLast(message)
        return Res.Ok(Unit)
    }

    /**
     * キューが空になるまで全ハンドラへ配送する。配送したメッセージ数を返す。
     *
     * @param maxRounds 配送メッセージ数の上限。無限ループ（広送ループ）の検出に使う
     */
    suspend fun drain(maxRounds: Int = MAX_DELIVERIES): Int {
        var delivered = 0
        while (queue.isNotEmpty()) {
            check(delivered < maxRounds) {
                "message queue did not settle within $maxRounds deliveries (broadcast loop?)"
            }
            val message = queue.removeFirst()
            for (handler in handlers) {
                handler(message)
                delivered++
            }
        }
        return delivered
    }

    private companion object {
        /** drain1 回で配送するメッセージ数の上限 */
        private const val MAX_DELIVERIES = 10000
    }
}
