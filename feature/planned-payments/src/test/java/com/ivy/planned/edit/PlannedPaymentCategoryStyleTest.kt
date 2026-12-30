package com.ivy.planned.edit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import org.junit.Test
import kotlin.random.Random

class PlannedPaymentCategoryStyleTest {
    private val style = PlannedPaymentCategoryStyle

    private fun hue(argb: Int) = style.hueOf(argb)!!

    @Test
    fun `every icon is unique and a plain lowercase drawable name`() {
        style.ICONS shouldHaveSize style.ICONS.toSet().size
        style.ICONS.all { it.matches(Regex("[a-z0-9]+")) } shouldBe true
    }

    @Test
    fun `two planned payments never come out looking the same`() {
        // many random seeds, because the original bug was an unlucky collision
        repeat(500) { seed ->
            val random = Random(seed)
            val used = mutableListOf<Int>()
            val icons = mutableListOf<String>()
            repeat(2) {
                val picked = style.pick(used, icons, random)
                used += picked.color.toArgb()
                icons += picked.icon
            }

            icons.toSet().size shouldBe 2
            style.hueDistance(hue(used[0]), hue(used[1])) shouldBeGreaterThanOrEqual 40f
        }
    }

    @Test
    fun `a new colour keeps away from the colours other categories already use`() {
        val crowded = listOf(
            0xFFE53935.toInt(), 0xFF43A047.toInt(), 0xFF1E88E5.toInt(), 0xFFFDD835.toInt(),
        )
        repeat(300) { seed ->
            val color = style.pickColor(crowded, Random(seed)).toArgb()
            crowded.forEach { style.hueDistance(hue(color), hue(it)) shouldBeGreaterThanOrEqual 40f }
        }
    }

    @Test
    fun `greys do not block any hue`() {
        val greys = listOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF808080.toInt())
        style.hueOf(greys[0]) shouldBe null
        style.hueOf(greys[1]) shouldBe null
        style.hueOf(greys[2]) shouldBe null
        style.pickColor(greys, Random(1)).toArgb() shouldNotBe 0
    }

    @Test
    fun `a full colour wheel still gives a colour and as far apart as possible`() {
        // a category on every 10 degrees of the wheel: nothing is 40 degrees away
        val everyTen = (0 until 36).map { Color.hsv(it * 10f, 0.8f, 0.9f).toArgb() }
        val color = style.pickColor(everyTen, Random(7)).toArgb()

        val nearest = everyTen.minOf { style.hueDistance(hue(color), hue(it)) }
        nearest shouldBeGreaterThanOrEqual 4f
    }

    @Test
    fun `icons already used are avoided until every icon is taken`() {
        val almostAll = style.ICONS.drop(1)
        repeat(50) { style.pickIcon(almostAll, Random(it)) shouldBe style.ICONS.first() }

        // everything taken, and unknown / missing icons among the used ones, must not crash
        style.ICONS shouldContain style.pickIcon(style.ICONS + listOf(null, "unknown"), Random(3))
    }

    @Test
    fun `hue maths handles wrap-around`() {
        style.hueDistance(350f, 10f) shouldBe 20f
        style.hueDistance(0f, 180f) shouldBe 180f
        style.hueDistance(90f, 90f) shouldBe 0f
        hue(0xFFFF0000.toInt()) shouldBe 0f
        hue(0xFF00FF00.toInt()) shouldBe 120f
        hue(0xFF0000FF.toInt()) shouldBe 240f
        hue(0xFFFF00FF.toInt()) shouldBe 300f
    }
}
