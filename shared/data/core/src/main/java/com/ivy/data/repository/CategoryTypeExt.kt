package com.ivy.data.repository

import com.ivy.base.model.TransactionType
import com.ivy.data.model.CategoryType

val CategoryType.transactionType: TransactionType
    get() = when (this) {
        CategoryType.INCOME -> TransactionType.INCOME
        CategoryType.EXPENSE -> TransactionType.EXPENSE
    }

fun CategoryType.matches(type: TransactionType): Boolean = when (type) {
    TransactionType.INCOME -> this == CategoryType.INCOME
    TransactionType.EXPENSE -> this == CategoryType.EXPENSE
    TransactionType.TRANSFER -> false
}
