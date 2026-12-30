package com.ivy.home

import com.ivy.piechart.CategoryAmount
import io.kotest.matchers.shouldBe
import org.junit.Test

class HomeCashFlowChartTest {
    @Test
    fun `rings normalize independently and ignore zero categories`() {
        val expenses = cashFlowSlices(listOf(
            CategoryAmount(null, 75.0),
            CategoryAmount(null, 0.0),
            CategoryAmount(null, 25.0),
        ))
        val income = cashFlowSlices(listOf(CategoryAmount(null, 2000.0)))

        expenses.map { it.start to it.sweep } shouldBe listOf(0f to 270f, 270f to 90f)
        income.single().sweep shouldBe 360f
    }

    @Test
    fun `empty and all-zero rings have no interactive slices`() {
        cashFlowSlices(emptyList()) shouldBe emptyList()
        cashFlowSlices(listOf(CategoryAmount(null, 0.0))) shouldBe emptyList()
    }
}
