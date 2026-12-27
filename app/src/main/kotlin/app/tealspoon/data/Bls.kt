package app.tealspoon.data

import android.content.Context
import app.tealspoon.core.Nutrition
import java.text.Normalizer
import java.util.Locale

/** Ein Lebensmittel aus dem Bundeslebensmittelschlüssel 4.0 (Max Rubner-Institut, 2025). */
data class BlsFood(val code: String, val name: String, val nutrition: Nutrition) {
    val key: String = searchKey(name)
    private val words = name.split(' ', ',', '/', '(', ')').map(::searchKey).filter { it.isNotEmpty() }
    /** Wortanfänge aneinandergereiht: "Hafer Flocken" beginnt auch mit "haferflocken". */
    private val starts = words.runningReduce { a, b -> a + b }.toSet()

    /** Kleiner ist besser: genau dieses Lebensmittel vor Unterarten, Grundzutaten vor Gerichten. */
    fun rank(word: String): Int {
        val fit = when {
            word in starts -> 0
            words.first().endsWith(word) -> 1
            word in words -> 2
            key.startsWith(word) -> 3
            else -> 4
        }
        return fit + when (code.first()) { 'X', 'Y' -> 3; 'D' -> 1; else -> 0 }
    }
}

/** "Hafer Flocken" und "Haferflocken" sollen dasselbe finden: ohne Leerzeichen, Umlaute und Satzzeichen. */
fun searchKey(s: String): String = Normalizer.normalize(s.lowercase(Locale.GERMANY).replace("ß", "ss"), Normalizer.Form.NFD)
    .filter { it in 'a'..'z' || it in '0'..'9' }

class Bls(private val context: Context) {
    private val foods: List<BlsFood> by lazy {
        context.assets.open("bls.tsv").bufferedReader().useLines { lines -> lines.mapNotNull(::parse).toList() }
    }

    fun search(query: String, limit: Int = 60): List<BlsFood> = search(foods, query, limit)

    companion object {
        fun parse(line: String): BlsFood? {
            val f = line.split('\t')
            if (f.size != 10) return null
            fun n(i: Int) = f[i].toDoubleOrNull()
            return BlsFood(f[0], f[1], Nutrition(n(2) ?: return null, n(3) ?: return null, n(4), n(5), n(6), n(7), n(8), n(9)))
        }

        /** Alltagswörter, die im BLS anders heißen. */
        private val ALSO = mapOf(
            "ei" to "Hühnerei", "eier" to "Hühnerei", "nudeln" to "Teigwaren", "pasta" to "Teigwaren", "spaghetti" to "Teigwaren",
            "zwiebel" to "Speisezwiebel", "zwiebeln" to "Speisezwiebel", "paprika" to "Gemüsepaprika", "quark" to "Speisequark",
            "magerquark" to "Speisequark Magerstufe", "rinderhack" to "Rind Hackfleisch", "rinderhackfleisch" to "Rind Hackfleisch",
            "hack" to "Hackfleisch", "mais" to "Zuckermais", "brokkoli" to "Broccoli",
        ).mapKeys { searchKey(it.key) }

        /** Alle Wörter müssen vorkommen. Erst passende Grundzutaten, Rohware vor Zubereitetem, kurze Namen zuerst. */
        fun search(foods: List<BlsFood>, query: String, limit: Int): List<BlsFood> {
            val words = keys(query)
            if (words.isEmpty() || words.sumOf { it.length } < 2) return emptyList()
            val direct = find(foods, words)
            val also = if (words.any { it in ALSO }) find(foods, words.flatMap { w -> ALSO[w]?.let(::keys) ?: listOf(w) }) else emptyList()
            // Mehrzahl: Bei "Tomaten" soll "Tomate roh" vor "Tomatenketchup" stehen.
            val singular = listOf("n", "en", "e", "s").filter { words.first().length > 4 && words.first().endsWith(it) }
                .flatMap { end -> find(foods, listOf(words.first().removeSuffix(end)) + words.drop(1)).filter { it.rank(words.first().removeSuffix(end)) == 0 } }
            return (also + singular + direct).distinctBy { it.code }.take(limit)
        }

        private fun keys(text: String) = text.trim().split(Regex("\\s+")).map(::searchKey).filter { it.isNotEmpty() }

        private fun find(foods: List<BlsFood>, words: List<String>): List<BlsFood> = foods.filter { f -> words.all { it in f.key } }
            .sortedWith(compareBy({ it.rank(words.first()) }, { if (it.key.endsWith("roh")) 0 else 1 }, { it.name.length }))
    }
}

/** Hauptgruppen des BLS: der erste Buchstabe des Codes. */
enum class FoodGroup(val letter: Char, val label: String) {
    BREAD('B', "Brot"), GRAIN('C', "Getreide"), CAKE('D', "Gebäck"), EGG_PASTA('E', "Eier und Nudeln"),
    FRUIT('F', "Obst"), VEGETABLE('G', "Gemüse"), LEGUME('H', "Hülsenfrüchte und Nüsse"), POTATO('K', "Kartoffeln und Pilze"),
    DAIRY('M', "Milchprodukte"), DRINK('N', "Getränke"), ALCOHOL('P', "Alkohol"), FAT('Q', "Öle und Fette"),
    SPICE('R', "Würzmittel"), SWEET('S', "Süßes"), FISH('T', "Fisch"), MEAT('U', "Fleisch"),
    POULTRY('V', "Wild und Geflügel"), SAUSAGE('W', "Wurst"), DISH_VEG('X', "Gerichte"), DISH_MEAT('Y', "Gerichte");

    companion object {
        fun of(code: String?): FoodGroup? = code?.firstOrNull()?.let { c -> entries.firstOrNull { it.letter == c } }
    }
}
