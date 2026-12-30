package com.ivy.transactions

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.ivy.base.legacy.Theme
import com.ivy.legacy.IvyWalletPreview
import com.ivy.ui.testing.PaparazziScreenshotTest
import com.ivy.ui.testing.PaparazziTheme
import com.ivy.wallet.ui.theme.Green
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(TestParameterInjector::class)
class TransactionsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot Transactions Screen`() {
        snapshot(theme) {
            TransactionsUiTest(theme == PaparazziTheme.Dark)
        }
    }

    @Test
    fun `snapshot category spending breakdown`() {
        snapshot(theme) {
            IvyWalletPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                CategorySpendingReport(
                    buckets = categorySpendingBuckets(
                        listOf(
                            DailyCategorySpending(LocalDate.of(2026, 12, 1), BigDecimal("125.50")),
                            DailyCategorySpending(LocalDate.of(2026, 12, 3), BigDecimal("250")),
                        ),
                        grouping = SpendingGrouping.DAY,
                        from = LocalDate.of(2026, 12, 1),
                        to = LocalDate.of(2026, 12, 3),
                    ),
                    grouping = SpendingGrouping.DAY,
                    onGroupingChange = {},
                    currency = "INR",
                    color = Green,
                )
            }
        }
    }
}