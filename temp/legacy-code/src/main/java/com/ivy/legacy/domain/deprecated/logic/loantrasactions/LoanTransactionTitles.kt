package com.ivy.legacy.domain.deprecated.logic.loantrasactions

import com.ivy.data.model.LoanType

/** Titles of the bank account transactions that are linked to loans and repayments. */
object LoanTransactionTitles {
    fun title(
        loanType: LoanType,
        isRepayment: Boolean,
        personName: String,
        description: String?
    ): String {
        val prefix = when {
            isRepayment && loanType == LoanType.LEND -> "Repaid by"
            isRepayment -> "Paid back to"
            loanType == LoanType.LEND -> "Lent to"
            else -> "Borrowed from"
        }
        val note = description?.trim()?.takeIf { it.isNotEmpty() }
        return if (note != null) "$prefix $personName: $note" else "$prefix $personName"
    }
}
