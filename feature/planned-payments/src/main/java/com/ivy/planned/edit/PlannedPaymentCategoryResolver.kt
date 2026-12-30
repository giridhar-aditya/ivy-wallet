package com.ivy.planned.edit

import com.ivy.data.model.Category
import com.ivy.data.model.CategoryType
import com.ivy.base.model.TransactionType
import com.ivy.data.repository.CategoryRepository
import com.ivy.data.repository.matches
import com.ivy.wallet.domain.deprecated.logic.CategoryCreator
import com.ivy.wallet.domain.deprecated.logic.model.CreateCategoryData
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random
import javax.inject.Inject

/**
 * A planned payment has no category of its own: its title is the category, so once paid it
 * shows up under that name in the reports.
 */
class PlannedPaymentCategoryResolver @Inject constructor(
    private val categoryRepository: CategoryRepository,
    private val categoryCreator: CategoryCreator,
) {
    internal var random: Random = Random

    /**
     * While editing, a half-typed title must not litter the app with categories, so a new one is
     * only created when [createIfMissing] is set; otherwise [current] is kept.
     */
    suspend fun resolve(
        title: String?,
        current: Category?,
        createIfMissing: Boolean,
        type: TransactionType = TransactionType.EXPENSE,
    ): Category? {
        require(type != TransactionType.TRANSFER) { "Transfers cannot have categories" }
        val name = title?.trim().orEmpty()
        if (name.isEmpty()) return null

        // One at a time, so a double tap on Set can never create the same category twice
        return lock.withLock {
            val categories = categoryRepository.findAll()
            val existing = categories.firstOrNull {
                it.type.matches(type) && it.name.value.equals(name, ignoreCase = true)
            }
            val compatibleCurrent = current?.takeIf { it.type.matches(type) }
            when {
                existing != null -> existing
                !createIfMissing -> compatibleCurrent
                else -> {
                    val style = PlannedPaymentCategoryStyle.pick(
                        usedColors = categories.map { it.color.value },
                        usedIcons = categories.map { it.icon?.id },
                        random = random,
                    )
                    var created: Category? = null
                    categoryCreator.createCategory(
                        CreateCategoryData(
                            name = name,
                            color = style.color,
                            icon = style.icon,
                            type = if (type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE,
                        )
                    ) { created = it }
                    created ?: compatibleCurrent
                }
            }
        }
    }

    private companion object {
        val lock = Mutex()
    }
}
