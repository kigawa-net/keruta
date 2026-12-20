package net.kigawa.keruta.kidi.domain.consensus

/**
 * 分散合意の決定的ルール（kidi-protocols.md §3-2・§3-3）。
 *
 * - leader: active 事業者を辞書順に並べ、`(sequence - 1) % n` 番目
 * - quorum: ⌈2n/3⌉。n = 3f + 1 のとき kidi-protocols §3-2 の `2f + 1` と一致し、
 *   kidi-design §3 の重大変更の閾値（2/3 以上）とも整合する
 *
 * どちらも**事業者単位**で数える（ノード数は寄与しない、kidi-design §3）。
 */
object ConsensusRules {

    /** シーケンス [sequence] の leader。active が空なら null。 */
    fun leader(active: Set<String>, sequence: Long): String? {
        val sorted = active.sorted()
        if (sorted.isEmpty()) return null
        val index = ((sequence - 1) % sorted.size).toInt()
        return sorted[index]
    }

    /** operatorCount 事業者に対する quorum（⌈2n/3⌉）。0 事業者なら 0。 */
    fun quorum(operatorCount: Int): Int {
        if (operatorCount <= 0) return 0
        return (2 * operatorCount + 2) / 3
    }
}
