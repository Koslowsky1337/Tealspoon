package app.tealspoon.data

import app.tealspoon.core.Barcode
import app.tealspoon.core.Nutrition
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SharedItem(
    val amount: Double, val name: String, val brand: String = "", val packaging: String = "", val unit: String = "g", val nutrition: Nutrition,
    val source: String = Source.OWN, val barcode: String? = null, val blsCode: String? = null, val servingSize: Double? = null,
    val imageUrl: String? = null, val aisle: String? = null, val hints: String? = null,
)

/** Ein Rezept zum Verschicken, mit allen Zutaten und ihren Werten. tealspoon ist die Version des Formats. */
@Serializable
data class SharedRecipe(val tealspoon: Int, val name: String, val portions: Int, val cookedWeight: Double? = null, val steps: String = "", val items: List<SharedItem>)

object RecipeFile {
    const val TYPE = "application/json"
    /** Mehr hat kein Rezept. Größere Dateien liest die App gar nicht erst. */
    const val MAX_BYTES = 1_000_000
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun write(r: Recipe, items: List<RecipeItem>, products: Map<Long, Product>): String = json.encodeToString(
        SharedRecipe(
            1, r.name, r.portions, r.cookedWeight, r.steps,
            items.mapNotNull { i ->
                products[i.productId]?.let { p ->
                    SharedItem(i.amount, p.name, p.brand, p.packaging, p.unit, p.nutrition, p.source, p.barcode, p.blsCode, p.servingSize, p.imageUrl, p.aisle, p.hints)
                }
            },
        ),
    )

    fun fileName(recipe: String): String {
        val clean = recipe.map { if (it.isLetterOrDigit() || it == '-') it else ' ' }.joinToString("").replace(Regex(" +"), " ").trim().take(60)
        return "Rezept ${clean.ifEmpty { "Tealspoon" }}.json"
    }

    /** Liest eine fremde Datei. Alles wird geprüft, denn sie kann von irgendwoher kommen. null: kein brauchbares Rezept. */
    fun read(text: String): SharedRecipe? {
        val r = runCatching { json.decodeFromString<SharedRecipe>(text) }.getOrNull() ?: return null
        if (r.tealspoon != 1 || r.name.isBlank() || r.items.isEmpty() || r.items.size > 100 || !r.items.all(::fine)) return null
        return r.copy(
            name = line(r.name, 80), portions = r.portions.coerceIn(1, 50), cookedWeight = r.cookedWeight?.takeIf { it in 1.0..100_000.0 }, steps = r.steps.take(10_000),
            items = r.items.map { i ->
                val barcode = i.barcode?.takeIf { i.source == Source.OFF && Barcode.isValid(it) }
                val bls = i.blsCode?.takeIf { i.source == Source.BLS && it.matches(Regex("[A-Z][0-9]{6}")) }
                i.copy(
                    name = line(i.name, 80), brand = line(i.brand, 60), packaging = line(i.packaging, 40), unit = if (i.unit == "ml") "ml" else "g",
                    source = if (barcode != null) Source.OFF else if (bls != null) Source.BLS else Source.OWN, barcode = barcode, blsCode = bls,
                    servingSize = i.servingSize?.takeIf { it in 0.1..10_000.0 }, hints = i.hints?.take(500),
                    imageUrl = i.imageUrl?.takeIf { it.length < 300 && Regex("https://([a-z0-9-]+\\.)*openfoodfacts\\.org/.+").matches(it) },
                )
            },
        )
    }

    private fun line(s: String, max: Int) = s.replace(Regex("\\s+"), " ").trim().take(max)

    private fun fine(i: SharedItem): Boolean {
        val n = i.nutrition
        return i.name.isNotBlank() && i.amount in 0.0..100_000.0 && n.kcal in 0.0..905.0 &&
            listOf(n.protein, n.fat, n.carbs, n.satFat, n.sugar, n.fiber, n.salt).all { it == null || it in 0.0..100.0 }
    }
}
