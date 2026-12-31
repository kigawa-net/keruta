package net.kigawa.keruta.kidi.domain.privacy

/**
 * 述語開示で使う比較演算子（kidi-privacy.md §5）。
 *
 * 属性の値を明かさずに、主張が条件を満たすことだけを証明するために使う。
 */
enum class PredicateOperator {

    /** 主張の値が指定値と一致する。 */
    EQUALS,

    /** 主張の値が指定した集合のいずれかに含まれる。 */
    IN_SET,

    /** 主張の値（数値）が指定値以上である。 */
    GREATER_THAN_OR_EQUAL,

    /** 主張の値（数値）が指定値以下である。 */
    LESS_THAN_OR_EQUAL,
}
