package com.ivy.wallet.domain.deprecated.logic.model

import androidx.compose.ui.graphics.Color
import com.ivy.data.model.CategoryType

data class CreateCategoryData(
    val name: String,
    val color: Color,
    val icon: String?,
    val type: CategoryType = CategoryType.EXPENSE,
)
