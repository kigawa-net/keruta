package net.kigawa.keruta.kidi.domain.consensus

/**
 * 分散合意の決定的ルール（kidi-protocols.md §3-2・§3-3）。
 *
 * - leader: active 事業者を辞書順に並べ、`(sequence - 1 + view) % n` 番目。
 *   view = 0 では `(sequence - 1) % n` のラウンドロービン。view が進むと次の事業者が leader になる
 * - quorum: ⌈2n/3⌉。n = 3f + 1 のとき kidi-protocols §3-2 の `2f + 1` と一致し、
 *   kidi-design §3 の重大変更の閾値（2/3 以上）とも整合する
 *
 * どちらも**事業者単位**で数える（ノード数は寄与しない、kidi-design §3）。
 */
object ConsensusRules {

    /** view change の timeout（ms）。状態がこの時間進まなければ view change を開始できる。 */
    const val VIEW_CHANGE_TIMEOUT_MS: Long = 30_000L

    /** シーケンス [sequence]・[view] の leader。active が空なら null。 */
    fun leader(active: Set<String>, sequence: Long, view: Long = 0L): String? {
        val sorted = active.sorted()
        if (sorted.isEmpty()) return null
        val index = ((sequence - 1 + view) % sorted.size).toInt()
        return sorted[index]
    }

    /** operatorCount 事業者に対する quorum（⌈2n/3⌉）。0 事業者なら 0。 */
    fun quorum(operatorCount: Int): Int {
        if (operatorCount <= 0) return 0
        return (2 * operatorCount + 2) / 3
    }
}
