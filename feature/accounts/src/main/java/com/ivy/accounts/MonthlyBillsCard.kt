package com.ivy.accounts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ivy.base.model.TransactionType
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.legacy.IvyWalletComponentPreview
import com.ivy.legacy.utils.format
import com.ivy.ui.R
import com.ivy.wallet.domain.deprecated.logic.MonthlyBill
import com.ivy.wallet.domain.deprecated.logic.MonthlyBills
import com.ivy.wallet.ui.theme.Gray
import com.ivy.wallet.ui.theme.GradientGreen
import com.ivy.wallet.ui.theme.Green
import com.ivy.wallet.ui.theme.White
import com.ivy.wallet.ui.theme.components.IvyIcon
import java.util.UUID

@Composable
fun MonthlyBillsCard(
    monthlyBills: MonthlyBills,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onPaid: (MonthlyBill) -> Unit,
    modifier: Modifier = Modifier
) {
    if (monthlyBills.bills.isEmpty()) return

    Column(
        modifier = modifier
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .fillMaxWidth()
            .clip(UI.shapes.r4)
            .border(2.dp, UI.colors.medium, UI.shapes.r4)
            .testTag("monthly_bills_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onExpandedChange(!expanded) }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.upcoming_bills_emis),
                    style = UI.typo.b2.style(
                        color = UI.colors.pureInverse,
                        fontWeight = FontWeight.ExtraBold
                    )
                )

                Text(
                    text = stringResource(
                        R.string.bills_remaining_this_month,
                        "${monthlyBills.remainingAmount.format(monthlyBills.baseCurrency)} ${monthlyBills.baseCurrency}"
                    ),
                    style = UI.typo.c.style(
                        color = Gray,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            IvyIcon(
                icon = if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more,
                tint = UI.colors.pureInverse
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column {
                for (bill in monthlyBills.bills) {
                    MonthlyBillRow(bill = bill, onPaid = { onPaid(bill) })
                }

                Spacer(Modifier.padding(bottom = 8.dp))
            }
        }
    }
}

@Composable
private fun MonthlyBillRow(
    bill: MonthlyBill,
    onPaid: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (bill.paid) {
            IvyIcon(
                icon = R.drawable.ic_check,
                tint = Green
            )
            Spacer(Modifier.width(8.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = bill.title.ifBlank { stringResource(R.string.bill_untitled) },
                style = UI.typo.b2.style(
                    color = if (bill.paid) Gray else UI.colors.pureInverse,
                    fontWeight = FontWeight.Bold
                )
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (bill.accountName.isNotEmpty()) {
                    Text(
                        text = bill.accountName,
                        style = UI.typo.c.style(
                            color = Gray,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                }

                if (bill.isAutopay) {
                    Text(
                        modifier = Modifier
                            .background(UI.colors.medium, UI.shapes.rFull)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        text = stringResource(R.string.autopay),
                        style = UI.typo.c.style(
                            color = Gray,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Text(
            text = "${bill.amount.format(bill.currency)} ${bill.currency}",
            style = UI.typo.b2.style(
                color = if (bill.paid) Gray else UI.colors.pureInverse,
                fontWeight = FontWeight.Bold
            )
        )

        Spacer(Modifier.width(12.dp))

        if (bill.paid) {
            Text(
                text = stringResource(
                    if (bill.isAutopay) R.string.bill_autopaid else R.string.bill_paid
                ),
                style = UI.typo.c.style(
                    color = Green,
                    fontWeight = FontWeight.Bold
                )
            )
        } else {
            val shape = UI.shapes.rFull
            Text(
                modifier = Modifier
                    .clip(shape)
                    .background(GradientGreen.asHorizontalBrush(), shape)
                    .clickable(onClick = onPaid)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .testTag("bill_paid_${bill.ruleId}"),
                text = stringResource(R.string.bill_mark_paid),
                style = UI.typo.c.style(
                    color = White,
                    fontWeight = FontWeight.ExtraBold
                )
            )
        }
    }
}

@Preview
@Composable
private fun PreviewMonthlyBillsCard() {
    IvyWalletComponentPreview {
        MonthlyBillsCard(
            monthlyBills = MonthlyBills(
                bills = listOf(
                    MonthlyBill(
                        ruleId = UUID.randomUUID(),
                        transactionId = UUID.randomUUID(),
                        title = "Home loan EMI",
                        amount = 25000.0,
                        currency = "INR",
                        type = TransactionType.EXPENSE,
                        accountName = "HDFC",
                        isAutopay = true,
                        paid = false,
                        dayOfMonth = 5
                    ),
                    MonthlyBill(
                        ruleId = UUID.randomUUID(),
                        transactionId = UUID.randomUUID(),
                        title = "Electricity",
                        amount = 1800.0,
                        currency = "INR",
                        type = TransactionType.EXPENSE,
                        accountName = "CUB",
                        isAutopay = false,
                        paid = true,
                        dayOfMonth = 12
                    )
                ),
                remainingAmount = 25000.0,
                baseCurrency = "INR"
            ),
            expanded = true,
            onExpandedChange = {},
            onPaid = {}
        )
    }
}
