package com.ivy.transactions

import io.kotest.matchers.shouldBe
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class CategorySpendingTest {
    private fun date(value: String) = LocalDate.parse(value)
    private fun spending(day: String, amount: String) =
        DailyCategorySpending(date(day), BigDecimal(amount))

    @Test
    fun `daily breakdown sums each day and retains zero-spend days`() {
        val buckets = categorySpendingBuckets(
            listOf(
                spending("2026-12-01", "10.25"),
                spending("2026-12-01", "4.75"),
                spending("2026-12-03", "20"),
                spending("2026-12-04", "99"),
            ),
            SpendingGrouping.DAY,
            date("2026-12-01"),
            date("2026-12-03"),
        )

        buckets.map { it.amount.toDouble() } shouldBe listOf(15.0, 0.0, 20.0)
        buckets.map { it.from } shouldBe (1..3).map { date("2026-12-0$it") }
        buckets.all { it.from == it.to } shouldBe true
    }

    @Test
    fun `weekly breakdown uses Monday boundaries and clips partial weeks`() {
        val buckets = categorySpendingBuckets(
            listOf(spending("2026-12-06", "10"), spending("2026-12-07", "20")),
            SpendingGrouping.WEEK,
            date("2026-12-03"),
            date("2026-12-09"),
        )

        buckets shouldBe listOf(
            SpendingBucket(date("2026-12-03"), date("2026-12-06"), BigDecimal("10")),
            SpendingBucket(date("2026-12-07"), date("2026-12-09"), BigDecimal("20")),
        )
    }

    @Test
    fun `monthly breakdown handles leap days and empty months without duplicating totals`() {
        val entries = listOf(
            spending("2024-02-29", "12"),
            spending("2024-04-01", "18"),
            spending("2024-04-06", "100"),
        )
        val from = date("2024-02-20")
        val to = date("2024-04-05")
        val monthly = categorySpendingBuckets(entries, SpendingGrouping.MONTH, from, to)

        monthly.map { it.amount.toDouble() } shouldBe listOf(12.0, 0.0, 18.0)
        monthly.first().from shouldBe from
        monthly.first().to shouldBe date("2024-02-29")
        monthly.last().to shouldBe to
        SpendingGrouping.entries.forEach { grouping ->
            categorySpendingBuckets(entries, grouping, from, to)
                .sumOf { it.amount.toDouble() } shouldBe 30.0
        }
    }
}
