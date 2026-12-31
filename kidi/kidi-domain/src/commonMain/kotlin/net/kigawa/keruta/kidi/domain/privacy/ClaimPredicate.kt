package net.kigawa.keruta.kidi.domain.privacy

import kotlinx.serialization.Serializable

/**
 * 述語開示の要求（主張が条件を満たすことの証明要求）。
 *
 * 値を明かさずに条件を満たすことを証明するため、要求には主張名・演算子・
 * 条件の値（しきい値や集合）のみを含める（kidi-privacy.md §5）。
 * ユーザーの属性値そのものは要求に含めない。
 *
 * @param name 対象の主張名
 * @param operator 比較演算子
 * @param values 条件の値。EQUALS は 1 個、IN_SET は 1 個以上、
 *   GREATER_THAN_OR_EQUAL / LESS_THAN_OR_EQUAL は数値 1 個
 */
@Serializable
data class ClaimPredicate(
    val name: String,
    val operator: PredicateOperator,
    val values: List<String> = emptyList(),
)

/**
 * 述語が整形式か（主張名が空でなく、演算子ごとの値の個数・形式が正しい）。
 */
fun ClaimPredicate.isWellFormed(): Boolean {
    if (name.isBlank()) {
        return false
    }
    return when (operator) {
        PredicateOperator.EQUALS -> values.size == 1
        PredicateOperator.IN_SET -> values.isNotEmpty()
        PredicateOperator.GREATER_THAN_OR_EQUAL, PredicateOperator.LESS_THAN_OR_EQUAL ->
            values.size == 1 && values.first().toLongOrNull() != null
    }
}

/**
 * 主張 [claim] が述語を満たすか（端末側の事前判定。値は開示しない）。
 *
 * 述語が整形式でない場合、主張が無い・主張名が一致しない・値が空や
 * 数値でない場合は false を返す。
 */
fun ClaimPredicate.isSatisfiedBy(claim: AttributeClaim?): Boolean {
    if (!isWellFormed()) {
        return false
    }
    if (claim == null || claim.name != name || claim.value.isBlank()) {
        return false
    }
    return when (operator) {
        PredicateOperator.EQUALS -> claim.value == values.first()
        PredicateOperator.IN_SET -> claim.value in values
        PredicateOperator.GREATER_THAN_OR_EQUAL -> {
            val value = claim.value.toLongOrNull() ?: return false
            value >= values.first().toLong()
        }
        PredicateOperator.LESS_THAN_OR_EQUAL -> {
            val value = claim.value.toLongOrNull() ?: return false
            value <= values.first().toLong()
        }
    }
}
