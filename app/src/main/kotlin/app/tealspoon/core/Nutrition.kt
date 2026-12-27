package app.tealspoon.core

import kotlin.math.abs
import kotlinx.serialization.Serializable

/** Nährwerte pro 100 g oder 100 ml. null bedeutet: keine Angabe. */
@Serializable
data class Nutrition(
    val kcal: Double,
    val protein: Double,
    val fat: Double? = null,
    val satFat: Double? = null,
    val carbs: Double? = null,
    val sugar: Double? = null,
    val fiber: Double? = null,
    val salt: Double? = null,
) {
    /** Unterscheiden sich zwei Angaben um mehr als Rundung? */
    fun differsFrom(other: Nutrition): Boolean = rows(this).zip(rows(other)).any { (a, b) -> a.changed(b) }

    companion object {
        fun rows(n: Nutrition): List<NutrientRow> = listOf(
            NutrientRow("Brennwert", n.kcal, "kcal", 0, 0.9),
            NutrientRow("Eiweiß", n.protein, "g", 1, 0.09),
            NutrientRow("Fett", n.fat, "g", 1, 0.09),
            NutrientRow("davon gesättigt", n.satFat, "g", 1, 0.09),
            NutrientRow("Kohlenhydrate", n.carbs, "g", 1, 0.09),
            NutrientRow("davon Zucker", n.sugar, "g", 1, 0.09),
            NutrientRow("Ballaststoffe", n.fiber, "g", 1, 0.09),
            NutrientRow("Salz", n.salt, "g", 2, 0.009),
        )
    }
}

data class NutrientRow(val label: String, val value: Double?, val unit: String, val digits: Int, val tolerance: Double) {
    fun changed(other: NutrientRow): Boolean {
        if (value == null || other.value == null) return value != other.value
        return abs(value - other.value) > tolerance
    }
}

/** Eine Zutat: Menge in g oder ml und Nährwerte pro 100. */
data class Portion(val amount: Double, val nutrition: Nutrition) {
    val kcal get() = amount / 100.0 * nutrition.kcal
    val protein get() = amount / 100.0 * nutrition.protein
    val fat get() = amount / 100.0 * (nutrition.fat ?: 0.0)
    val carbs get() = amount / 100.0 * (nutrition.carbs ?: 0.0)
    fun of(value: Double?): Double? = value?.let { amount / 100.0 * it }
}

/** Die letzten vier Werte fehlen auf manchen Packungen. null heißt: von keiner Zutat bekannt. */
data class Totals(
    val kcal: Double = 0.0, val protein: Double = 0.0, val fat: Double = 0.0, val carbs: Double = 0.0, val weight: Double = 0.0,
    val satFat: Double? = null, val sugar: Double? = null, val fiber: Double? = null, val salt: Double? = null,
) {
    operator fun div(n: Double) = times(1.0 / n)
    operator fun times(f: Double) = Totals(kcal * f, protein * f, fat * f, carbs * f, weight * f, satFat?.times(f), sugar?.times(f), fiber?.times(f), salt?.times(f))
}

object RecipeMath {
    fun total(items: List<Portion>): Totals = Totals(
        kcal = items.sumOf { it.kcal },
        protein = items.sumOf { it.protein },
        fat = items.sumOf { it.fat },
        carbs = items.sumOf { it.carbs },
        weight = items.sumOf { it.amount },
        satFat = sum(items) { it.satFat }, sugar = sum(items) { it.sugar }, fiber = sum(items) { it.fiber }, salt = sum(items) { it.salt },
    )

    private fun sum(items: List<Portion>, pick: (Nutrition) -> Double?): Double? =
        items.mapNotNull { it.of(pick(it.nutrition)) }.takeIf { it.isNotEmpty() }?.sum()

    fun perPortion(items: List<Portion>, portions: Int): Totals = total(items) / portions.coerceAtLeast(1).toDouble()

    /**
     * Pro 100 g fertiges Gericht. Beim Kochen verdampft Wasser oder kommt dazu, die Energie bleibt.
     * Deshalb zählt das gewogene Endgewicht, ersatzweise die Summe der Zutaten.
     */
    fun per100(items: List<Portion>, cookedWeight: Double?): Totals {
        val t = total(items)
        val w = cookedWeight?.takeIf { it > 0 } ?: t.weight
        return if (w <= 0) Totals() else t * (100.0 / w)
    }
}

object Barcode {
    /** Prüfziffer nach GS1 für EAN-8, UPC-A, EAN-13 und GTIN-14. */
    fun isValid(code: String): Boolean {
        if (code.length !in setOf(8, 12, 13, 14) || !code.all { it in '0'..'9' }) return false
        val digits = code.map { it - '0' }
        val sum = digits.dropLast(1).reversed().mapIndexed { i, d -> if (i % 2 == 0) d * 3 else d }.sum()
        return (10 - sum % 10) % 10 == digits.last()
    }

    /** UPC-A mit führender Null als EAN-13, damit dasselbe Produkt nicht doppelt landet. */
    fun normalize(raw: String): String {
        val c = raw.filter { it in '0'..'9' }
        return if (c.length == 12) "0$c" else c
    }
}
