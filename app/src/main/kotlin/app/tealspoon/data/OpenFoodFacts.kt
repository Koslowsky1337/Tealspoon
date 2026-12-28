package app.tealspoon.data

import app.tealspoon.core.Aisle
import app.tealspoon.core.Nutrition
import app.tealspoon.core.Science
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Produktdaten von Open Food Facts. Fehlt kcal oder Eiweiß, muss der Nutzer die Packung ablesen. */
data class OffProduct(
    val barcode: String,
    val name: String,
    val brand: String,
    val packaging: String,
    val unit: String,
    val kcal: Double?,
    val protein: Double?,
    val fat: Double?,
    val satFat: Double?,
    val carbs: Double?,
    val sugar: Double?,
    val fiber: Double?,
    val salt: Double?,
    val servingSize: Double?,
    val imageUrl: String?,
    val aisle: Aisle? = null,
    /** Bezeichnung und deutsche Kategorienamen, das Genaueste zuerst. */
    val hints: List<String> = emptyList(),
) {
    val nutrition: Nutrition?
        get() = if (kcal == null || protein == null) null
        else Nutrition(kcal, protein, fat, satFat, carbs, sugar, fiber, salt)
}

sealed interface OffResult {
    data class Found(val product: OffProduct) : OffResult
    data object NotFound : OffResult
    data object Offline : OffResult
    data object Busy : OffResult
}

/**
 * Lesender Zugriff auf Open Food Facts. Regeln: eigener User-Agent, höchstens 15 Produktabfragen pro Minute.
 * Daten: Open Database License, Bilder: CC BY-SA. Beides wird in der App genannt.
 */
open class OpenFoodFacts(private val userAgent: String) {

    open suspend fun product(barcode: String): OffResult = withContext(Dispatchers.IO) {
        try {
            val c = open("https://world.openfoodfacts.org/api/v3/product/$barcode?lc=de&cc=de&fields=$FIELDS")
            try {
                when (val status = c.responseCode) {
                    200 -> c.inputStream.bufferedReader().use { OffParser.parse(barcode, it.readText()) }
                    404 -> OffResult.NotFound
                    429, in 500..599 -> OffResult.Busy
                    else -> throw IOException("HTTP $status")
                }
            } finally {
                c.disconnect()
            }
        } catch (_: IOException) {
            OffResult.Offline
        }
    }

    /** Lädt ein Produktbild. Gibt null zurück, wenn es nicht klappt. */
    open suspend fun image(url: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://images.openfoodfacts.")) return@withContext null
        try {
            val c = open(url)
            try {
                if (c.responseCode == 200 && c.contentLength <= 2_000_000) c.inputStream.use { it.readBytes() } else null
            } finally {
                c.disconnect()
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 15_000
        setRequestProperty("User-Agent", userAgent)
        setRequestProperty("Accept", "application/json, image/*")
    }

    companion object {
        const val FIELDS = "code,product_name,product_name_de,generic_name_de,brands,quantity,product_quantity_unit," +
            "serving_quantity,image_front_url,image_front_small_url,selected_images,nutriments,nutrition,categories_tags,categories_tags_de"
    }
}

object OffParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Versteht beide Formate: das klassische "nutriments" und das neue "nutrition" ab API 3.5. */
    fun parse(barcode: String, body: String): OffResult {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return OffResult.Busy
        val p = root["product"] as? JsonObject ?: return OffResult.NotFound
        if (p.isEmpty()) return OffResult.NotFound

        val old = p["nutriments"] as? JsonObject
        val set = (p["nutrition"] as? JsonObject)?.get("aggregated_set") as? JsonObject
        val per = set?.text("per")
        val new = (set?.get("nutrients") as? JsonObject)?.takeIf { per == "100g" || per == "100ml" }

        fun nutrient(id: String): Double? {
            (new?.get(id) as? JsonObject)?.let { n -> (n.number("value") ?: n.number("value_computed"))?.let { return it } }
            return old?.number("${id}_100g")
        }

        val kcal = nutrient("energy-kcal")
            ?: nutrient("energy-kj")?.let { it / Science.KJ_PER_KCAL }
            ?: nutrient("energy")?.let { it / Science.KJ_PER_KCAL }

        val quantity = p.text("quantity").orEmpty()
        val liquid = per == "100ml" || p.text("product_quantity_unit") == "ml" ||
            Regex("""\d\s*(ml|cl|dl|l)\b""", RegexOption.IGNORE_CASE).containsMatchIn(quantity)

        val image = p.text("image_front_url") ?: p.text("image_front_small_url")
            ?: (((p["selected_images"] as? JsonObject)?.get("front") as? JsonObject)?.get("display") as? JsonObject)
                ?.let { d -> d.text("de") ?: d.values.firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull } }

        val name = p.text("product_name_de") ?: p.text("product_name") ?: p.text("generic_name_de") ?: ""
        return OffResult.Found(
            OffProduct(
                barcode = barcode,
                name = name,
                brand = brand(p.text("brands").orEmpty(), name),
                packaging = quantity,
                unit = if (liquid) "ml" else "g",
                kcal = kcal?.takeIf { it in 0.0..950.0 },
                protein = nutrient("proteins")?.grams(),
                fat = nutrient("fat")?.grams(),
                satFat = nutrient("saturated-fat")?.grams(),
                carbs = nutrient("carbohydrates")?.grams(),
                sugar = nutrient("sugars")?.grams(),
                fiber = nutrient("fiber")?.grams(),
                salt = nutrient("salt")?.grams(),
                servingSize = p.number("serving_quantity")?.takeIf { it in 1.0..2000.0 },
                imageUrl = image,
                aisle = (p["categories_tags"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.let(Aisle::ofTags),
                hints = hints(p),
            ),
        )
    }

    /** Oft stehen Konzern und Marke nebeneinander: "Danone, Alpro". Es zählt die, die auch im Namen vorkommt. */
    private fun brand(brands: String, name: String): String {
        val all = brands.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return all.firstOrNull { name.contains(it, ignoreCase = true) } ?: all.firstOrNull().orEmpty()
    }

    /** Kategorien kommen vom Groben zum Feinen. Nicht übersetzte tragen ein Kürzel wie "en:" und fallen weg. */
    private fun hints(p: JsonObject): List<String> {
        val groups = (p["categories_tags_de"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty().asReversed().filter { ':' !in it }
        return (listOfNotNull(p.text("generic_name_de")) + groups).map { it.replace('|', ' ').trim().take(80) }.filter { it.isNotEmpty() }.distinct().take(10)
    }

    private fun Double.grams(): Double? = takeIf { it in 0.0..100.0 }

    private fun JsonObject.text(key: String): String? = when (val e: JsonElement? = this[key]) {
        is JsonPrimitive -> e.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        else -> null
    }

    private fun JsonObject.number(key: String): Double? = text(key)?.replace(',', '.')?.toDoubleOrNull()
}
