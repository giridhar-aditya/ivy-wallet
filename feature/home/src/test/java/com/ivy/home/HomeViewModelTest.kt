package com.ivy.home

import androidx.lifecycle.viewModelScope
import com.ivy.base.legacy.Theme
import com.ivy.base.legacy.Transaction
import com.ivy.base.legacy.stringRes
import com.ivy.base.model.TransactionType
import com.ivy.data.DataObserver
import com.ivy.data.DataWriteEvent
import com.ivy.data.DeleteOperation
import com.ivy.data.model.Category
import com.ivy.data.model.CategoryId
import com.ivy.data.model.primitive.ColorInt
import com.ivy.data.model.primitive.NotBlankTrimmedString
import com.ivy.data.repository.CategoryRepository
import com.ivy.legacy.IvyWalletCtx
import com.ivy.legacy.data.model.FromToTimeRange
import com.ivy.legacy.data.model.TimePeriod
import com.ivy.legacy.datamodel.Settings
import com.ivy.piechart.CategoryAmount
import com.ivy.piechart.action.PieChartAct
import com.ivy.wallet.domain.deprecated.logic.PlannedPaymentsLogic
import com.ivy.wallet.domain.action.settings.SettingsAct
import com.ivy.wallet.domain.action.account.AccountsAct
import com.ivy.wallet.domain.action.settings.CalcBufferDiffAct
import com.ivy.wallet.domain.action.transaction.HistoryWithDateDivsAct
import com.ivy.wallet.domain.action.viewmodel.home.OverdueAct
import com.ivy.wallet.domain.action.viewmodel.home.ShouldHideBalanceAct
import com.ivy.legacy.domain.action.viewmodel.home.ShouldHideIncomeAct
import com.ivy.wallet.domain.action.viewmodel.home.UpcomingAct
import com.ivy.wallet.domain.action.viewmodel.home.UpdateAccCacheAct
import com.ivy.wallet.domain.action.viewmodel.home.UpdateCategoriesCacheAct
import com.ivy.wallet.domain.action.wallet.CalcIncomeExpenseAct
import com.ivy.wallet.domain.action.wallet.CalcWalletBalanceAct
import com.ivy.wallet.domain.pure.data.IncomeExpensePair
import com.ivy.home.customerjourney.CustomerJourneyCardsProvider
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifySequence
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.Before
import org.junit.After
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val plannedPaymentsLogic = mockk<PlannedPaymentsLogic>()
    private val pieChartAct = mockk<PieChartAct>()
    private val settingsAct = mockk<SettingsAct>()
    private val dataObserver = DataObserver()
    private val categoryRepository = mockk<CategoryRepository>()
    private val customerJourneyLogic = mockk<CustomerJourneyCardsProvider>()
    private val historyWithDateDivsAct = mockk<HistoryWithDateDivsAct>()
    private val calcIncomeExpenseAct = mockk<CalcIncomeExpenseAct>()
    private val calcWalletBalanceAct = mockk<CalcWalletBalanceAct>()
    private val accountsAct = mockk<AccountsAct>()
    private val calcBufferDiffAct = mockk<CalcBufferDiffAct>()
    private val upcomingAct = mockk<UpcomingAct>()
    private val overdueAct = mockk<OverdueAct>()
    private val shouldHideBalanceAct = mockk<ShouldHideBalanceAct>()
    private val shouldHideIncomeAct = mockk<ShouldHideIncomeAct>()
    private val updateAccCacheAct = mockk<UpdateAccCacheAct>()
    private val updateCategoriesCacheAct = mockk<UpdateCategoriesCacheAct>()
    private val range = FromToTimeRange(null, null)
    private val selectedPeriod = TimePeriod(
        fromToRange = FromToTimeRange(
            Instant.parse("2026-12-01T00:00:00Z"),
            Instant.parse("2026-12-31T23:59:59Z"),
        )
    )
    private val viewModel by lazy { HomeViewModel(
        ivyContext = mockk<IvyWalletCtx>(relaxed = true) {
            every { selectedPeriod } returns this@HomeViewModelTest.selectedPeriod
        },
        nav = mockk(),
        plannedPaymentsLogic = plannedPaymentsLogic,
        monthlyBillsLogic = mockk(),
        customerJourneyLogic = customerJourneyLogic,
        historyWithDateDivsAct = historyWithDateDivsAct,
        calcIncomeExpenseAct = calcIncomeExpenseAct,
        calcWalletBalanceAct = calcWalletBalanceAct,
        settingsAct = settingsAct,
        accountsAct = accountsAct,
        categoryRepository = categoryRepository,
        calcBufferDiffAct = calcBufferDiffAct,
        upcomingAct = upcomingAct,
        overdueAct = overdueAct,
        hasTrnsAct = mockk(),
        startDayOfMonthAct = mockk(),
        shouldHideBalanceAct = shouldHideBalanceAct,
        shouldHideIncomeAct = shouldHideIncomeAct,
        updateSettingsAct = mockk(),
        updateAccCacheAct = updateAccCacheAct,
        updateCategoriesCacheAct = updateCategoriesCacheAct,
        transactionMapper = mockk(),
        timeProvider = mockk(),
        timeConverter = mockk(),
        features = mockk(),
        pieChartAct = pieChartAct,
        dataObserver = dataObserver,
    ) }

    @Before
    fun setupStrings() {
        Dispatchers.setMain(StandardTestDispatcher())
        mockkStatic(::stringRes)
        every { stringRes(any()) } returns ""
    }

    @After
    fun cleanupStrings() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
        unmockkStatic(::stringRes)
    }

    @Test
    fun `category saves and deletes refresh Home without restarting the screen`() = runTest {
        val completedReloads = Channel<Unit>(Channel.UNLIMITED)
        val category = Category(
            id = CategoryId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("New category"),
            color = ColorInt(0),
            icon = null,
            orderNum = 1.0,
        )
        coEvery { settingsAct(Unit) } returns Settings(Theme.AUTO, "INR", BigDecimal.ZERO, "")
        coEvery { shouldHideBalanceAct(Unit) } returns false
        coEvery { shouldHideIncomeAct(Unit) } returns false
        coEvery { accountsAct(Unit) } returns persistentListOf()
        coEvery { updateAccCacheAct(any()) } returns emptyList()
        coEvery { categoryRepository.findAll() } returnsMany listOf(
            emptyList(), listOf(category), emptyList()
        )
        coEvery { updateCategoriesCacheAct(any()) } answers { firstArg() }
        coEvery { calcIncomeExpenseAct(any()) } returns IncomeExpensePair.zero()
        coEvery { calcWalletBalanceAct(any()) } returns BigDecimal.ZERO
        coEvery { pieChartAct(any()) } returns PieChartAct.Output(0.0, persistentListOf())
        coEvery { plannedPaymentsLogic.dueTransactionsFor(any()) } returns emptyList()
        coEvery { calcBufferDiffAct(any()) } returns BigDecimal.ZERO
        coEvery { historyWithDateDivsAct(any()) } returns persistentListOf()
        coEvery { upcomingAct(any()) } returns UpcomingAct.Output(IncomeExpensePair.zero(), emptyList())
        coEvery { overdueAct(any()) } returns OverdueAct.Output(IncomeExpensePair.zero(), emptyList())
        coEvery { customerJourneyLogic.loadCards() } coAnswers {
            completedReloads.send(Unit)
            emptyList()
        }

        viewModel.reload(selectedPeriod)
        completedReloads.receive()
        runCurrent()
        dataObserver.post(DataWriteEvent.SaveCategories(listOf(category)))
        completedReloads.receive()
        dataObserver.post(DataWriteEvent.DeleteCategories(DeleteOperation.Just(listOf(category.id))))
        completedReloads.receive()

        coVerifySequence {
            updateCategoriesCacheAct(emptyList())
            updateCategoriesCacheAct(listOf(category))
            updateCategoriesCacheAct(emptyList())
        }
        coVerify(exactly = 3) {
            pieChartAct(match {
                it.type == TransactionType.EXPENSE && it.range == selectedPeriod.fromToRange
            })
            pieChartAct(match {
                it.type == TransactionType.INCOME && it.range == selectedPeriod.fromToRange
            })
        }
    }

    @Test
    fun `unrelated data changes do not reload Home`() = runTest {
        viewModel
        runCurrent()

        dataObserver.post(DataWriteEvent.SaveTags(emptyList()))
        runCurrent()

        coVerify(exactly = 0) { settingsAct(Unit) }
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

        viewModel.loadCategoryAmounts("INR", range).single().amount shouldBe 100.0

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

        viewModel.loadCategoryAmounts("INR", range).single().amount shouldBe 125.0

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

        val rows = viewModel.loadCategoryAmounts("INR", range)

        rows.map { it.category?.name?.value to it.amount } shouldBe
            listOf("Netflix" to 499.0, "Food & Drinks" to 450.0)

        // once paid, the payment is an ordinary expense and nothing is pending any more
        coEvery { plannedPaymentsLogic.dueTransactionsFor(range) } returns emptyList()
        coEvery { pieChartAct(any()) } returns PieChartAct.Output(
            949.0,
            persistentListOf(CategoryAmount(netflix, 499.0), CategoryAmount(food, 450.0)),
        )

        viewModel.loadCategoryAmounts("INR", range).sumOf { it.amount } shouldBe 949.0
    }

    @Test
    fun `configured categories are shown when there are no expenses`() = runTest {
        fun named(name: String, orderNum: Double) = com.ivy.data.model.Category(
            id = com.ivy.data.model.CategoryId(java.util.UUID.randomUUID()),
            name = com.ivy.data.model.primitive.NotBlankTrimmedString.unsafe(name),
            color = com.ivy.data.model.primitive.ColorInt(0),
            icon = null,
            orderNum = orderNum,
        )
        val food = named("Food", 1.0)
        val transport = named("Transport", 2.0)
        coEvery { plannedPaymentsLogic.dueTransactionsFor(range) } returns emptyList()
        coEvery { pieChartAct(any()) } returns PieChartAct.Output(
            totalAmount = 0.0,
            categoryAmounts = persistentListOf(),
        )

        val rows = viewModel.loadCategoryAmounts(
            baseCurrency = "INR",
            range = range,
            categories = listOf(transport, food),
        )

        rows.map { it.category?.name?.value to it.amount } shouldBe
            listOf("Food" to 0.0, "Transport" to 0.0)
    }

    @Test
    fun `categories with expenses are not duplicated when empty categories are added`() = runTest {
        val food = com.ivy.data.model.Category(
            id = com.ivy.data.model.CategoryId(java.util.UUID.randomUUID()),
            name = com.ivy.data.model.primitive.NotBlankTrimmedString.unsafe("Food"),
            color = com.ivy.data.model.primitive.ColorInt(0),
            icon = null,
            orderNum = 1.0,
        )
        coEvery { plannedPaymentsLogic.dueTransactionsFor(range) } returns emptyList()
        coEvery { pieChartAct(any()) } returns PieChartAct.Output(
            totalAmount = 50.0,
            categoryAmounts = persistentListOf(CategoryAmount(food, 50.0)),
        )

        val rows = viewModel.loadCategoryAmounts(
            baseCurrency = "INR",
            range = range,
            categories = listOf(food),
        )

        rows shouldBe persistentListOf(CategoryAmount(food, 50.0))
    }

    @Test
    fun `income uses its own type for actual and planned amounts`() = runTest {
        val planned = persistentListOf(mockk<Transaction>())
        coEvery { plannedPaymentsLogic.dueTransactionsFor(range) } returns planned
        coEvery { pieChartAct(match {
            it.type == TransactionType.INCOME && it.existingTransactions.isEmpty()
        }) } returns PieChartAct.Output(1000.0, persistentListOf(CategoryAmount(null, 1000.0)))
        coEvery { pieChartAct(match {
            it.type == TransactionType.INCOME && it.existingTransactions == planned
        }) } returns PieChartAct.Output(250.0, persistentListOf(CategoryAmount(null, 250.0)))

        viewModel.loadCategoryAmounts(
            "INR", range, type = TransactionType.INCOME,
        ).single().amount shouldBe 1250.0

        coVerify(exactly = 2) { pieChartAct(match { it.type == TransactionType.INCOME }) }
    }

    @Test
    fun `income categories remain at zero in an empty period`() = runTest {
        val salary = com.ivy.data.model.Category(
            id = com.ivy.data.model.CategoryId(java.util.UUID.randomUUID()),
            name = com.ivy.data.model.primitive.NotBlankTrimmedString.unsafe("Salary"),
            color = com.ivy.data.model.primitive.ColorInt(0),
            icon = null,
            orderNum = 1.0,
            type = com.ivy.data.model.CategoryType.INCOME,
        )
        coEvery { plannedPaymentsLogic.dueTransactionsFor(range) } returns emptyList()
        coEvery { pieChartAct(match { it.type == TransactionType.INCOME }) } returns
            PieChartAct.Output(0.0, persistentListOf())

        viewModel.loadCategoryAmounts(
            "INR", range, listOf(salary), TransactionType.INCOME,
        ) shouldBe persistentListOf(CategoryAmount(salary, 0.0))
        coVerify(exactly = 1) { pieChartAct(any()) }
    }

    @Test
    fun `each configured category appears only in its matching list`() = runTest {
        val expense = com.ivy.data.model.Category(
            id = com.ivy.data.model.CategoryId(java.util.UUID.randomUUID()),
            name = com.ivy.data.model.primitive.NotBlankTrimmedString.unsafe("Food"),
            color = com.ivy.data.model.primitive.ColorInt(0),
            icon = null,
            orderNum = 1.0,
        )
        val income = expense.copy(
            id = com.ivy.data.model.CategoryId(java.util.UUID.randomUUID()),
            name = com.ivy.data.model.primitive.NotBlankTrimmedString.unsafe("Salary"),
            type = com.ivy.data.model.CategoryType.INCOME,
        )
        coEvery { plannedPaymentsLogic.dueTransactionsFor(range) } returns emptyList()
        coEvery { pieChartAct(any()) } returns PieChartAct.Output(0.0, persistentListOf())
        val categories = listOf(expense, income)

        viewModel.loadCategoryAmounts("INR", range, categories, TransactionType.EXPENSE)
            .map { it.category } shouldBe listOf(expense)
        viewModel.loadCategoryAmounts("INR", range, categories, TransactionType.INCOME)
            .map { it.category } shouldBe listOf(income)
    }

    @Test
    fun `historical spending with a retyped category stays in the total but not the wrong list`() = runTest {
        val income = com.ivy.data.model.Category(
            id = com.ivy.data.model.CategoryId(java.util.UUID.randomUUID()),
            name = com.ivy.data.model.primitive.NotBlankTrimmedString.unsafe("Salary"),
            color = com.ivy.data.model.primitive.ColorInt(0),
            icon = null,
            orderNum = 1.0,
            type = com.ivy.data.model.CategoryType.INCOME,
        )
        coEvery { plannedPaymentsLogic.dueTransactionsFor(range) } returns emptyList()
        coEvery { pieChartAct(any()) } returns PieChartAct.Output(
            50.0, persistentListOf(CategoryAmount(income, 50.0)),
        )

        val rows = viewModel.loadCategoryAmounts("INR", range, listOf(income), TransactionType.EXPENSE)
        rows.single().category shouldBe null
        rows.single().isCategoryUnspecified shouldBe true
        rows.sumOf { it.amount } shouldBe 50.0
    }
}
