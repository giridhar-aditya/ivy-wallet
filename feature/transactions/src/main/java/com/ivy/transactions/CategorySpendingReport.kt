package com.ivy.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.legacy.utils.format
import com.ivy.ui.R
import java.time.format.DateTimeFormatter
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

@Composable
internal fun CategorySpendingReport(
    buckets: List<SpendingBucket>,
    grouping: SpendingGrouping,
    onGroupingChange: (SpendingGrouping) -> Unit,
    currency: String,
    color: Color,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .testTag("category_spending_report"),
    ) {
        Text(
            text = stringResource(R.string.category_spending_breakdown),
            style = UI.typo.b2.style(fontWeight = FontWeight.Bold),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SpendingGrouping.entries.forEach { option ->
                FilterChip(
                    selected = grouping == option,
                    onClick = { onGroupingChange(option) },
                    label = {
                        Text(
                            stringResource(
                                when (option) {
                                    SpendingGrouping.DAY -> R.string.spending_by_day
                                    SpendingGrouping.WEEK -> R.string.spending_by_week
                                    SpendingGrouping.MONTH -> R.string.spending_by_month
                                }
                            )
                        )
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        val maxAmount = buckets.maxOfOrNull { it.amount } ?: BigDecimal.ZERO
        val formatter = DateTimeFormatter.ofPattern(
            if (grouping == SpendingGrouping.MONTH) "MMM yyyy" else "d MMM",
            Locale.getDefault(),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(buckets, key = { it.from.toEpochDay() }) { bucket ->
                Column(
                    modifier = Modifier.width(96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "${bucket.amount.toDouble().format(currency)} $currency",
                        style = UI.typo.c.style(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(96.dp)
                            .background(UI.colors.medium, UI.shapes.r1),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        val fraction = if (maxAmount > BigDecimal.ZERO) {
                            bucket.amount.divide(maxAmount, 6, RoundingMode.HALF_UP)
                                .toFloat().coerceIn(0f, 1f)
                        } else 0f
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight(fraction)
                                .background(color, UI.shapes.r1)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (grouping == SpendingGrouping.WEEK && bucket.from != bucket.to) {
                            "${bucket.from.format(formatter)} - ${bucket.to.format(formatter)}"
                        } else {
                            bucket.from.format(formatter)
                        },
                        style = UI.typo.c.style(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
