package app.tealspoon.core

import kotlin.math.ceil

/** Abteilungen im Supermarkt, in der Reihenfolge eines üblichen Einkaufs. */
enum class Aisle(val label: String) {
    PRODUCE("Obst und Gemüse"),
    BREAD("Brot und Backwaren"),
    MEAT("Fleisch, Wurst und Fisch"),
    CHILLED("Kühlregal"),
    PANTRY("Vorratsregal"),
    SPICE("Öle, Soßen und Gewürze"),
    SNACKS("Süßes und Snacks"),
    DRINKS("Getränke"),
    FROZEN("Tiefkühl"),
    OTHER("Sonstiges");

    companion object {
        /** Aus dem Code des Bundeslebensmittelschlüssels. */
        fun ofBls(code: String, name: String = ""): Aisle = when {
            "tiefgefroren" in name || "tiefgekühlt" in name -> FROZEN
            code.startsWith("E1") -> CHILLED // Eier
            else -> when (code.firstOrNull()) {
                'F', 'G', 'K' -> PRODUCE
                'B', 'D' -> BREAD
                'T', 'U', 'V', 'W' -> MEAT
                'M' -> CHILLED
                'C', 'E', 'H' -> PANTRY
                'Q', 'R' -> SPICE
                'S' -> SNACKS
                'N', 'P' -> DRINKS
                else -> OTHER
            }
        }

        private val byTag: List<Pair<Aisle, Set<String>>> = listOf(
            FROZEN to setOf("en:frozen-foods", "en:frozen-desserts", "en:ice-creams-and-sorbets"),
            CHILLED to setOf(
                "en:dairies", "en:cheeses", "en:yogurts", "en:milks", "en:butters", "en:eggs", "en:fermented-milk-products", "en:dairy-desserts",
                "en:milk-substitutes", "en:plant-based-milk-alternatives", "en:dairy-substitutes", "en:tofu", "en:fresh-pastas",
            ),
            MEAT to setOf("en:meats", "en:meats-and-their-products", "en:sausages", "en:prepared-meats", "en:fishes", "en:seafood", "en:fishes-and-their-products", "en:meat-alternatives", "en:meat-analogues"),
            SNACKS to setOf("en:snacks", "en:sweet-snacks", "en:salty-snacks", "en:chocolates", "en:confectioneries", "en:biscuits-and-cakes", "en:bars", "en:protein-bars"),
            SPICE to setOf("en:condiments", "en:sauces", "en:spices", "en:vegetable-oils", "en:vegetable-fats", "en:olive-oils", "en:vinegars", "en:salts"),
            BREAD to setOf("en:breads", "en:crispbreads", "en:rusks"),
            PANTRY to setOf(
                "en:canned-foods", "en:canned-vegetables", "en:cereals-and-potatoes", "en:cereals-and-their-products", "en:breakfast-cereals", "en:pastas", "en:rices", "en:legumes",
                "en:legumes-and-their-products", "en:flours", "en:nuts", "en:spreads", "en:honeys", "en:sweeteners", "en:tomato-purees", "en:meals", "en:dietary-supplements",
            ),
            PRODUCE to setOf("en:fresh-fruits", "en:fresh-vegetables", "en:fruits", "en:vegetables", "en:fresh-foods"),
            DRINKS to setOf("en:beverages", "en:waters", "en:sodas", "en:juices-and-nectars", "en:coffees", "en:teas", "en:alcoholic-beverages"),
            PANTRY to setOf("en:plant-based-foods", "en:vegetables-based-foods", "en:fruits-and-vegetables-based-foods"),
        )

        /** Aus den Kategorien von Open Food Facts. Die genauere Gruppe steht jeweils weiter oben. */
        fun ofTags(tags: Collection<String>): Aisle? {
            val set = tags.toSet()
            return byTag.firstOrNull { (_, keys) -> keys.any { it in set } }?.first
        }

        fun byName(name: String?): Aisle? = entries.firstOrNull { it.name == name }
    }
}

/** Ein Bedarf aus dem Essensplan: ein Produkt mit Menge in g oder ml. */
data class Need(val productId: Long, val name: String, val amount: Double, val unit: String, val aisle: Aisle, val packaging: String = "")

data class ShoppingItem(val productId: Long, val name: String, val amount: Double, val unit: String, val aisle: Aisle, val packs: Int?)

object Shopping {
    /** Gleiche Produkte zusammenzählen, nach Abteilung und Name sortieren. */
    fun build(needs: List<Need>): List<ShoppingItem> = needs.groupBy { it.productId }.map { (id, list) ->
        val first = list.first()
        val sum = list.sumOf { it.amount }
        val size = packSize(first.packaging, first.unit)
        ShoppingItem(id, cleanName(first.name), sum, first.unit, first.aisle, size?.let { ceil(sum / it - 0.001).toInt().coerceAtLeast(1) })
    }.sortedWith(compareBy({ it.aisle.ordinal }, { it.name.lowercase() }))

    /** Einfacher Text für Notizen oder einen Chat. */
    fun text(title: String, items: List<ShoppingItem>): String = buildString {
        append(title)
        items.groupBy { it.aisle }.forEach { (aisle, list) ->
            append("\n\n").append(aisle.label)
            list.forEach { append("\n- ").append(line(it)) }
        }
        append("\n")
    }

    fun line(i: ShoppingItem): String = "${i.name}, ${amount(i.amount, i.unit)}" + when (i.packs) {
        null -> ""
        1 -> " (1 Packung)"
        else -> " (${i.packs} Packungen)"
    }

    /** 1.250 g wird 1,25 kg. Kleine Mengen auf ganze Gramm aufgerundet. */
    fun amount(v: Double, unit: String): String {
        if (v <= 0) return "Menge fehlt"
        if (unit == "Portion") return if (v <= 1) "1 Portion" else "${ceil(v - 0.001).toLong()} Portionen"
        val whole = ceil(v - 0.001).toLong().coerceAtLeast(1)
        if (whole < 1000) return "$whole $unit"
        val big = if (unit == "ml") "l" else "kg"
        val hundredths = ceil(whole / 10.0 - 0.001).toLong()
        val rest = (hundredths % 100).toString().padStart(2, '0').trimEnd('0')
        return "${hundredths / 100}${if (rest.isEmpty()) "" else ",$rest"} $big"
    }

    /** Packungsgröße in g oder ml aus Angaben wie "500 g", "1,5 l" oder "6 x 0,5 l". */
    fun packSize(text: String, unit: String): Double? {
        val m = Regex("""(?:(\d+)\s*[x×]\s*)?(\d+(?:[.,]\d+)?)\s*(kg|g|ml|cl|dl|l)\b""", RegexOption.IGNORE_CASE).find(text) ?: return null
        val count = m.groupValues[1].toDoubleOrNull() ?: 1.0
        val value = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return null
        val (factor, base) = when (m.groupValues[3].lowercase()) {
            "kg" -> 1000.0 to "g"
            "g" -> 1.0 to "g"
            "l" -> 1000.0 to "ml"
            "dl" -> 100.0 to "ml"
            "cl" -> 10.0 to "ml"
            else -> 1.0 to "ml"
        }
        return (count * value * factor).takeIf { base == unit && it > 0 }
    }

    /** Eingekauft wird immer roh, das Wort ist auf der Liste überflüssig. */
    private fun cleanName(name: String) = name.removeSuffix(" roh").removeSuffix(" trocken").removeSuffix(",").trim()
}
