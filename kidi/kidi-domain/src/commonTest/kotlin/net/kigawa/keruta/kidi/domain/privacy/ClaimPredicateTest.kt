package net.kigawa.keruta.kidi.domain.privacy

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClaimPredicateTest {

    private fun claim(name: String = "birth_year", value: String) = AttributeClaim(name = name, value = value)

    @Test
    fun `EQUALSは一致する値だけを満たす`() {
        val predicate = ClaimPredicate(
            name = "region",
            operator = PredicateOperator.EQUALS,
            values = listOf("jp"),
        )

        assertTrue(predicate.isWellFormed())
        assertTrue(predicate.isSatisfiedBy(claim(name = "region", value = "jp")))
        assertFalse(predicate.isSatisfiedBy(claim(name = "region", value = "us")))
        assertFalse(predicate.isSatisfiedBy(null))
        assertFalse(predicate.isSatisfiedBy(claim(name = "other", value = "jp")))
    }

    @Test
    fun `IN_SETは集合に含まれる値だけを満たす`() {
        val predicate = ClaimPredicate(
            name = "region",
            operator = PredicateOperator.IN_SET,
            values = listOf("jp", "us"),
        )

        assertTrue(predicate.isSatisfiedBy(claim(name = "region", value = "jp")))
        assertTrue(predicate.isSatisfiedBy(claim(name = "region", value = "us")))
        assertFalse(predicate.isSatisfiedBy(claim(name = "region", value = "eu")))
    }

    @Test
    fun `GREATER_THAN_OR_EQUALは数値比較で満たす`() {
        val predicate = ClaimPredicate(
            name = "birth_year",
            operator = PredicateOperator.GREATER_THAN_OR_EQUAL,
            values = listOf("2008"),
        )

        assertTrue(predicate.isSatisfiedBy(claim(value = "2010")))
        assertTrue(predicate.isSatisfiedBy(claim(value = "2008")))
        assertFalse(predicate.isSatisfiedBy(claim(value = "2007")))
        assertFalse(predicate.isSatisfiedBy(claim(value = "twenty")))
    }

    @Test
    fun `LESS_THAN_OR_EQUALは数値比較で満たす`() {
        val predicate = ClaimPredicate(
            name = "age",
            operator = PredicateOperator.LESS_THAN_OR_EQUAL,
            values = listOf("65"),
        )

        assertTrue(predicate.isSatisfiedBy(claim(name = "age", value = "64")))
        assertTrue(predicate.isSatisfiedBy(claim(name = "age", value = "65")))
        assertFalse(predicate.isSatisfiedBy(claim(name = "age", value = "66")))
    }

    @Test
    fun `整形式でない述語は充足判定でもfalseになる`() {
        val malformed = listOf(
            ClaimPredicate(name = " ", operator = PredicateOperator.EQUALS, values = listOf("jp")),
            ClaimPredicate(name = "region", operator = PredicateOperator.EQUALS),
            ClaimPredicate(name = "region", operator = PredicateOperator.EQUALS, values = listOf("jp", "us")),
            ClaimPredicate(name = "region", operator = PredicateOperator.IN_SET),
            ClaimPredicate(
                name = "birth_year",
                operator = PredicateOperator.GREATER_THAN_OR_EQUAL,
                values = listOf("abc"),
            ),
            ClaimPredicate(name = "birth_year", operator = PredicateOperator.LESS_THAN_OR_EQUAL),
        )

        for (predicate in malformed) {
            assertFalse(predicate.isWellFormed(), "predicate must be malformed: $predicate")
            assertFalse(
                predicate.isSatisfiedBy(claim(name = predicate.name, value = "jp")),
                "satisfaction must be false: $predicate",
            )
        }
    }
}
