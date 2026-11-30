package com.ivy.wallet.domain.deprecated.logic

import androidx.compose.runtime.Immutable
import com.ivy.base.model.TransactionType
import com.ivy.base.time.TimeConverter
import com.ivy.base.time.TimeProvider
import com.ivy.data.db.dao.read.AccountDao
import com.ivy.data.db.dao.read.PlannedPaymentRuleDao
import com.ivy.data.db.dao.read.SettingsDao
import com.ivy.data.db.dao.read.TransactionDao
import com.ivy.data.db.dao.write.WritePlannedPaymentRuleDao
import com.ivy.data.db.entity.TransactionEntity
import com.ivy.data.repository.TransactionRepository
import com.ivy.data.repository.mapper.TransactionMapper
import com.ivy.legacy.datamodel.PlannedPaymentRule
import com.ivy.legacy.datamodel.temp.toDomain
import com.ivy.legacy.datamodel.temp.toLegacyDomain
import com.ivy.legacy.utils.ioThread
import com.ivy.wallet.domain.deprecated.logic.currency.ExchangeRatesLogic
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject

@Immutable
data class MonthlyBill(
    val ruleId: UUID,
    val title: String,
    val amount: Double,
    val currency: String,
    val type: TransactionType,
    val accountName: String,
    val isAutopay: Boolean,
    val paid: Boolean,
    val dayOfMonth: Int
)

@Immutable
data class MonthlyBills(
    val bills: List<MonthlyBill>,
    /** Total of the unpaid expenses, in the base currency */
    val remainingAmount: Double,
    val baseCurrency: String
) {
    companion object {
        val Empty = MonthlyBills(bills = emptyList(), remainingAmount = 0.0, baseCurrency = "")
    }
}

/**
 * Monthly bills & EMIs checklist. A recurring rule is settled "for a month" (`lastPaidMonth`),
 * independently of the exact day it was paid on.
 */
class MonthlyBillsLogic @Inject constructor(
    private val plannedPaymentRuleDao: PlannedPaymentRuleDao,
    private val plannedPaymentRuleWriter: WritePlannedPaymentRuleDao,
    private val transactionDao: TransactionDao,
    private val transactionRepository: TransactionRepository,
    private val transactionMapper: TransactionMapper,
    private val accountDao: AccountDao,
    private val settingsDao: SettingsDao,
    private val exchangeRatesLogic: ExchangeRatesLogic,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
) {
    suspend fun load(): MonthlyBills = ioThread {
        val month = currentMonth()
        val accounts = accountDao.findAll().map { it.toLegacyDomain() }
        val baseCurrency = settingsDao.findFirst().currency

        var remaining = 0.0
        val bills = recurringRules().mapNotNull { rule ->
            val instances = instancesOf(rule, month)
            val paid = instances.isPaid(rule, month)
            val scheduledDate = instances.scheduledDate()
                ?: return@mapNotNull null // nothing scheduled for this month

            if (!paid && rule.type == TransactionType.EXPENSE) {
                remaining += exchangeRatesLogic.amountBaseCurrency(
                    plannedPayment = rule,
                    baseCurrency = baseCurrency,
                    accounts = accounts
                )
            }

            val account = accounts.find { it.id == rule.accountId }
            MonthlyBill(
                ruleId = rule.id,
                title = rule.title.orEmpty(),
                amount = rule.amount,
                currency = account?.currency ?: baseCurrency,
                type = rule.type,
                accountName = account?.name.orEmpty(),
                isAutopay = rule.isAutopay,
                paid = paid,
                dayOfMonth = scheduledDate.dayOfMonth
            )
        }.sortedBy { it.dayOfMonth }

        MonthlyBills(
            bills = bills,
            remainingAmount = remaining,
            baseCurrency = baseCurrency
        )
    }

    /** Logs this month's transaction with the actual current date/time. */
    suspend fun markPaid(ruleId: UUID) = ioThread {
        val rule = plannedPaymentRuleDao.findById(ruleId)?.toLegacyDomain() ?: return@ioThread
        if (rule.oneTime) return@ioThread

        val month = currentMonth()
        val instances = instancesOf(rule, month)
        if (instances.isPaid(rule, month)) return@ioThread

        instances.unsettled.firstOrNull()?.let { settle(it, paidAt = timeProvider.utcNow()) }
        saveLastPaidMonth(rule, month)
    }

    /**
     * Autopay rules are logged on their scheduled date once it has been reached.
     * Only the current month is handled so enabling autopay never back-fills old overdue bills.
     */
    suspend fun runAutopay() = ioThread {
        val month = currentMonth()
        val today = timeProvider.localDateNow()

        recurringRules().filter { it.isAutopay && it.lastPaidMonth != month.toString() }
            .forEach { rule ->
                val instances = instancesOf(rule, month)
                if (instances.isPaid(rule, month)) return@forEach

                val due = instances.unsettled.filter { !it.dueDate!!.localDate().isAfter(today) }
                if (due.isEmpty()) return@forEach

                due.forEach { settle(it, paidAt = it.dueDate!!) }
                saveLastPaidMonth(rule, month)
            }
    }

    private class MonthInstances(
        val unsettled: List<TransactionEntity>,
        val settled: List<TransactionEntity>
    )

    private fun MonthInstances.isPaid(rule: PlannedPaymentRule, month: YearMonth): Boolean =
        rule.lastPaidMonth == month.toString() || settled.isNotEmpty()

    private fun MonthInstances.scheduledDate(): LocalDate? {
        val instant = unsettled.firstOrNull()?.dueDate
            ?: settled.firstOrNull()?.let { it.paidForDateTime ?: it.dateTime }
        return instant?.localDate()
    }

    private suspend fun instancesOf(rule: PlannedPaymentRule, month: YearMonth): MonthInstances {
        val all = transactionDao.findAllByRecurringRuleId(rule.id)
        return MonthInstances(
            unsettled = all
                .filter { it.dateTime == null && it.dueDate?.inMonth(month) == true }
                .sortedBy { it.dueDate },
            settled = all
                .filter { trn ->
                    val forDate = trn.paidForDateTime ?: trn.dateTime
                    trn.dateTime != null && forDate?.inMonth(month) == true
                }
                .sortedBy { it.paidForDateTime ?: it.dateTime }
        )
    }

    private suspend fun recurringRules(): List<PlannedPaymentRule> =
        plannedPaymentRuleDao.findAllByOneTime(oneTime = false).map { it.toLegacyDomain() }

    private suspend fun settle(entity: TransactionEntity, paidAt: Instant) {
        val paid = entity.toLegacyDomain().copy(
            paidFor = entity.dueDate,
            dueDate = null,
            dateTime = paidAt,
            isSynced = false
        )
        paid.toDomain(transactionMapper)?.let { transactionRepository.save(it) }
    }

    private suspend fun saveLastPaidMonth(rule: PlannedPaymentRule, month: YearMonth) {
        plannedPaymentRuleWriter.save(
            rule.copy(lastPaidMonth = month.toString(), isSynced = false).toEntity()
        )
    }

    private fun currentMonth(): YearMonth = YearMonth.from(timeProvider.localDateNow())

    private fun Instant.localDate(): LocalDate = with(timeConverter) { toLocalDate() }

    private fun Instant.inMonth(month: YearMonth): Boolean = YearMonth.from(localDate()) == month
}
