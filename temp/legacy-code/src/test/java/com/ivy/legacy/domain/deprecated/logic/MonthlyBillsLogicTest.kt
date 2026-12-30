package com.ivy.legacy.domain.deprecated.logic

import com.ivy.base.model.TransactionType
import com.ivy.base.time.TimeConverter
import com.ivy.base.time.TimeProvider
import com.ivy.data.db.dao.read.AccountDao
import com.ivy.data.db.dao.read.PlannedPaymentRuleDao
import com.ivy.data.db.dao.read.SettingsDao
import com.ivy.data.db.dao.read.TransactionDao
import com.ivy.data.db.dao.write.WritePlannedPaymentRuleDao
import com.ivy.data.db.entity.PlannedPaymentRuleEntity
import com.ivy.data.db.entity.SettingsEntity
import com.ivy.data.db.entity.TransactionEntity
import com.ivy.data.model.Account
import com.ivy.data.model.AccountId
import com.ivy.data.model.IntervalType
import com.ivy.data.model.Transaction
import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.ColorInt
import com.ivy.data.model.primitive.NotBlankTrimmedString
import com.ivy.data.repository.AccountRepository
import com.ivy.data.repository.TransactionRepository
import com.ivy.data.repository.mapper.TransactionMapper
import com.ivy.legacy.datamodel.PlannedPaymentRule
import com.ivy.wallet.domain.deprecated.logic.MonthlyBillsLogic
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

class MonthlyBillsLogicTest {
    private val today = LocalDate.of(2027, 1, 15)
    private val now = Instant.parse("2027-01-15T10:30:00Z")
    private val accountUuid = UUID.randomUUID()

    private val savedTransactions = mutableListOf<Transaction>()
    private val savedRules = mutableListOf<PlannedPaymentRuleEntity>()
    private val rules = mutableListOf<PlannedPaymentRuleEntity>()
    private val transactionsByRule = mutableMapOf<UUID, List<TransactionEntity>>()

    private lateinit var logic: MonthlyBillsLogic
    private lateinit var exchangeRatesLogic: com.ivy.wallet.domain.deprecated.logic.currency.ExchangeRatesLogic

    private val utcConverter = object : TimeConverter {
        override fun Instant.toLocalDateTime(): LocalDateTime =
            LocalDateTime.ofInstant(this, ZoneOffset.UTC)

        override fun Instant.toLocalDate(): LocalDate = toLocalDateTime().toLocalDate()
        override fun Instant.toLocalTime() = toLocalDateTime().toLocalTime()
        override fun LocalDateTime.toUTC(): Instant = toInstant(ZoneOffset.UTC)
    }

    @Before
    fun setup() {
        val ruleDao = mockk<PlannedPaymentRuleDao>()
        coEvery { ruleDao.findAllByOneTime(false) } answers { rules.filter { !it.oneTime } }
        coEvery { ruleDao.findById(any()) } answers { rules.find { it.id == firstArg() } }

        val ruleWriter = mockk<WritePlannedPaymentRuleDao>()
        coEvery { ruleWriter.save(any()) } coAnswers {
            savedRules.add(firstArg())
            Unit
        }

        val transactionDao = mockk<TransactionDao>()
        coEvery { transactionDao.findAllByRecurringRuleId(any()) } answers {
            transactionsByRule[firstArg()].orEmpty()
        }
        coEvery { transactionDao.findAllDueToBetween(any(), any()) } answers {
            transactionsByRule.values.flatten().filter {
                it.dueDate != null && it.dueDate!! >= firstArg() && it.dueDate!! <= secondArg()
            }
        }

        val accountRepository = mockk<AccountRepository>()
        coEvery { accountRepository.findById(AccountId(accountUuid)) } returns Account(
            id = AccountId(accountUuid),
            name = NotBlankTrimmedString.unsafe("HDFC"),
            asset = AssetCode.unsafe("INR"),
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            orderNum = 0.0
        )
        val transactionRepository = mockk<TransactionRepository>()
        coEvery { transactionRepository.save(any()) } coAnswers {
            savedTransactions.add(firstArg())
            Unit
        }

        val accountDao = mockk<AccountDao>()
        coEvery { accountDao.findAll() } returns emptyList()
        val settings = mockk<SettingsEntity>()
        every { settings.currency } returns "INR"
        val settingsDao = mockk<SettingsDao>()
        coEvery { settingsDao.findFirst() } returns settings

        exchangeRatesLogic = mockk()
        coEvery {
            exchangeRatesLogic.amountBaseCurrency(
                plannedPayment = any<PlannedPaymentRule>(),
                baseCurrency = any(),
                accounts = any()
            )
        } answers { firstArg<PlannedPaymentRule>().amount }
        coEvery {
            exchangeRatesLogic.amountBaseCurrency(
                transaction = any<com.ivy.base.legacy.Transaction>(),
                baseCurrency = any(),
                accounts = any()
            )
        } answers { firstArg<com.ivy.base.legacy.Transaction>().amount.toDouble() }

        val timeProvider = mockk<TimeProvider>()
        every { timeProvider.localDateNow() } returns today
        every { timeProvider.utcNow() } returns now

        logic = MonthlyBillsLogic(
            plannedPaymentRuleDao = ruleDao,
            plannedPaymentRuleWriter = ruleWriter,
            transactionDao = transactionDao,
            transactionRepository = transactionRepository,
            transactionMapper = TransactionMapper(accountRepository),
            accountDao = accountDao,
            settingsDao = settingsDao,
            exchangeRatesLogic = exchangeRatesLogic,
            timeProvider = timeProvider,
            timeConverter = utcConverter
        )
    }

    private fun date(day: String): Instant = Instant.parse("${day}T08:00:00Z")

    private fun rule(
        autopay: Boolean = false,
        lastPaidMonth: String? = null,
        amount: Double = 1000.0,
        title: String = "EMI"
    ): PlannedPaymentRuleEntity = PlannedPaymentRuleEntity(
        startDate = date("2026-01-05"),
        intervalN = 1,
        intervalType = IntervalType.MONTH,
        oneTime = false,
        type = TransactionType.EXPENSE,
        accountId = accountUuid,
        amount = amount,
        title = title,
        isAutopay = autopay,
        lastPaidMonth = lastPaidMonth
    ).also { rules.add(it) }

    private fun instance(rule: PlannedPaymentRuleEntity, due: String) = TransactionEntity(
        accountId = accountUuid,
        type = TransactionType.EXPENSE,
        amount = rule.amount,
        title = rule.title,
        dueDate = date(due),
        dateTime = null,
        recurringRuleId = rule.id
    )

    private fun instances(rule: PlannedPaymentRuleEntity, vararg dues: String) {
        transactionsByRule[rule.id] = dues.map { instance(rule, it) }
    }

    // region Paid
    @Test
    fun `paid settles this month's instance with the current timestamp and sets lastPaidMonth`() = runTest {
        val rule = rule()
        instances(rule, "2027-01-05", "2027-02-05")

        logic.markPaid(rule.id)

        savedTransactions.size shouldBe 1
        val paid = savedTransactions.single()
        paid.settled shouldBe true
        paid.time shouldBe now
        paid.metadata.paidForDateTime shouldBe date("2027-01-05")
        savedRules.single().lastPaidMonth shouldBe "2027-01"
    }

    @Test
    fun `paid does nothing when the month is already settled`() = runTest {
        val rule = rule(lastPaidMonth = "2027-01")
        instances(rule, "2027-01-05")

        logic.markPaid(rule.id)

        savedTransactions.size shouldBe 0
        savedRules.size shouldBe 0
    }

    @Test
    fun `paid works regardless of the day of the month it is tapped on`() = runTest {
        // scheduled for the 25th, still in the future: the user pays early
        val rule = rule()
        instances(rule, "2027-01-25")

        logic.markPaid(rule.id)

        savedTransactions.single().time shouldBe now
        savedRules.single().lastPaidMonth shouldBe "2027-01"
    }
    // endregion

    // region Autopay
    @Test
    fun `autopay logs an instance due before today on its scheduled date`() = runTest {
        val rule = rule(autopay = true)
        instances(rule, "2027-01-10")

        logic.runAutopay()

        val paid = savedTransactions.single()
        paid.time shouldBe date("2027-01-10")
        paid.settled shouldBe true
        savedRules.single().lastPaidMonth shouldBe "2027-01"
    }

    @Test
    fun `autopay triggers on the scheduled day itself`() = runTest {
        val rule = rule(autopay = true)
        instances(rule, "2027-01-15")

        logic.runAutopay()

        savedTransactions.size shouldBe 1
    }

    @Test
    fun `autopay waits for instances scheduled after today`() = runTest {
        val rule = rule(autopay = true)
        instances(rule, "2027-01-20")

        logic.runAutopay()

        savedTransactions.size shouldBe 0
        savedRules.size shouldBe 0
    }

    @Test
    fun `autopay never back-fills previous months`() = runTest {
        val rule = rule(autopay = true)
        instances(rule, "2026-11-05", "2026-12-05", "2027-01-10")

        logic.runAutopay()

        savedTransactions.size shouldBe 1
        savedTransactions.single().time shouldBe date("2027-01-10")
    }

    @Test
    fun `autopay ignores rules without autopay and rules already paid this month`() = runTest {
        val manual = rule(autopay = false)
        instances(manual, "2027-01-05")
        val alreadyPaid = rule(autopay = true, lastPaidMonth = "2027-01")
        instances(alreadyPaid, "2027-01-05")

        logic.runAutopay()

        savedTransactions.size shouldBe 0
        savedRules.size shouldBe 0
    }
    // endregion

    // region Checklist
    @Test
    fun `checklist lists this month's bills and sums only unpaid expenses`() = runTest {
        val unpaid = rule(amount = 1000.0, title = "Rent")
        instances(unpaid, "2027-01-05")
        val paid = rule(amount = 400.0, lastPaidMonth = "2027-01", title = "Wifi")
        instances(paid, "2027-01-08")
        val notThisMonth = rule(title = "Insurance")
        instances(notThisMonth, "2027-03-01")

        val bills = logic.load()

        bills.bills.map { it.title } shouldBe listOf("Rent", "Wifi")
        bills.bills.map { it.paid } shouldBe listOf(false, true)
        bills.remainingAmount shouldBe 1000.0
    }
    // endregion

    // region Deleting a paid planned payment
    private fun paidLegacy(
        rule: PlannedPaymentRuleEntity?,
        dueDate: String,
        ruleId: UUID? = rule?.id
    ) = com.ivy.base.legacy.Transaction(
        accountId = accountUuid,
        type = TransactionType.EXPENSE,
        amount = (rule?.amount ?: 750.0).toBigDecimal(),
        title = rule?.title ?: "Rent",
        dateTime = date("2027-01-12"),
        paidFor = date(dueDate),
        recurringRuleId = ruleId
    )

    @Test
    fun `deleting a paid recurring payment makes it pending again and reopens the month`() = runTest {
        val rule = rule(lastPaidMonth = "2027-01")
        instances(rule)

        logic.restorePendingPayment(paidLegacy(rule, "2027-01-05"))

        val pending = savedTransactions.single()
        pending.settled shouldBe false
        pending.time shouldBe date("2027-01-05")
        pending.metadata.recurringRuleId shouldBe rule.id
        savedRules.single().lastPaidMonth shouldBe null
    }

    @Test
    fun `deleting a paid one-time payment brings back its rule and a pending instance`() = runTest {
        val ruleId = UUID.randomUUID()

        logic.restorePendingPayment(paidLegacy(rule = null, dueDate = "2027-01-20", ruleId = ruleId))

        savedRules.single().let {
            it.id shouldBe ruleId
            it.oneTime shouldBe true
            it.amount shouldBe 750.0
        }
        savedTransactions.single().settled shouldBe false
    }

    @Test
    fun `deleting something that was never a paid planned payment changes nothing`() = runTest {
        val rule = rule()
        instances(rule)

        logic.restorePendingPayment(paidLegacy(rule, "2027-01-05").copy(paidFor = null))
        logic.restorePendingPayment(paidLegacy(rule, "2027-01-05").copy(recurringRuleId = null))
        logic.restorePendingPayment(paidLegacy(rule, "2027-01-05").copy(dateTime = null))

        savedTransactions.size shouldBe 0
        savedRules.size shouldBe 0
    }

    @Test
    fun `restoring does not duplicate an instance that is already pending`() = runTest {
        val rule = rule()
        instances(rule, "2027-01-05")

        logic.restorePendingPayment(paidLegacy(rule, "2027-01-05"))

        savedTransactions.size shouldBe 0
    }
    // endregion
}
