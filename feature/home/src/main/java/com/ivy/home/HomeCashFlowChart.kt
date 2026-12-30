package com.ivy.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivy.base.model.TransactionType
import com.ivy.data.model.Category
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.legacy.utils.format
import com.ivy.piechart.CategoryAmount
import com.ivy.ui.R
import com.ivy.wallet.ui.theme.toComposeColor
import kotlin.math.atan2
import kotlin.math.hypot

internal val HomeIncomeColor = Color(0xFF26A69A)
internal val HomeExpenseColor = Color(0xFFFF8066)

internal data class CashFlowSlice(
    val item: CategoryAmount,
    val start: Float,
    val sweep: Float,
)

internal fun cashFlowSlices(amounts: List<CategoryAmount>): List<CashFlowSlice> {
    val positive = amounts.filter { it.amount > 0.0 }
    val total = positive.sumOf { it.amount }
    var start = 0f
    return positive.map { item ->
        val sweep = (item.amount / total * 360.0).toFloat()
        CashFlowSlice(item, start, sweep).also { start += sweep }
    }
}

@Composable
internal fun HomeCashFlowChart(
    expenses: List<CategoryAmount>,
    income: List<CategoryAmount>,
    currency: String,
    hideBalance: Boolean,
    hideIncome: Boolean,
    onCategoryClick: (Category?, TransactionType) -> Unit,
) {
    val expenseSlices = remember(expenses) { cashFlowSlices(expenses) }
    val incomeSlices = remember(income, hideIncome) {
        if (hideIncome) emptyList() else cashFlowSlices(income)
    }
    var revealed by remember(expenses, income) { mutableStateOf(false) }
    LaunchedEffect(expenses, income) { revealed = true }
    val progress by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(400),
        label = "Cash flow ring reveal",
    )
    val gray = UI.colors.gray.copy(alpha = 0.35f)
    val description = stringResource(R.string.home_expense_ring) + ", " +
        stringResource(R.string.home_income_ring)

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .size(280.dp)
                .semantics { contentDescription = description }
                .pointerInput(expenseSlices, incomeSlices, onCategoryClick) {
                    detectTapGestures { position ->
                        val dx = position.x - size.width / 2f
                        val dy = position.y - size.height / 2f
                        val radius = hypot(dx, dy) / size.width
                        val type = when (radius) {
                            in 0.40f..0.50f -> TransactionType.EXPENSE
                            in 0.29f..0.39f -> TransactionType.INCOME
                            else -> return@detectTapGestures
                        }
                        val angle = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 450) % 360).toFloat()
                        val slices = if (type == TransactionType.EXPENSE) expenseSlices else incomeSlices
                        slices.firstOrNull { angle >= it.start && angle < it.start + it.sweep }
                            ?.let { onCategoryClick(it.item.category, type) }
                    }
                },
        ) {
            val stroke = size.width * 0.085f
            listOf(
                expenseSlices to 0.45f,
                incomeSlices to 0.34f,
            ).forEach { (slices, radiusFraction) ->
                val radius = size.width * radiusFraction
                val topLeft = Offset(center.x - radius, center.y - radius)
                val ringSize = Size(radius * 2, radius * 2)
                drawCircle(gray, radius, style = Stroke(stroke))
                slices.forEach { slice ->
                    drawArc(
                        color = slice.item.category?.color?.value?.toComposeColor() ?: gray,
                        startAngle = -90f + slice.start * progress,
                        sweepAngle = slice.sweep * progress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = ringSize,
                        style = Stroke(stroke),
                    )
                }
            }
        }
        Column(
            modifier = Modifier.width(148.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.home_net_cash_flow),
                style = UI.typo.c.style(color = UI.colors.gray),
            )
            Spacer(Modifier.height(4.dp))
            val net = income.sumOf { it.amount } - expenses.sumOf { it.amount }
            Text(
                text = if (hideBalance || hideIncome) "***" else net.format(currency),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = UI.typo.b2.style(
                    fontWeight = FontWeight.ExtraBold,
                    color = if (hideBalance || hideIncome) UI.colors.gray
                        else if (net >= 0) HomeIncomeColor else HomeExpenseColor,
                ),
            )
            Text(text = currency, style = UI.typo.c.style(color = UI.colors.gray))
        }
    }
}
