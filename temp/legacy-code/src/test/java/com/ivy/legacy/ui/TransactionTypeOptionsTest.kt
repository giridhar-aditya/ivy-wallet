package com.ivy.legacy.ui

import com.ivy.base.model.TransactionType
import com.ivy.wallet.ui.theme.components.transactionTypeOptions
import io.kotest.matchers.shouldBe
import org.junit.Test

class TransactionTypeOptionsTest {
    @Test
    fun `income categories never offer expense or transfer actions`() {
        transactionTypeOptions(TransactionType.INCOME, includeTransferType = false) shouldBe
            listOf(TransactionType.INCOME)
        transactionTypeOptions(TransactionType.INCOME, includeTransferType = true) shouldBe
            listOf(TransactionType.INCOME)
    }

    @Test
    fun `expense categories never offer income or transfer actions`() {
        transactionTypeOptions(TransactionType.EXPENSE, includeTransferType = false) shouldBe
            listOf(TransactionType.EXPENSE)
        transactionTypeOptions(TransactionType.EXPENSE, includeTransferType = true) shouldBe
            listOf(TransactionType.EXPENSE)
    }

    @Test
    fun `unrestricted Home and Account actions keep both types`() {
        transactionTypeOptions(null, includeTransferType = false) shouldBe
            listOf(TransactionType.INCOME, TransactionType.EXPENSE)
        transactionTypeOptions(null, includeTransferType = true) shouldBe
            listOf(TransactionType.INCOME, TransactionType.EXPENSE, TransactionType.TRANSFER)
    }
}
