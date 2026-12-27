package app.tealspoon.ui

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Die Lebensmittelbilder (Fluent Emoji, Microsoft, MIT-Lizenz). Gelesen wird erst, wenn das erste gebraucht wird. */
object FoodPictures {
    private var lines: Map<String, String>? = null
    private val ready = mutableMapOf<String, ImageVector?>()

    @Synchronized
    fun get(context: Context, name: String): ImageVector? = ready.getOrPut(name) {
        val all = lines ?: context.assets.open("food_icons.tsv").bufferedReader().useLines { l -> l.associateBy { it.substringBefore('\t') } }.also { lines = it }
        all[name]?.let { runCatching { build(name, it) }.getOrNull() }
    }

    private fun build(name: String, line: String): ImageVector {
        val b = ImageVector.Builder(name, 32.dp, 32.dp, 32f, 32f)
        line.split('\t').drop(1).forEach { shape ->
            val (color, alpha, rule, path) = shape.split('|', limit = 4)
            b.addPath(
                addPathNodes(path), pathFillType = if (rule == "evenodd") PathFillType.EvenOdd else PathFillType.NonZero,
                fill = SolidColor(Color(0xFF000000 or color.toLong(16))), fillAlpha = alpha.toFloat(),
            )
        }
        return b.build()
    }
}
