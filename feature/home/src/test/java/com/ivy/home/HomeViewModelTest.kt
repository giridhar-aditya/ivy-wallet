package com.ivy.home

import com.ivy.base.legacy.Transaction
import com.ivy.base.legacy.stringRes
import com.ivy.legacy.IvyWalletCtx
import com.ivy.legacy.data.model.FromToTimeRange
import com.ivy.legacy.data.model.TimePeriod
import com.ivy.piechart.CategoryAmount
import com.ivy.piechart.action.PieChartAct
import com.ivy.wallet.domain.deprecated.logic.PlannedPaymentsLogic
import com.ivy.wallet.domain.action.settings.SettingsAct
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.Before
import org.junit.After

class HomeViewModelTest {
    private val plannedPaymentsLogic = mockk<PlannedPaymentsLogic>()
    private val pieChartAct = mockk<PieChartAct>()
    private val settingsAct = mockk<SettingsAct>()
    private val range = FromToTimeRange(null, null)
    private val viewModel by lazy { HomeViewModel(
        ivyContext = mockk<IvyWalletCtx> {
            every { selectedPeriod } returns TimePeriod()
        },
        nav = mockk(),
        plannedPaymentsLogic = plannedPaymentsLogic,
        monthlyBillsLogic = mockk(),
        customerJourneyLogic = mockk(),
        historyWithDateDivsAct = mockk(),
        calcIncomeExpenseAct = mockk(),
        calcWalletBalanceAct = mockk(),
        settingsAct = settingsAct,
        accountsAct = mockk(),
        categoryRepository = mockk(),
        calcBufferDiffAct = mockk(),
        upcomingAct = mockk(),
        overdueAct = mockk(),
        hasTrnsAct = mockk(),
        startDayOfMonthAct = mockk(),
        shouldHideBalanceAct = mockk(),
        shouldHideIncomeAct = mockk(),
        updateSettingsAct = mockk(),
        updateAccCacheAct = mockk(),
        updateCategoriesCacheAct = mockk(),
        transactionMapper = mockk(),
        timeProvider = mockk(),
        timeConverter = mockk(),
        features = mockk(),
        pieChartAct = pieChartAct,
    ) }

    @Before
    fun setupStrings() {
        mockkStatic(::stringRes)
        every { stringRes(any()) } returns ""
    }

    @After
    fun cleanupStrings() {
        unmockkStatic(::stringRes)
    }

    @Test
    fun `reloading Home executes data loading and propagates failures`() = runTest {
        val failure = IllegalStateException("Settings unavailable")
        coEvery { settingsAct(Unit) } throws failure

        shouldThrow<IllegalStateException> {
            viewModel.reload(TimePeriod())
        } shouldBe failure

        coVerify(exactly = 1) { settingsAct(Unit) }
    }

    @Test
    fun `no planned payments does not double actual category expenses`() = runTest {
        coEvery { plannedPaymentsLogic.dueTransactionsFor(range) } returns emptyList()
        coEvery { pieChartAct(any()) } returns PieChartAct.Output(
            totalAmount = 100.0,
            categoryAmounts = persistentListOf(CategoryAmount(null, 100.0)),
        )

        viewModel.loadExpenseByCategory("INR", range).single().amount shouldBe 100.0

        coVerify(exactly = 1) { pieChartAct(any()) }
    }

    @Test
    fun `planned expenses are added once to their category`() = runTest {
        val planned = persistentListOf(mockk<Transaction>())
        coEvery { plannedPaymentsLogic.dueTransactionsFor(range) } returns planned
        coEvery { pieChartAct(match { it.existingTransactions.isEmpty() }) } returns
            PieChartAct.Output(100.0, persistentListOf(CategoryAmount(null, 100.0)))
        coEvery { pieChartAct(match { it.existingTransactions == planned }) } returns
            PieChartAct.Output(25.0, persistentListOf(CategoryAmount(null, 25.0)))

        viewModel.loadExpenseByCategory("INR", range).single().amount shouldBe 125.0

        coVerify(exactly = 2) { pieChartAct(any()) }
    }

    @Test
    fun `a planned payment shows under its own name and amount next to normal spending`() = runTest {
        fun named(name: String) = com.ivy.data.model.Category(
            id = com.ivy.data.model.CategoryId(java.util.UUID.randomUUID()),
            name = com.ivy.data.model.primitive.NotBlankTrimmedString.unsafe(name),
            color = com.ivy.data.model.primitive.ColorInt(0),
            icon = null,
            orderNum = 0.0,
        )
        val food = named("Food & Drinks")
        val netflix = named("Netflix")
        val planned = persistentListOf(mockk<Transaction>())
        coEvery { plannedPaymentsLogic.dueTransactionsFor(range) } returns planned
        coEvery { pieChartAct(match { it.existingTransactions.isEmpty() }) } returns
            PieChartAct.Output(450.0, persistentListOf(CategoryAmount(food, 450.0)))
        coEvery { pieChartAct(match { it.existingTransactions == planned }) } returns
            PieChartAct.Output(499.0, persistentListOf(CategoryAmount(netflix, 499.0)))

        val rows = viewModel.loadExpenseByCategory("INR", range)

        rows.map { it.category?.name?.value to it.amount } shouldBe
            listOf("Netflix" to 499.0, "Food & Drinks" to 450.0)

        // once paid, the payment is an ordinary expense and nothing is pending any more
        coEvery { plannedPaymentsLogic.dueTransactionsFor(range) } returns emptyList()
        coEvery { pieChartAct(any()) } returns PieChartAct.Output(
            949.0,
            persistentListOf(CategoryAmount(netflix, 499.0), CategoryAmount(food, 450.0)),
        )

        viewModel.loadExpenseByCategory("INR", range).sumOf { it.amount } shouldBe 949.0
    }
}
