package com.ivy.planned.edit

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.random.Random

data class CategoryStyle(val color: Color, val icon: String)

/**
 * Picks a random colour and icon for the category of a new planned payment, steering away from
 * the ones other categories already use so the slices of the Home pie chart stay distinguishable.
 */
internal object PlannedPaymentCategoryStyle {
    // Icons of the app's own icon picker that have a drawable in every size
    val ICONS = listOf(
        "account", "category", "cash", "bank", "revolut", "clothes2", "clothes", "family", "star",
        "education", "fitness", "loan", "orderfood", "orderfood2", "pet", "restaurant",
        "selfdevelopment", "work", "vehicle", "atom", "bills", "birthday", "calculator", "camera",
        "chemistry", "coffee", "connect", "dna", "doctor", "document", "drink", "farmacy",
        "fingerprint", "fishfood", "food2", "fooddrink", "furniture", "gambling", "game", "gears",
        "gift", "groceries", "hairdresser", "health", "hike", "house", "insurance", "label", "leaf",
        "location", "makeup", "music", "notice", "people", "plant", "programming", "relationship",
        "rocket", "safe", "sail", "server", "shopping2", "shopping", "sports", "stats", "tools",
        "transport", "travel", "trees", "zeus", "calendar", "crown", "diamond", "palette",
    )

    private const val FULL_CIRCLE = 360f
    private const val WIDE_APART = 40f
    private const val MIN_APART = 4f
    private const val ATTEMPTS = 60

    fun pick(
        usedColors: Collection<Int>,
        usedIcons: Collection<String?>,
        random: Random = Random,
    ): CategoryStyle = CategoryStyle(
        color = pickColor(usedColors, random),
        icon = pickIcon(usedIcons, random),
    )

    fun pickIcon(usedIcons: Collection<String?>, random: Random = Random): String {
        val used = usedIcons.filterNotNull().toSet()
        val free = ICONS.filter { it !in used }
        return (free.ifEmpty { ICONS }).random(random)
    }

    /**
     * Random hue at least [WIDE_APART] degrees from every colour in use. When the colour wheel is
     * crowded the required distance is halved until something fits, so a pick always succeeds.
     */
    fun pickColor(usedColors: Collection<Int>, random: Random = Random): Color {
        val usedHues = usedColors.mapNotNull { hueOf(it) }

        var apart = WIDE_APART
        while (apart >= MIN_APART) {
            repeat(ATTEMPTS) {
                val hue = random.nextFloat() * FULL_CIRCLE
                if (usedHues.all { hueDistance(hue, it) >= apart }) return colorOf(hue, random)
            }
            apart /= 2f
        }

        // Even the smallest gap was unreachable: take the hue farthest from all those in use
        val hue = (0 until FULL_CIRCLE.toInt()).maxBy { candidate ->
            usedHues.minOfOrNull { hueDistance(candidate.toFloat(), it) } ?: FULL_CIRCLE
        }
        return colorOf(hue.toFloat(), random)
    }

    private fun colorOf(hue: Float, random: Random): Color = Color.hsv(
        hue = hue % FULL_CIRCLE,
        saturation = 0.55f + random.nextFloat() * 0.2f,
        value = 0.8f + random.nextFloat() * 0.15f,
    )

    /** Hue of a colour, or null for greys that have no meaningful hue to clash with. */
    internal fun hueOf(argb: Int): Float? {
        val r = (argb shr 16 and 0xFF) / 255f
        val g = (argb shr 8 and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val delta = max - minOf(r, g, b)
        if (max == 0f || delta / max < 0.15f) return null

        val sector = when (max) {
            r -> ((g - b) / delta) % 6f
            g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        }
        return ((sector * 60f) + FULL_CIRCLE) % FULL_CIRCLE
    }

    internal fun hueDistance(a: Float, b: Float): Float {
        val diff = abs(a - b) % FULL_CIRCLE
        return minOf(diff, FULL_CIRCLE - diff)
    }
}
