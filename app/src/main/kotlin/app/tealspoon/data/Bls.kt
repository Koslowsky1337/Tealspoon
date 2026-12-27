package app.tealspoon.data

import android.content.Context
import app.tealspoon.core.Nutrition
import java.text.Normalizer
import java.util.Locale

/** Ein Lebensmittel aus dem Bundeslebensmittelschlüssel 4.0 (Max Rubner-Institut, 2025). */
data class BlsFood(val code: String, val name: String, val nutrition: Nutrition) {
    val key: String = searchKey(name)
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

        /** Alle Wörter müssen vorkommen. Treffer am Anfang und kurze Namen zuerst, Rohware vor Zubereitetem. */
        fun search(foods: List<BlsFood>, query: String, limit: Int): List<BlsFood> {
            val words = query.trim().split(Regex("\\s+")).map(::searchKey).filter { it.isNotEmpty() }
            if (words.isEmpty() || words.sumOf { it.length } < 2) return emptyList()
            return foods.asSequence()
                .filter { f -> words.all { it in f.key } }
                .sortedWith(
                    compareBy(
                        { if (it.key.startsWith(words.first())) 0 else 1 },
                        { if (it.key.endsWith("roh")) 0 else 1 },
                        { it.name.length },
                    ),
                )
                .take(limit).toList()
        }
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
