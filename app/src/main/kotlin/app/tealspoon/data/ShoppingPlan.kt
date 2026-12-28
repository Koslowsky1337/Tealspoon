package app.tealspoon.data

import app.tealspoon.core.Aisle
import app.tealspoon.core.Need

/** Übersetzt geplante Einträge in einzelne Zutaten. Rezepte werden zerlegt, Gelöschtes steht mit seinem Namen da. */
object ShoppingPlan {
    fun needs(entries: List<DiaryEntry>, products: List<Product>, recipes: List<RecipeWithItems>): List<Need> {
        val byId = products.associateBy { it.id }
        val recipeById = recipes.associateBy { it.recipe.id }
        fun need(p: Product, amount: Double) = Need(p.id, p.name, amount, p.unit, p.shelf, p.packaging)
        // Ohne Produkt gibt es keine Nummer. Eine negative aus dem Namen fasst gleiche Einträge zusammen.
        fun unknown(e: DiaryEntry) = Need(-1L - (e.name + e.unit).hashCode().toLong().and(0xFFFFFFFFL), e.name, e.amount, e.unit, Aisle.OTHER)

        // Ein Schnelleintrag wie "Kantine" ist nichts, was man einkauft.
        return entries.filter { !it.quick }.flatMap { e ->
            val recipe = e.recipeId?.let(recipeById::get)
            val product = e.productId?.let(byId::get)
            when {
                product != null -> listOf(need(product, e.amount))
                recipe != null -> {
                    val f = share(e, recipe)
                    recipe.items.mapNotNull { i -> byId[i.productId]?.let { need(it, i.amount * f) } }.ifEmpty { listOf(unknown(e)) }
                }
                else -> listOf(unknown(e))
            }
        }
    }

    /** Welcher Anteil des ganzen Rezepts ist geplant? Bei Gramm zählt das Endgewicht, ersatzweise die Summe der Zutaten. */
    private fun share(e: DiaryEntry, r: RecipeWithItems): Double {
        if (e.unit == "Portion") return e.amount / r.recipe.portions.coerceAtLeast(1)
        val weight = r.recipe.cookedWeight?.takeIf { it > 0 } ?: r.items.sumOf { it.amount }
        return if (weight > 0) e.amount / weight else 0.0
    }
}
