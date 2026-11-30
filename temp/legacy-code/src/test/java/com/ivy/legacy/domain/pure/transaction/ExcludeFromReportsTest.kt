package com.ivy.legacy.domain.pure.transaction

import arrow.core.Option
import arrow.core.some
import com.ivy.base.legacy.Transaction as LegacyTransaction
import com.ivy.base.model.TransactionType
import com.ivy.data.model.AccountId
import com.ivy.data.model.Expense
import com.ivy.data.model.Income
import com.ivy.data.model.PositiveValue
import com.ivy.data.model.Transaction
import com.ivy.data.model.TransactionId
import com.ivy.data.model.TransactionMetadata
import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.PositiveDouble
import com.ivy.wallet.domain.pure.exchange.ExchangeData
import com.ivy.wallet.domain.pure.transaction.CategoryValueFunctions
import com.ivy.wallet.domain.pure.transaction.WalletValueFunctions
import com.ivy.wallet.domain.pure.transaction.WalletValueFunctionsLegacy
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

class ExcludeFromReportsTest {
    private val accountUuid = UUID.randomUUID()
    private val categoryUuid = UUID.randomUUID()

    // Identity exchange: amounts are already in the base currency
    private val identityExchange: suspend (ExchangeData, BigDecimal) -> Option<BigDecimal> =
        { _, amount -> amount.some() }

    private fun metadata(excluded: Boolean) = TransactionMetadata(
        recurringRuleId = null,
        paidForDateTime = null,
        loanId = null,
        loanRecordId = null,
        excludeFromReports = excluded
    )

    private fun income(amount: Double, excluded: Boolean): Income = Income(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Instant.EPOCH,
        settled = true,
        metadata = metadata(excluded),
        tags = emptyList(),
        value = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR),
        account = AccountId(accountUuid)
    )

    private fun expense(amount: Double, excluded: Boolean): Expense = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Instant.EPOCH,
        settled = true,
        metadata = metadata(excluded),
        tags = emptyList(),
        value = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR),
        account = AccountId(accountUuid)
    )

    private fun legacy(
        type: TransactionType,
        amount: Double,
        excluded: Boolean
    ) = LegacyTransaction(
        accountId = accountUuid,
        type = type,
        amount = amount.toBigDecimal(),
        categoryId = categoryUuid,
        excludeFromReports = excluded
    )

    private fun List<Transaction>.total(fn: (Transaction) -> BigDecimal): Double =
        fold(BigDecimal.ZERO) { acc, trn -> acc + fn(trn) }.toDouble()

    // region account balance vs. account income/expense
    @Test
    fun `excluded transactions still change the account balance`() {
        val trns = listOf(
            income(100.0, excluded = true), // borrowed
            expense(40.0, excluded = true), // lent
            income(10.0, excluded = false)
        )

        val balance = trns.total { AccountValueFunctions.balance(it, accountUuid) }

        balance shouldBe 70.0
    }

    @Test
    fun `excluded transactions are not part of account income and expense`() {
        val trns = listOf(
            income(100.0, excluded = true),
            income(10.0, excluded = false),
            expense(40.0, excluded = true),
            expense(5.0, excluded = false)
        )

        trns.total { AccountValueFunctions.income(it, accountUuid) } shouldBe 10.0
        trns.total { AccountValueFunctions.expense(it, accountUuid) } shouldBe 5.0
    }

    @Test
    fun `balance equals included income minus included expense plus excluded effects`() {
        val trns = listOf(
            income(200.0, excluded = false),
            expense(50.0, excluded = false),
            expense(30.0, excluded = true)
        )

        val income = trns.total { AccountValueFunctions.income(it, accountUuid) }
        val expense = trns.total { AccountValueFunctions.expense(it, accountUuid) }
        val balance = trns.total { AccountValueFunctions.balance(it, accountUuid) }

        income - expense shouldBe 150.0
        balance shouldBe 120.0
    }
    // endregion

    // region wallet totals
    @Test
    fun `wallet income and expense totals skip excluded transactions`() = runTest {
        val arg = WalletValueFunctions.Argument(
            accounts = emptyList(),
            baseCurrency = "EUR",
            exchange = identityExchange
        )
        val trns = listOf(
            income(100.0, excluded = true),
            income(10.0, excluded = false),
            expense(40.0, excluded = true),
            expense(5.0, excluded = false)
        )

        var income = BigDecimal.ZERO
        var expense = BigDecimal.ZERO
        trns.forEach {
            income += WalletValueFunctions.income(it, arg)
            expense += WalletValueFunctions.expense(it, arg)
        }

        income.toDouble() shouldBe 10.0
        expense.toDouble() shouldBe 5.0
    }

    @Test
    fun `legacy wallet income and expense totals skip excluded transactions`() = runTest {
        val arg = WalletValueFunctionsLegacy.Argument(
            accounts = emptyList(),
            baseCurrency = "EUR",
            exchange = identityExchange
        )
        val trns = listOf(
            legacy(TransactionType.INCOME, 100.0, excluded = true),
            legacy(TransactionType.INCOME, 10.0, excluded = false),
            legacy(TransactionType.EXPENSE, 40.0, excluded = true),
            legacy(TransactionType.EXPENSE, 5.0, excluded = false)
        )

        var income = BigDecimal.ZERO
        var expense = BigDecimal.ZERO
        trns.forEach {
            income += WalletValueFunctionsLegacy.income(it, arg)
            expense += WalletValueFunctionsLegacy.expense(it, arg)
        }

        income.toDouble() shouldBe 10.0
        expense.toDouble() shouldBe 5.0
    }
    // endregion

    // region category spending
    @Test
    fun `category income expense and counts skip excluded transactions`() = runTest {
        val arg = CategoryValueFunctions.Argument(
            categoryId = categoryUuid,
            accounts = emptyList(),
            exchangeToBaseCurrency = { _, amount -> amount.some() }
        )
        val trns = listOf(
            legacy(TransactionType.INCOME, 100.0, excluded = true),
            legacy(TransactionType.INCOME, 10.0, excluded = false),
            legacy(TransactionType.EXPENSE, 40.0, excluded = true),
            legacy(TransactionType.EXPENSE, 5.0, excluded = false)
        )

        var income = BigDecimal.ZERO
        var expense = BigDecimal.ZERO
        var expenseCount = BigDecimal.ZERO
        var balance = BigDecimal.ZERO
        trns.forEach {
            income += CategoryValueFunctions.income(it, arg)
            expense += CategoryValueFunctions.expense(it, arg)
            expenseCount += CategoryValueFunctions.expenseCount(it, arg)
            balance += CategoryValueFunctions.balance(it, arg)
        }

        income.toDouble() shouldBe 10.0
        expense.toDouble() shouldBe 5.0
        expenseCount.toDouble() shouldBe 1.0
        balance.toDouble() shouldBe 5.0
    }
    // endregion
}
