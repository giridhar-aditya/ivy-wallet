package com.ivy.planned.edit

import androidx.compose.ui.graphics.toArgb
import com.ivy.data.model.Category
import com.ivy.data.model.CategoryId
import com.ivy.data.model.CategoryType
import com.ivy.base.model.TransactionType
import com.ivy.data.model.primitive.ColorInt
import com.ivy.data.model.primitive.IconAsset
import com.ivy.data.model.primitive.NotBlankTrimmedString
import com.ivy.data.repository.CategoryRepository
import com.ivy.wallet.domain.deprecated.logic.CategoryCreator
import com.ivy.wallet.domain.deprecated.logic.model.CreateCategoryData
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.UUID
import kotlin.random.Random

class PlannedPaymentCategoryResolverTest {
    private fun category(name: String, color: Int = 0, icon: String? = null) = Category(
        id = CategoryId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        color = ColorInt(color),
        icon = icon?.let { IconAsset.unsafe(it) },
        orderNum = 0.0,
    )

    /** A tiny in-memory category store, so repeated calls see what earlier calls created. */
    private class Store(initial: List<Category>) {
        val categories = initial.toMutableList()
        val created = mutableListOf<CreateCategoryData>()

        val repository = mockk<CategoryRepository> {
            coEvery { findAll() } answers { categories.toList() }
        }
        val creator = mockk<CategoryCreator> {
            coEvery { createCategory(any(), any()) } coAnswers {
                val data = firstArg<CreateCategoryData>()
                delay(10) // a slow database write, so concurrent callers overlap
                val made = Category(
                    id = CategoryId(UUID.randomUUID()),
                    name = NotBlankTrimmedString.unsafe(data.name),
                    color = ColorInt(data.color.toArgb()),
                    icon = data.icon?.let { IconAsset.unsafe(it) },
                    orderNum = categories.size.toDouble(),
                    type = data.type,
                )
                categories += made
                created += data
                secondArg<suspend (Category) -> Unit>().invoke(made)
            }
        }
    }

    private fun resolverFor(store: Store, seed: Int = 1) =
        PlannedPaymentCategoryResolver(store.repository, store.creator).also { it.random = Random(seed) }

    private val food = category("Food & Drinks", color = 0xFFE53935.toInt(), icon = "fooddrink")
    private val netflix = category("Netflix", color = 0xFF1E88E5.toInt(), icon = "game")

    @Test
    fun `a new planned payment name becomes a category with its own colour and icon`() = runTest {
        val store = Store(listOf(food, netflix))

        val rent = resolverFor(store).resolve("  Rent ", current = null, createIfMissing = true)!!

        rent.name.value shouldBe "Rent"
        rent.icon shouldNotBe null
        store.created.single().icon shouldNotBe food.icon?.id
        store.created.single().icon shouldNotBe netflix.icon?.id
    }

    @Test
    fun `two planned payments added one after the other get different colours and icons`() = runTest {
        repeat(200) { seed ->
            val store = Store(listOf(food, netflix))
            val resolver = resolverFor(store, seed)

            val first = resolver.resolve("Food and Drinks", current = null, createIfMissing = true)!!
            val second = resolver.resolve("Alcohol", current = null, createIfMissing = true)!!

            first.id shouldNotBe second.id
            first.icon?.id shouldNotBe second.icon?.id
            val hues = listOf(first, second).map { PlannedPaymentCategoryStyle.hueOf(it.color.value)!! }
            PlannedPaymentCategoryStyle.hueDistance(hues[0], hues[1]) shouldBeGreaterThanOrEqual 40f
        }
    }

    @Test
    fun `tapping Set twice at once creates the category only once`() = runTest {
        val store = Store(listOf(food))
        val resolver = resolverFor(store)

        val results = (1..5).map {
            async { resolver.resolve("Gym", current = null, createIfMissing = true) }
        }.awaitAll()

        store.created.size shouldBe 1
        results.map { it!!.id }.toSet().size shouldBe 1
    }

    @Test
    fun `two editors saving different payments at once do not clash`() = runTest {
        val store = Store(listOf(food))
        val a = resolverFor(store, 1)
        val b = resolverFor(store, 2)

        val results = listOf(
            async { a.resolve("Alcohol", current = null, createIfMissing = true) },
            async { b.resolve("Netflix", current = null, createIfMissing = true) },
        ).awaitAll()

        store.created.size shouldBe 2
        results[0]!!.id shouldNotBe results[1]!!.id
        results[0]!!.icon?.id shouldNotBe results[1]!!.icon?.id
    }

    @Test
    fun `an existing category with the same name is reused whatever the case`() = runTest {
        val store = Store(listOf(food, netflix))

        resolverFor(store).resolve("NETFLIX", current = food, createIfMissing = true) shouldBe netflix
        store.created.size shouldBe 0
    }

    @Test
    fun `income does not reuse an expense category with the same title`() = runTest {
        val store = Store(listOf(netflix))
        val resolver = resolverFor(store)
        val income = resolver.resolve(
            "Netflix", current = netflix, createIfMissing = true, type = TransactionType.INCOME,
        )!!

        income.id shouldNotBe netflix.id
        income.type shouldBe CategoryType.INCOME
        store.created.single().type shouldBe CategoryType.INCOME
        resolver.resolve(
            "NETFLIX", current = null, createIfMissing = true, type = TransactionType.INCOME,
        ) shouldBe income
        store.created.size shouldBe 1
    }

    @Test
    fun `changing to income while editing never keeps an expense category`() = runTest {
        val store = Store(listOf(netflix))
        resolverFor(store).resolve(
            "Salary", current = netflix, createIfMissing = false, type = TransactionType.INCOME,
        ) shouldBe null
        store.created.size shouldBe 0
    }

    @Test
    fun `a half typed name while editing creates nothing and keeps the current category`() = runTest {
        val store = Store(listOf(food, netflix))

        resolverFor(store).resolve("Ren", current = netflix, createIfMissing = false) shouldBe netflix
        store.created.size shouldBe 0
    }

    @Test
    fun `a planned payment without a name has no category`() = runTest {
        val store = Store(listOf(food))

        resolverFor(store).resolve("   ", current = food, createIfMissing = true) shouldBe null
        resolverFor(store).resolve(null, current = food, createIfMissing = true) shouldBe null
        store.created.size shouldBe 0
    }

    @Test
    fun `a failed category creation keeps the current category instead of crashing`() = runTest {
        val store = Store(emptyList())
        coEvery { store.creator.createCategory(any(), any()) } returns Unit

        resolverFor(store).resolve("Rent", current = netflix, createIfMissing = true) shouldBe netflix
    }

    @Test
    fun `an unusual name is kept exactly as typed`() = runTest {
        val store = Store(listOf(food))
        val name = "Mom's \"Gym\" 💪 – 50% off & more"

        resolverFor(store).resolve(name, current = null, createIfMissing = true)!!.name.value shouldBe name
    }
}
