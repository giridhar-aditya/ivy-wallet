package com.ivy.transactions

import androidx.compose.runtime.Immutable
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class SpendingGrouping { DAY, WEEK, MONTH }

@Immutable
data class DailyCategorySpending(val date: LocalDate, val amount: BigDecimal)

@Immutable
data class SpendingBucket(
    val from: LocalDate,
    val to: LocalDate,
    val amount: BigDecimal,
)

internal fun categorySpendingBuckets(
    spending: List<DailyCategorySpending>,
    grouping: SpendingGrouping,
    from: LocalDate,
    to: LocalDate,
): List<SpendingBucket> {
    require(!from.isAfter(to)) { "Spending range must start before it ends" }
    fun LocalDate.bucketStart(): LocalDate = when (grouping) {
        SpendingGrouping.DAY -> this
        SpendingGrouping.WEEK -> with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        SpendingGrouping.MONTH -> withDayOfMonth(1)
    }
    fun LocalDate.nextBucket(): LocalDate = when (grouping) {
        SpendingGrouping.DAY -> plusDays(1)
        SpendingGrouping.WEEK -> plusWeeks(1)
        SpendingGrouping.MONTH -> plusMonths(1)
    }

    val totals = spending.filter { it.date >= from && it.date <= to }
        .groupBy { it.date.bucketStart() }
        .mapValues { (_, entries) -> entries.fold(BigDecimal.ZERO) { total, entry -> total + entry.amount } }
    return buildList {
        var start = from.bucketStart()
        while (start <= to) {
            val next = start.nextBucket()
            add(
                SpendingBucket(
                    from = maxOf(from, start),
                    to = minOf(to, next.minusDays(1)),
                    amount = totals[start] ?: BigDecimal.ZERO,
                )
            )
            start = next
        }
    }
}
