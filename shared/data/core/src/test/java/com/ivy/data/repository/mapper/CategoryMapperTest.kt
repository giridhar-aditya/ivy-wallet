package com.ivy.data.repository.mapper

import com.ivy.data.db.entity.CategoryEntity
import com.ivy.data.model.CategoryId
import com.ivy.data.model.CategoryType
import kotlinx.serialization.json.Json
import com.ivy.data.model.primitive.ColorInt
import com.ivy.data.model.primitive.NotBlankTrimmedString
import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Test
import java.util.UUID

class CategoryMapperTest {
    private lateinit var mapper: CategoryMapper

    @Before
    fun setup() {
        mapper = CategoryMapper()
    }

    @Test
    fun `maps domain to entity`() {
        // given
        val category = com.ivy.data.model.Category(
            name = NotBlankTrimmedString.unsafe("Home"),
            color = ColorInt(42),
            icon = null,
            orderNum = 1.0,
            id = CategoryId
        )

        // when
        val res = with(mapper) { category.toEntity() }

        // then
        res shouldBe CategoryEntity(
            name = "Home",
            color = 42,
            icon = null,
            orderNum = 1.0,
            isSynced = true,
            isDeleted = false,
            id = CategoryId.value
        )
    }

    @Test
    fun `maps entity to domain - valid entity`() {
        // when
        val res = with(mapper) { ValidEntity.toDomain() }

        // then
        res.shouldBeRight() shouldBe com.ivy.data.model.Category(
            name = NotBlankTrimmedString.unsafe("Home"),
            color = ColorInt(42),
            icon = null,
            orderNum = 1.0,
            id = CategoryId
        )
    }

    @Test
    fun `maps entity to domain - name missing`() {
        // given
        val corruptedEntity = ValidEntity.copy(name = "")

        // when
        val res = with(mapper) { corruptedEntity.toDomain() }

        // then
        res.shouldBeLeft()
    }

    @Test
    fun `maps entity to domain - deleted categories are not valid`() {
        // given
        val corruptedEntity = ValidEntity.copy(isDeleted = true)

        // when
        val res = with(mapper) { corruptedEntity.toDomain() }

        // then
        res.shouldBeLeft()
    }

    @Test
    fun `maps entity to domain - missing icon is okay`() {
        // given
        val missingIconEntity = ValidEntity.copy(icon = null)

        // when
        val res = with(mapper) { missingIconEntity.toDomain() }

        // then
        res.shouldBeRight()
    }

    @Test
    fun `maps entity to domain - invalid icon is okay`() {
        // given
        val invalidIconEntity = ValidEntity.copy(icon = "invalid icon")

        // when
        val result = with(mapper) { invalidIconEntity.toDomain() }

        // then
        result.shouldBeRight()
    }

    @Test
    fun `category type survives persistence and backup round trips`() {
        CategoryType.entries.forEach { type ->
            val entity = ValidEntity.copy(type = type)
            val domain = with(mapper) { entity.toDomain() }.shouldBeRight()
            domain.type shouldBe type
            val saved = with(mapper) { domain.toEntity() }
            saved.type shouldBe type
            Json.decodeFromString<CategoryEntity>(
                Json.encodeToString(CategoryEntity.serializer(), saved)
            ).type shouldBe type
        }
    }

    @Test
    fun `old backup categories without a type restore as expense`() {
        Json.decodeFromString<CategoryEntity>(
            """{"name":"Home","color":42,"id":"${CategoryId.value}"}"""
        ).type shouldBe CategoryType.EXPENSE
    }

    companion object {
        val CategoryId = CategoryId(UUID.randomUUID())

        val ValidEntity = CategoryEntity(
            name = "Home",
            color = 42,
            icon = null,
            orderNum = 1.0,
            isSynced = true,
            isDeleted = false,
            id = CategoryId.value
        )
    }
}
