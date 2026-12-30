package com.ivy.home

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ivy.base.legacy.Theme
import com.ivy.base.legacy.Transaction
import com.ivy.base.legacy.TransactionHistoryItem
import com.ivy.base.legacy.stringRes
import com.ivy.design.api.LocalTimeConverter
import com.ivy.design.api.LocalTimeFormatter
import com.ivy.design.api.LocalTimeProvider
import com.ivy.frp.forward
import com.ivy.frp.then2
import com.ivy.home.Constants.SWIPE_HORIZONTAL_THRESHOLD
import com.ivy.home.customerjourney.CustomerJourney
import com.ivy.home.customerjourney.CustomerJourneyCardModel
import com.ivy.legacy.IvyWalletPreview
import com.ivy.legacy.data.AppBaseData
import com.ivy.legacy.data.BufferInfo
import com.ivy.legacy.data.LegacyDueSection
import com.ivy.legacy.data.model.MainTab
import com.ivy.legacy.data.model.Month
import com.ivy.legacy.data.model.TimePeriod
import com.ivy.legacy.ivyWalletCtx
import com.ivy.legacy.ui.component.transaction.TransactionsDividerLine
import com.ivy.legacy.ui.component.transaction.transactions
import com.ivy.legacy.utils.horizontalSwipeListener
import com.ivy.legacy.utils.onScreenStart
import com.ivy.legacy.utils.rememberSwipeListenerState
import com.ivy.navigation.IvyPreview
import com.ivy.navigation.SettingsScreen
import com.ivy.navigation.screenScopedViewModel
import com.ivy.ui.R
import com.ivy.piechart.CategoryAmount
import com.ivy.base.model.TransactionType
import com.ivy.wallet.ui.theme.components.ItemIconM
import com.ivy.wallet.ui.theme.components.ItemIconMDefaultIcon
import com.ivy.wallet.ui.theme.findContrastTextColor
import com.ivy.wallet.ui.theme.toComposeColor
import com.ivy.wallet.ui.theme.Gray
import com.ivy.legacy.utils.format
import com.ivy.navigation.TransactionsScreen
import com.ivy.navigation.navigation
import androidx.compose.material3.Text
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import androidx.compose.foundation.layout.Column
import com.ivy.ui.rememberScrollPositionListState
import com.ivy.wallet.domain.pure.data.IncomeExpensePair
import com.ivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.ivy.wallet.ui.theme.modal.ChoosePeriodModalData
import com.ivy.wallet.ui.theme.modal.DeleteModal
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.math.BigDecimal
import java.util.UUID

@ExperimentalAnimationApi
@ExperimentalFoundationApi
@Composable
fun BoxWithConstraintsScope.HomeTab() {
    val viewModel: HomeViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState()
    onScreenStart {
        viewModel.refresh()
    }

    HomeUi(uiState, viewModel::onEvent)
}

@Suppress("LongMethod")
@ExperimentalAnimationApi
@ExperimentalFoundationApi
@Composable
fun BoxWithConstraintsScope.HomeUi(
    uiState: HomeState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ivyContext = ivyWalletCtx()
    val nav = navigation()
    val listState = rememberScrollPositionListState(
        key = "home_lazy_column",
        initialFirstVisibleItemIndex = ivyContext.transactionsListState
            ?.firstVisibleItemIndex ?: 0,
        initialFirstVisibleItemScrollOffset = ivyContext.transactionsListState
            ?.firstVisibleItemScrollOffset ?: 0
    )
    val density = LocalDensity.current
    val headerCollapseDistance = with(density) { 96.dp.toPx() }
    val headerPercentExpanded by remember(listState, headerCollapseDistance) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) {
                0f
            } else {
                (1f - listState.firstVisibleItemScrollOffset / headerCollapseDistance).coerceIn(0f, 1f)
            }
        }
    }

    var choosePeriodModal: ChoosePeriodModalData? by remember {
        mutableStateOf(null)
    }
    var skipAllModalVisible by remember { mutableStateOf(false) }

    val baseCurrency = uiState.baseData.baseCurrency

    Column(
        modifier = modifier
            .fillMaxSize()
            .systemBarsPadding()
            .horizontalSwipeListener(
                sensitivity = SWIPE_HORIZONTAL_THRESHOLD,
                state = rememberSwipeListenerState(),
                onSwipeLeft = {
                    ivyContext.selectMainTab(MainTab.ACCOUNTS)
                },
                onSwipeRight = {
                    ivyContext.selectMainTab(MainTab.LOANS)
                }
            )
    ) {
        HomeHeader(
            percentExpanded = headerPercentExpanded,
            name = uiState.name,
            period = uiState.period,
            currency = baseCurrency,
            balance = uiState.balance.toDouble(),
            hideBalance = uiState.hideBalance,

            onShowMonthModal = {
                choosePeriodModal = ChoosePeriodModalData(
                    period = uiState.period
                )
            },
            onSettingsClick = {
                nav.navigateTo(SettingsScreen)
            },
            onBalanceClick = {
                onEvent(HomeEvent.BalanceClick)
            },
            onHiddenBalanceClick = {
                onEvent(HomeEvent.HiddenBalanceClick)
            },
            onSelectNextMonth = {
                onEvent(HomeEvent.SelectNextMonth)
            },
            onSelectPreviousMonth = {
                onEvent(HomeEvent.SelectPreviousMonth)
            }
        )

        HomeLazyColumn(
            hideBalance = uiState.hideBalance,
            hideIncome = uiState.hideIncome,
            balance = uiState.balance,
            onBalanceClick = {
                onEvent(HomeEvent.BalanceClick)
            },
            onHiddenBalanceClick = {
                onEvent(HomeEvent.HiddenBalanceClick)
            },
            onHiddenIncomeClick = {
                onEvent(HomeEvent.HiddenIncomeClick)
            },

            period = uiState.period,
            listState = listState,

            baseData = uiState.baseData,

            upcoming = uiState.upcoming,
            overdue = uiState.overdue,

            stats = uiState.stats,
            expenseByCategory = uiState.expenseByCategory,
            incomeByCategory = uiState.incomeByCategory,
            history = uiState.history,

            customerJourneyCards = uiState.customerJourneyCards,
            shouldShowAccountSpecificColorInTransactions = uiState.shouldShowAccountSpecificColorInTransactions,

            onPayOrGet = forward<Transaction>() then2 {
                HomeEvent.PayOrGetPlanned(it)
            } then2 onEvent,
            onDismiss = forward<CustomerJourneyCardModel>() then2 {
                HomeEvent.DismissCustomerJourneyCard(it)
            } then2 onEvent,
            onSkipTransaction = forward<Transaction>() then2 {
                HomeEvent.SkipPlanned(it)
            } then2 onEvent,
            setUpcomingExpanded = forward<Boolean>() then2 {
                HomeEvent.SetUpcomingExpanded(it)
            } then2 onEvent,
            setOverdueExpanded = forward<Boolean>() then2 {
                HomeEvent.SetOverdueExpanded(it)
            } then2 onEvent,
            onSkipAllTransactions = {
                skipAllModalVisible = true
            }
        )
    }

    ChoosePeriodModal(
        modal = choosePeriodModal,
        dismiss = {
            choosePeriodModal = null
        },
        onPeriodSelected = forward<TimePeriod>() then2 {
            HomeEvent.SetPeriod(it)
        } then2 onEvent
    )

    DeleteModal(
        visible = skipAllModalVisible,
        title = stringResource(R.string.confirm_skip_all),
        description = stringResource(R.string.confirm_skip_all_description),
        dismiss = {
            skipAllModalVisible = false
        }
    ) {
        onEvent(HomeEvent.SkipAllPlanned(uiState.overdue.trns))
        skipAllModalVisible = false
    }
}

@Suppress("LongParameterList")
@ExperimentalAnimationApi
@Composable
fun HomeLazyColumn(
    hideBalance: Boolean,
    hideIncome: Boolean,
    listState: LazyListState,
    period: TimePeriod,

    baseData: AppBaseData,
    shouldShowAccountSpecificColorInTransactions: Boolean,

    upcoming: LegacyDueSection,
    overdue: LegacyDueSection,
    balance: BigDecimal,
    stats: IncomeExpensePair,
    expenseByCategory: ImmutableList<CategoryAmount>,
    incomeByCategory: ImmutableList<CategoryAmount>,
    history: ImmutableList<TransactionHistoryItem>,

    customerJourneyCards: ImmutableList<CustomerJourneyCardModel>,

    setUpcomingExpanded: (Boolean) -> Unit,
    setOverdueExpanded: (Boolean) -> Unit,

    onBalanceClick: () -> Unit,

    onPayOrGet: (Transaction) -> Unit,
    onDismiss: (CustomerJourneyCardModel) -> Unit,
    onHiddenBalanceClick: () -> Unit,
    onHiddenIncomeClick: () -> Unit,
    onSkipTransaction: (Transaction) -> Unit,
    onSkipAllTransactions: (List<Transaction>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ivyContext = ivyWalletCtx()

    val timeProvider = LocalTimeProvider.current
    val timeConverter = LocalTimeConverter.current
    val timeFormatter = LocalTimeFormatter.current
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_lazy_column"),
        state = listState
    ) {
        item {
            CashFlowInfo(
                currency = baseData.baseCurrency,
                balance = balance.toDouble(),

                hideBalance = hideBalance,

                monthlyIncome = stats.income.toDouble(),
                monthlyExpenses = stats.expense.toDouble(),

                onBalanceClick = onBalanceClick,
                onHiddenBalanceClick = onHiddenBalanceClick,
                percentExpanded = 1f,
                hideIncome = hideIncome,
                onHiddenIncomeClick = onHiddenIncomeClick
            )
        }
        item {
            Spacer(Modifier.height(16.dp))

            TransactionsDividerLine()
        }

        item {
            CustomerJourney(
                customerJourneyCards = customerJourneyCards,
                onDismiss = onDismiss
            )
        }

        item {
            CategoryCashFlowOverview(
                expenses = expenseByCategory,
                income = incomeByCategory,
                currency = baseData.baseCurrency,
                hideBalance = hideBalance,
                hideIncome = hideIncome,
            )
        }
    }
}

@Composable
private fun CategoryCashFlowOverview(
    expenses: ImmutableList<CategoryAmount>,
    income: ImmutableList<CategoryAmount>,
    currency: String,
    hideBalance: Boolean,
    hideIncome: Boolean,
) {
    val nav = navigation()
    var selectedType by rememberSaveable { mutableStateOf<TransactionType?>(null) }
    val totalExpenses = expenses.sumOf { it.amount }
    val totalIncome = income.sumOf { it.amount }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 120.dp)
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessLow,
                ),
            )
    ) {
        Text(
            text = stringResource(R.string.home_cash_flow),
            style = UI.typo.b1.style(fontWeight = FontWeight.ExtraBold)
        )
        Spacer(Modifier.height(16.dp))

        HomeCashFlowChart(
            expenses = expenses,
            income = income,
            currency = currency,
            hideBalance = hideBalance,
            hideIncome = hideIncome,
        ) { category, type ->
            nav.navigateTo(
                TransactionsScreen(
                    accountId = null,
                    categoryId = category?.id?.value,
                    unspecifiedCategory = category == null,
                    transactionType = type,
                    transactions = if (category == null) {
                        (if (type == TransactionType.INCOME) income else expenses)
                            .firstOrNull { it.category == null }?.associatedTransactions.orEmpty()
                    } else {
                        emptyList()
                    },
                )
            )
        }

        Text(
            text = stringResource(R.string.home_expense_ring),
            style = UI.typo.c.style(color = HomeExpenseColor),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.home_income_ring),
            style = UI.typo.c.style(color = HomeIncomeColor),
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            listOf(null, TransactionType.EXPENSE, TransactionType.INCOME).forEach { type ->
                FilterChip(
                    selected = selectedType == type,
                    onClick = { selectedType = type },
                    label = {
                        Text(stringResource(
                            when (type) {
                                TransactionType.INCOME -> R.string.income
                                TransactionType.EXPENSE -> R.string.expenses
                                else -> R.string.home_all_categories
                            }
                        ))
                    },
                )
                Spacer(Modifier.width(8.dp))
            }
        }
        Spacer(Modifier.height(16.dp))

        val rows = buildList {
            if (selectedType != TransactionType.INCOME) {
                addAll(expenses.map { it to TransactionType.EXPENSE })
            }
            if (selectedType != TransactionType.EXPENSE) {
                addAll(income.map { it to TransactionType.INCOME })
            }
        }.sortedByDescending { it.first.amount }
        rows.forEach { (item, type) ->
            CategoryCashFlowRow(
                item = item,
                type = type,
                total = if (type == TransactionType.INCOME) totalIncome else totalExpenses,
                currency = currency,
                hidden = type == TransactionType.INCOME && hideIncome,
            ) {
                nav.navigateTo(
                    TransactionsScreen(
                        accountId = null,
                        categoryId = item.category?.id?.value,
                        unspecifiedCategory = item.isCategoryUnspecified,
                        transactionType = type,
                        transactions = if (item.isCategoryUnspecified) item.associatedTransactions else emptyList(),
                    )
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun CategoryCashFlowRow(
    item: CategoryAmount,
    type: TransactionType,
    total: Double,
    currency: String,
    hidden: Boolean,
    onClick: () -> Unit,
) {
    val categoryColor = item.category?.color?.value?.toComposeColor() ?: Gray
    val typeColor = if (type == TransactionType.INCOME) HomeIncomeColor else HomeExpenseColor
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(UI.shapes.r4)
            .background(UI.colors.medium, UI.shapes.r4)
            .homeClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ItemIconM(
            modifier = Modifier
                .size(40.dp)
                .background(categoryColor, CircleShape),
            iconName = item.category?.icon?.id,
            tint = findContrastTextColor(categoryColor),
            Default = {
                ItemIconMDefaultIcon(
                    modifier = Modifier
                        .size(40.dp)
                        .background(categoryColor, CircleShape),
                    iconName = item.category?.icon?.id,
                    defaultIcon = R.drawable.ic_custom_category_m,
                    tint = findContrastTextColor(categoryColor),
                )
            }
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.category?.name?.value ?: stringResource(R.string.unspecified),
                style = UI.typo.b2.style(fontWeight = FontWeight.Bold)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                modifier = Modifier
                    .background(typeColor.copy(alpha = 0.15f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                text = stringResource(
                    if (type == TransactionType.INCOME) R.string.income else R.string.expense
                ),
                style = UI.typo.c.style(color = typeColor, fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (hidden) {
                    "***"
                } else if (total > 0) {
                    stringResource(R.string.percent, ((item.amount / total) * 100).format(1))
                } else {
                    stringResource(R.string.percent, "0")
                },
                style = UI.typo.c.style(color = UI.colors.gray)
            )
        }
        Text(
            text = if (hidden) "***" else {
                val sign = if (item.amount == 0.0) "" else if (type == TransactionType.INCOME) "+" else "-"
                "$sign${item.amount.format(currency)} $currency"
            },
            style = UI.typo.nB2.style(fontWeight = FontWeight.ExtraBold, color = typeColor)
        )
    }
}

@ExperimentalAnimationApi
@ExperimentalFoundationApi
@Preview
@Composable
private fun BoxWithConstraintsScope.PreviewHomeTab(isDark: Boolean = false) {
    IvyPreview(isDark) {
        HomeUi(
            uiState = HomeState(
                theme = Theme.AUTO,
                name = "",
                baseData = AppBaseData(
                    baseCurrency = "",
                    accounts = persistentListOf(),
                    categories = persistentListOf()
                ),
                balance = BigDecimal.ZERO,
                buffer = BufferInfo(
                    amount = BigDecimal.ZERO,
                    bufferDiff = BigDecimal.ZERO,
                ),
                customerJourneyCards = persistentListOf(),
                history = persistentListOf(),
                stats = IncomeExpensePair.zero(),
                expenseByCategory = persistentListOf(),
                incomeByCategory = persistentListOf(),
                upcoming = LegacyDueSection(
                    trns = persistentListOf(),
                    stats = IncomeExpensePair.zero(),
                    expanded = false,
                ),
                overdue = LegacyDueSection(
                    trns = persistentListOf(),
                    stats = IncomeExpensePair.zero(),
                    expanded = false,
                ),
                period = TimePeriod(month = Month.monthsList().first(), year = 2023),
                hideBalance = false,
                hideIncome = false,
                expanded = false,
                shouldShowAccountSpecificColorInTransactions = false
            ),
            onEvent = {}
        )
    }
}

/** For screenshot testing */
@OptIn(ExperimentalFoundationApi::class, ExperimentalAnimationApi::class)
@Composable
fun HomeUiTest(isDark: Boolean) {
    val theme = when (isDark) {
        true -> Theme.DARK
        false -> Theme.LIGHT
    }
    IvyWalletPreview(theme) {
        PreviewHomeTab(isDark)
    }
}
