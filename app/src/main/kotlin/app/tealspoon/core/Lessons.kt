package app.tealspoon.core

/** Ein kurzes Stück Ernährungswissen mit Quelle. */
data class Lesson(val id: String, val title: String, val text: String, val source: String, val url: String)

/** Durchschnitt der letzten sieben Tage, soweit bekannt. */
data class WeekFacts(val fiber: Double? = null, val salt: Double? = null, val satFatShare: Double? = null, val activeMinutes: Int? = null)

object Lessons {
    private const val DGE = "https://www.dge.de/gesunde-ernaehrung/gut-essen-und-trinken/dge-empfehlungen/"
    private const val WHO_DIET = "https://www.who.int/news-room/fact-sheets/detail/healthy-diet"

    /** Allgemeines, reihum. Beispielwerte stammen aus dem Bundeslebensmittelschlüssel. */
    val general = listOf(
        Lesson("label", "Packungen dürfen ungenau sein", "Bei Nährstoffen zwischen 10 und 40 g pro 100 g sind Abweichungen von 20 % erlaubt. Dein Wochenschnitt sagt deshalb mehr als eine einzelne Zahl.", "EU-Leitfaden zu Toleranzen bei Nährwertangaben, 2012", "https://food.ec.europa.eu/food-safety/labelling-and-nutrition/food-information-consumers-legislation/nutrition-labelling_en"),
        Lesson("waist", "Halbe Größe als Faustregel", "Der BMI sieht nicht, wo Fett sitzt. Achte zusätzlich darauf, dass deine Taille weniger als die Hälfte deiner Größe misst. Eintragen kannst du sie unter Körper.", "NICE-Leitlinie NG246, 2025", "https://www.nice.org.uk/guidance/NG246/chapter/Identifying-and-assessing-overweight-obesity-and-central-adiposity"),
        Lesson("age", "Der Stoffwechsel schläft nicht mit 30 ein", "Bezogen auf die fettfreie Masse bleibt der Energieverbrauch zwischen 20 und 60 Jahren etwa gleich. Erst danach sinkt er langsam. Muskeln zu erhalten lohnt sich also.", "Pontzer u. a., Science 2021", "https://doi.org/10.1126/science.abe5017"),
        Lesson("sport", "Sport zählt, aber nicht ganz eins zu eins", "In einer großen Auswertung kamen im Schnitt nur 72 % der zusätzlich verbrannten Kalorien beim Tagesverbrauch an. Andere Studien sehen diesen Effekt nicht. Verlass dich beim Essen lieber auf deinen Gewichtsverlauf.", "Careau u. a., Current Biology 2021", "https://doi.org/10.1016/j.cub.2021.08.016"),
        Lesson("processed", "Stark verarbeitet heißt oft: mehr gegessen", "In einem Versuch durften 20 Menschen essen, so viel sie wollten. Mit stark verarbeiteten Lebensmitteln waren es rund 500 kcal mehr am Tag als mit frischen.", "Hall u. a., Cell Metabolism 2019", "https://doi.org/10.1016/j.cmet.2019.05.008"),
        Lesson("sleep", "Ausgeschlafen isst man weniger", "Menschen mit Übergewicht und zu wenig Schlaf schliefen in einer Studie gut eine Stunde länger und aßen dabei im Schnitt 270 kcal weniger am Tag.", "Tasali u. a., JAMA Internal Medicine 2022", "https://doi.org/10.1001/jamainternmed.2021.8098"),
        Lesson("drinks", "Trinken ohne Kalorien", "Ein halber Liter Cola hat rund 205 kcal und gut 51 g Zucker, macht aber kaum satt. Gut sind etwa 1,5 Liter Wasser oder ungesüßter Tee am Tag.", "Empfehlungen der DGE, 2024; BLS 4.0", DGE),
        Lesson("five", "Fünf Portionen am Tag", "Obst und Gemüse liefern viel Volumen, Ballaststoffe und Vitamine bei wenig Kalorien. Eine Portion passt in deine Hand.", "Empfehlungen der DGE, 2024", DGE),
        Lesson("legumes", "Hülsenfrüchte können viel", "100 g gekochte Linsen bringen 9 g Eiweiß und 7 g Ballaststoffe bei 119 kcal. Die DGE rät zu mindestens einer Portion pro Woche.", "Empfehlungen der DGE, 2024; BLS 4.0", DGE),
        Lesson("nuts", "Eine kleine Handvoll Nüsse", "Nüsse haben viele Kalorien, aber auch gute Fette, Eiweiß und Ballaststoffe. Eine kleine Handvoll am Tag ist empfohlen.", "Empfehlungen der DGE, 2024", DGE),
        Lesson("meat", "300 Gramm in der Woche", "Mehr Fleisch und Wurst empfiehlt die DGE pro Woche nicht. Fisch darf ein- bis zweimal dabei sein.", "Empfehlungen der DGE, 2024", DGE),
        Lesson("oil", "Öl ist nicht gleich Fett", "Rapsöl enthält 7 g gesättigte Fette pro 100 g, Butter 53 g und Kokosöl 88 g. Zum Kochen ist Rapsöl deshalb erste Wahl.", "Empfehlungen der DGE, 2024; BLS 4.0", DGE),
    )

    /** Passend zu den eigenen letzten sieben Tagen. */
    fun personal(f: WeekFacts): List<Lesson> = buildList {
        fun n(v: Double, digits: Int = 0) = String.format(java.util.Locale.GERMANY, "%.${digits}f", v)
        f.fiber?.takeIf { it < 24 }?.let {
            add(Lesson("fiber", "Mehr Ballaststoffe", "Zuletzt waren es ${n(it)} g am Tag, empfohlen sind 30 g. Eine Scheibe Roggenvollkornbrot bringt 5 g, 100 g gekochte Linsen 7 g, ein Apfel 3 g.", "DGE, Referenzwert Ballaststoffe, 2021; BLS 4.0", DGE))
        }
        f.salt?.takeIf { it > 6.5 }?.let {
            add(Lesson("salt", "Wo das Salz steckt", "Zuletzt waren es ${n(it, 1)} g am Tag, höchstens 6 g sind empfohlen. 50 g Salami bringen 1,5 g mit, 50 g Gouda 1,1 g, eine Scheibe Brot 0,6 g.", "DGE, Referenzwert Natrium, 2016; BLS 4.0", WHO_DIET))
        }
        f.satFatShare?.takeIf { it > 0.12 }?.let {
            add(Lesson("satfat", "Fette tauschen statt streichen", "Zuletzt kamen ${n(it * 100)} % deiner Energie aus gesättigten Fetten, empfohlen sind höchstens 10 %. Rapsöl statt Butter und Nüsse statt Wurst verschieben das Verhältnis.", "DGE, Leitlinie Fett, 2015", "https://www.dge.de/fileadmin/dok/wissenschaft/leitlinien/fette/13-Umsetzung-DGE-Leitlinie-Fett-2015.pdf"))
        }
        f.activeMinutes?.takeIf { it < 75 }?.let {
            add(Lesson("move", "Jede Bewegung zählt", "Auch kurze Wege und Treppen bringen etwas, und wenig ist besser als nichts. Ziel sind 150 Minuten Ausdauer pro Woche, zum Beispiel 30 Minuten zügiges Gehen an fünf Tagen.", "WHO, 2020", "https://www.who.int/publications/i/item/9789240015128"))
        }
    }

    /** Jeden Tag eine, abwechselnd passend zu den eigenen Daten und allgemein. */
    fun of(day: Long, f: WeekFacts): Lesson {
        val own = personal(f)
        val n = Math.floorDiv(day, 2L)
        return if (own.isNotEmpty() && day % 2 == 0L) own[Math.floorMod(n, own.size.toLong()).toInt()] else general[Math.floorMod(if (own.isEmpty()) day else n, general.size.toLong()).toInt()]
    }
}
