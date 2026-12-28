package app.tealspoon.data

import android.content.Context
import app.tealspoon.core.Nutrition
import java.text.Normalizer
import java.util.Locale

/**
 * Ein Eintrag aus dem Bundeslebensmittelschlüssel 4.0 (Max Rubner-Institut, 2025), aufbereitet mit tools/bls_aufraeumen.py.
 * state sagt, wie das Lebensmittel gewogen wird: roh, gekocht, gebraten. Leer, wenn es nur eine Form gibt.
 */
data class BlsFood(val code: String, val base: String, val state: String, val also: String, val nutrition: Nutrition, val name: String = base)

/** Ein Lebensmittel mit allen Formen, die erste ist die übliche. */
class BlsGroup(val name: String, val foods: List<BlsFood>) {
    val first: BlsFood get() = foods.first()
    val states: List<String> get() = if (foods.size > 1) foods.map { it.state } else emptyList()

    private val key = searchKey(name)
    private val more = searchKey(foods.joinToString(" ") { it.also + " " + it.state })
    private val words = name.split(' ', ',', '/', '(', ')').map(::searchKey).filter { it.isNotEmpty() }
    /** Wortanfänge aneinandergereiht: "Reis, Vollkorn" beginnt auch mit "reisvollkorn". */
    private val starts = words.runningReduce { a, b -> a + b }.toSet()

    fun has(word: String) = word in key || word in more

    /** Kleiner ist besser: genau dieses Lebensmittel vor Unterarten, Zutaten vor Gebäck und Fertigem. */
    fun rank(word: String): Int {
        val fit = when {
            word in starts || "${word}n" == words.first() || "${word}en" == words.first() -> 0
            words.first().endsWith(word) -> 1
            word in words -> 2
            key.startsWith(word) -> 3
            word in key -> 4
            else -> 6
        }
        return fit + when (first.code.first()) { 'X', 'Y', 'D', 'W' -> 1; else -> 0 }
    }
}

/** "Hafer Flocken" und "Haferflocken" sollen dasselbe finden: ohne Leerzeichen, Umlaute und Satzzeichen. */
fun searchKey(s: String): String = Normalizer.normalize(s.lowercase(Locale.GERMANY).replace("ß", "ss"), Normalizer.Form.NFD)
    .filter { it in 'a'..'z' || it in '0'..'9' }

class Bls(private val context: Context) {
    private val foods: List<BlsGroup> by lazy {
        context.assets.open("bls.tsv").bufferedReader().useLines { lines -> group(lines.mapNotNull(::parse).toList()) }
    }

    private val codes: Map<String, BlsFood> by lazy { foods.flatMap { it.foods }.associateBy { it.code } }

    fun byCode(code: String): BlsFood? = codes[code]

    fun search(query: String, limit: Int = 60): List<BlsGroup> = search(foods, query, limit)

    companion object {
        fun parse(line: String): BlsFood? {
            val f = line.split('\t')
            if (f.size != 12) return null
            fun n(i: Int) = f[i].toDoubleOrNull()
            return BlsFood(f[0], f[1], f[2], f[3], Nutrition(n(4) ?: return null, n(5) ?: return null, n(6), n(7), n(8), n(9), n(10), n(11)))
        }

        /** Gibt es mehrere Formen, steht die gewählte mit im Namen: "Reis, weiß, gekocht". */
        fun group(foods: List<BlsFood>): List<BlsGroup> = foods.groupBy { it.base }.map { (base, l) ->
            BlsGroup(base, l.map { f -> if (l.size == 1 || f.state == "wie gekauft") f else f.copy(name = "$base, ${f.state}") })
        }

        /** Alltagswörter, die in der Liste anders heißen. */
        private val ALSO = mapOf(
            "pasta" to "Nudeln", "spaghetti" to "Nudeln", "penne" to "Nudeln", "fusilli" to "Nudeln", "makkaroni" to "Nudeln", "hack" to "Hackfleisch", "gehacktes" to "Hackfleisch",
            "tortilla" to "Wrap", "semmel" to "Brötchen", "schlagsahne" to "Sahne", "vollmilch" to "Milch 3,5", "hüttenkäse" to "Körniger Frischkäse", "peperoni" to "Chilischote", "spezi" to "Cola-Orangen-Mix", "sprudel" to "Mineralwasser", "wasser" to "Mineralwasser",
            "eier" to "Ei", "mehl" to "Weizenmehl 405", "käse" to "Gouda", "quark" to "Magerquark", "hähnchen" to "Hähnchenbrustfilet", "schnitzel" to "Schweineschnitzel", "bohnen" to "Grüne Bohnen", "pizza" to "Pizza Margherita", "bier" to "Pilsner Bier", "wein" to "Weißwein",
        ).mapKeys { searchKey(it.key) }

        /** Alle Wörter müssen vorkommen. Erst passende Zutaten, kurze Namen zuerst. */
        fun search(foods: List<BlsGroup>, query: String, limit: Int): List<BlsGroup> {
            val words = keys(query)
            if (words.isEmpty() || words.sumOf { it.length } < 2) return emptyList()
            val direct = find(foods, words)
            val also = if (words.any { it in ALSO }) find(foods, words.flatMap { w -> ALSO[w]?.let(::keys) ?: listOf(w) }).filter { it.rank(keys(ALSO[words.first()] ?: query).first()) < 2 } else emptyList()
            // Mehrzahl: Bei "Tomaten" soll "Tomate" vor "Tomaten, geschält" stehen.
            val singular = listOf("n", "en", "e", "s").filter { words.first().length > 4 && words.first().endsWith(it) }
                .flatMap { end -> find(foods, listOf(words.first().removeSuffix(end)) + words.drop(1)).filter { it.rank(words.first().removeSuffix(end)) == 0 } }
            val exact = direct.filter { searchKey(it.name) == words.joinToString("") }
            return (exact + also + singular + direct).distinctBy { it.name }.take(limit)
        }

        private fun keys(text: String) = text.trim().split(Regex("\\s+")).map(::searchKey).filter { it.isNotEmpty() }

        private fun find(foods: List<BlsGroup>, words: List<String>): List<BlsGroup> = foods.filter { f -> words.all(f::has) }
            .sortedWith(compareBy({ it.rank(words.first()) }, { it.name.length }))
    }
}

/** Hauptgruppen des BLS: der erste Buchstabe des Codes. */
enum class FoodGroup(val letter: Char, val label: String) {
    BREAD('B', "Brot"), GRAIN('C', "Getreide"), CAKE('D', "Gebäck"), EGG_PASTA('E', "Eier und Nudeln"),
    FRUIT('F', "Obst"), VEGETABLE('G', "Gemüse"), LEGUME('H', "Hülsenfrüchte und Nüsse"), POTATO('K', "Kartoffeln und Pilze"),
    DAIRY('M', "Milchprodukte"), DRINK('N', "Getränke"), ALCOHOL('P', "Alkohol"), FAT('Q', "Öle und Fette"),
    SPICE('R', "Würzmittel"), SWEET('S', "Süßes"), FISH('T', "Fisch"), MEAT('U', "Fleisch"),
    POULTRY('V', "Wild und Geflügel"), SAUSAGE('W', "Wurst"), DISH_VEG('X', "Fertig gekauft"), DISH_MEAT('Y', "Fertig gekauft");

    companion object {
        fun of(code: String?): FoodGroup? = code?.firstOrNull()?.let { c -> entries.firstOrNull { it.letter == c } }
    }
}
