package app.tealspoon.core

/** MIN: mindestens so viel. MAX: höchstens so viel. GUIDE: Orientierung ohne Grenze. NONE: nur der Wert. */
enum class GoalKind { MIN, MAX, GUIDE, NONE }

/**
 * Die Nährstoffe der App mit Richtwert, Erklärung und Quelle.
 * Prozentwerte beziehen sich auf das Tagesziel in kcal. 1 g Fett sind 9 kcal, 1 g Kohlenhydrate 4 kcal.
 */
enum class Nutrient(val label: String, val digits: Int, val kind: GoalKind, val rule: String, val text: String, val source: String, val url: String) {
    PROTEIN(
        "Eiweiß", 0, GoalKind.MIN, "mindestens",
        "Baustoff für Muskeln, Organe und Abwehr. Der Körper kann es kaum speichern, deshalb zählt jeder Tag. Gute Quellen sind Hülsenfrüchte, Milchprodukte, Fisch, Eier und Fleisch.",
        "DGE, Referenzwert Protein, bestätigt im Januar 2026", "https://www.dge.de/presse/meldungen/2026/neue-ernaehrungsempfehlungen-der-usa-einordnung-der-dge/",
    ),
    FIBER(
        "Ballaststoffe", 0, GoalKind.MIN, "mindestens",
        "Sie machen satt, ernähren die nützlichen Darmbakterien und senken das Risiko für Herzkrankheiten, Typ-2-Diabetes und Darmkrebs. Sie stecken in Vollkorn, Hülsenfrüchten, Gemüse, Obst und Nüssen. Die WHO nennt 25 g, die DGE 30 g.",
        "DGE, Referenzwert Ballaststoffe, 2021; WHO, 2023", "https://www.who.int/news/item//17-07-2023-who-updates-guidelines-on-fats-and-carbohydrates",
    ),
    CARBS(
        "Kohlenhydrate", 0, GoalKind.GUIDE, "etwa",
        "Sie liefern Energie, auch fürs Gehirn. Wichtiger als die Menge ist die Sorte: Vollkorn, Hülsenfrüchte, Gemüse und Obst bringen Ballaststoffe mit, Weißmehl und Süßes kaum. Der Richtwert der DGE ist die Hälfte der Energie, das ist eine Orientierung und keine Pflicht.",
        "DGE, Richtwerte für Kohlenhydrate und Fett", "https://www.dge.de/fileadmin/dok/wissenschaft/positionen/DGE-Positionspapier-Richtwerte-Energiezufuhr-KH-und-Fett.pdf",
    ),
    SUGAR(
        "Zucker", 0, GoalKind.NONE, "",
        "Hier steht aller Zucker, auch der aus Obst und Milch. Die Grenze gilt nur für freien Zucker, also zugesetzten und den in Honig, Sirup und Saft: höchstens 10 % der Energie, bei 2.000 kcal sind das 50 g. Packungen trennen beides nicht, deshalb zeigt die App hier keine Grenze.",
        "WHO, Guideline Sugars intake, 2015; DGE, DAG und DDG, Konsensuspapier 2018", "https://www.who.int/news-room/fact-sheets/detail/healthy-diet",
    ),
    FAT(
        "Fett", 0, GoalKind.MAX, "höchstens",
        "Fett liefert lebensnotwendige Fettsäuren und hilft, die Vitamine A, D, E und K aufzunehmen. Entscheidend ist die Art: Raps-, Walnuss- und Olivenöl, Nüsse und fetter Fisch sind besser als Butter, Kokosfett und Wurst. Der Richtwert ist 30 % der Energie.",
        "DGE, Leitlinie Fett, 2015; WHO, 2023", "https://www.who.int/news/item//17-07-2023-who-updates-guidelines-on-fats-and-carbohydrates",
    ),
    SAT_FAT(
        "Gesättigte Fette", 0, GoalKind.MAX, "höchstens",
        "Sie erhöhen das LDL-Cholesterin und damit das Risiko für Herzkrankheiten. Viel davon steckt in Butter, Käse, Sahne, Wurst, Gebäck, Kokos- und Palmfett. Höchstens 10 % der Energie sollten daraus kommen.",
        "DGE, Leitlinie Fett, 2015; WHO, 2023", "https://www.dge.de/fileadmin/dok/wissenschaft/leitlinien/fette/13-Umsetzung-DGE-Leitlinie-Fett-2015.pdf",
    ),
    SALT(
        "Salz", 1, GoalKind.MAX, "höchstens",
        "Zu viel Salz erhöht den Blutdruck. Das meiste steckt in Brot, Käse, Wurst und Fertiggerichten. Die DGE nennt höchstens 6 g am Tag, die WHO weniger als 5 g. Salz, das du selbst dazugibst, kennt die App nur, wenn du es einträgst.",
        "DGE, Referenzwert Natrium, 2016; WHO", "https://www.who.int/news-room/fact-sheets/detail/healthy-diet",
    );

    /** Richtwert in g für einen Erwachsenen mit diesem Tagesziel. */
    fun goal(targetKcal: Double, proteinGrams: Double): Double? = when (this) {
        PROTEIN -> proteinGrams
        FIBER -> 30.0
        CARBS -> targetKcal * 0.50 / 4.0
        SUGAR -> null
        FAT -> targetKcal * 0.30 / 9.0
        SAT_FAT -> targetKcal * 0.10 / 9.0
        SALT -> 6.0
    }

    fun over(value: Double, goal: Double?): Boolean = kind == GoalKind.MAX && goal != null && value > goal * 1.05
}

/** Summe eines Nährstoffs. partial: Bei einem spürbaren Teil des Essens fehlt die Angabe, die echte Menge liegt höher. */
data class Amount(val value: Double, val partial: Boolean)

object Intake {
    /** Ein Eintrag: kcal und die Menge je Nährstoff, null ohne Angabe. */
    data class Item(val name: String, val kcal: Double, val amounts: Map<Nutrient, Double?>)

    fun sum(items: List<Item>, n: Nutrient): Amount {
        val total = items.sumOf { it.kcal }
        val unknown = items.filter { it.amounts[n] == null }.sumOf { it.kcal }
        return Amount(items.sumOf { it.amounts[n] ?: 0.0 }, total > 0 && unknown > 0.1 * total)
    }

    /** Woraus kam am meisten? Gleiche Lebensmittel zusammengefasst. */
    fun top(items: List<Item>, n: Nutrient, count: Int = 3): List<Pair<String, Double>> = items.groupBy { it.name }
        .map { (name, l) -> name to l.sumOf { it.amounts[n] ?: 0.0 } }.filter { it.second > 0.05 }.sortedByDescending { it.second }.take(count)
}
