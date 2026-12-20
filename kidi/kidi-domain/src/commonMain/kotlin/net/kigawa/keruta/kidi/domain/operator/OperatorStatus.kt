package net.kigawa.keruta.kidi.domain.operator

/**
 * 事業者の参加状態（kidi-design.md §3 の Operator.status）。
 */
enum class OperatorStatus {
    /** 合意の quorum・leader 判定の対象になる。 */
    ACTIVE,

    /** 一時停止。quorum・leader 判定から外れる。 */
    SUSPENDED,

    /** 失効。復帰しない。 */
    REVOKED,
}
