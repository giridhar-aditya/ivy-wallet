package com.ivy.data.model

import com.ivy.data.model.primitive.ColorInt
import com.ivy.data.model.primitive.IconAsset
import com.ivy.data.model.primitive.NotBlankTrimmedString
import com.ivy.data.model.sync.Identifiable
import com.ivy.data.model.sync.UniqueId
import kotlinx.serialization.Serializable
import androidx.annotation.Keep
import java.util.UUID

@JvmInline
value class CategoryId(override val value: UUID) : UniqueId

@Serializable
@Keep
enum class CategoryType {
    INCOME, EXPENSE
}

data class Category(
    override val id: CategoryId,
    val name: NotBlankTrimmedString,
    val color: ColorInt,
    val icon: IconAsset?,
    override val orderNum: Double,
    val type: CategoryType = CategoryType.EXPENSE,
) : Identifiable<CategoryId>, Reorderable