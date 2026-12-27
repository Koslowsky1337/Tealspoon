package app.tealspoon.core

/**
 * Erfolge belohnen Dranbleiben, Vielfalt und Bewegung.
 * Absichtlich keiner für wenig Essen, große Defizite oder schnellen Gewichtsverlust.
 */
data class Achievement(
    val id: String,
    val title: String,
    val text: String,
    val group: String,
    val goal: Int,
    val progress: (Stats) -> Int,
)

data class Stats(
    val products: Int = 0,
    val scanned: Int = 0,
    val recipes: Int = 0,
    val recipeMeals: Int = 0,
    val diaryDays: Set<Long> = emptySet(),
    val proteinDays: Int = 0,
    val varietyBestWeek: Int = 0,
    val sportDays: Set<Long> = emptySet(),
    val sportAnswers: Int = 0,
    val weightDays: Set<Long> = emptySet(),
    val reviewed: Int = 0,
    val backups: Int = 0,
    val ownProducts: Int = 0,
    val fullDays: Int = 0,
    val greenDays: Int = 0,
    val sportKinds: Int = 0,
    val sportMinutes: Int = 0,
    val planned: Int = 0,
    val plannedEaten: Int = 0,
    val lists: Int = 0,
    val confirmed: Int = 0,
    val setUp: Boolean = false,
)

object Achievements {
    val all: List<Achievement> = listOf(
        Achievement("streak3", "Warmgelaufen", "3 Tage in Folge eingetragen", "Dranbleiben", 3) { longestStreak(it.diaryDays) },
        Achievement("streak7", "Volle Woche", "7 Tage in Folge eingetragen", "Dranbleiben", 7) { longestStreak(it.diaryDays) },
        Achievement("streak14", "Zwei Wochen", "14 Tage in Folge eingetragen", "Dranbleiben", 14) { longestStreak(it.diaryDays) },
        Achievement("streak30", "Ein Monat am Stück", "30 Tage in Folge eingetragen", "Dranbleiben", 30) { longestStreak(it.diaryDays) },
        Achievement("streak100", "Nicht zu bremsen", "100 Tage in Folge eingetragen", "Dranbleiben", 100) { longestStreak(it.diaryDays) },
        Achievement("full7", "Rundum notiert", "An 7 Tagen Frühstück, Mittag- und Abendessen eingetragen", "Dranbleiben", 7) { it.fullDays },
        Achievement("days100", "Hundert Tage", "An 100 Tagen eingetragen, Pausen erlaubt", "Dranbleiben", 100) { it.diaryDays.size },
        Achievement("days365", "Ein ganzes Jahr", "An 365 Tagen eingetragen, Pausen erlaubt", "Dranbleiben", 365) { it.diaryDays.size },
        Achievement("scan1", "Piep", "Das erste Produkt gescannt", "Vorrat", 1) { it.scanned },
        Achievement("scan25", "Vorratskammer", "25 Produkte gescannt", "Vorrat", 25) { it.scanned },
        Achievement("scan100", "Eigener Supermarkt", "100 Produkte gescannt", "Vorrat", 100) { it.scanned },
        Achievement("review1", "Genau hingesehen", "Eine geänderte Angabe geprüft", "Vorrat", 1) { it.reviewed },
        Achievement("review5", "Qualitätskontrolle", "5 geänderte Angaben geprüft", "Vorrat", 5) { it.reviewed },
        Achievement("own5", "Lückenfüller", "5 Produkte selbst angelegt", "Vorrat", 5) { it.ownProducts },
        Achievement("recipe1", "Erstes Rezept", "Ein Rezept angelegt", "Küche", 1) { it.recipes },
        Achievement("recipe10", "Kochbuch", "10 Rezepte angelegt", "Küche", 10) { it.recipes },
        Achievement("recipe25", "Hausgemacht", "25 Rezepte angelegt", "Küche", 25) { it.recipes },
        Achievement("cook20", "Selbst gekocht", "20 Mal ein eigenes Rezept gegessen", "Küche", 20) { it.recipeMeals },
        Achievement("cook100", "Stammkoch", "100 Mal ein eigenes Rezept gegessen", "Küche", 100) { it.recipeMeals },
        Achievement("green10", "Grünes Licht", "An 10 Tagen Obst oder Gemüse eingetragen", "Küche", 10) { it.greenDays },
        Achievement("green50", "Marktbesuch", "An 50 Tagen Obst oder Gemüse eingetragen", "Küche", 50) { it.greenDays },
        Achievement("variety20", "Bunt gemischt", "20 verschiedene Lebensmittel in 7 Tagen", "Küche", 20) { it.varietyBestWeek },
        Achievement("protein7", "Gut versorgt", "An 7 Tagen das Eiweißziel erreicht", "Küche", 7) { it.proteinDays },
        Achievement("protein30", "Stark versorgt", "An 30 Tagen das Eiweißziel erreicht", "Küche", 30) { it.proteinDays },
        Achievement("plan1", "Weitblick", "Die erste Mahlzeit geplant", "Planung", 1) { it.planned },
        Achievement("plan21", "Wochenplaner", "21 Einträge im Voraus geplant", "Planung", 21) { it.planned },
        Achievement("plandone10", "Plan aufgegangen", "10 geplante Einträge gegessen", "Planung", 10) { it.plannedEaten },
        Achievement("list1", "Zettel dabei", "Die erste Einkaufsliste geteilt", "Planung", 1) { it.lists },
        Achievement("list10", "Einkaufsprofi", "10 Einkaufslisten geteilt", "Planung", 10) { it.lists },
        Achievement("sport1", "Los geht's", "Das erste Mal Sport eingetragen", "Bewegung", 1) { it.sportDays.size },
        Achievement("sport3w", "Dreimal die Woche", "3 Sporttage in 7 Tagen", "Bewegung", 3) { bestWindow(it.sportDays, 7) },
        Achievement("sport12", "Aktiver Monat", "12 Sporttage in 30 Tagen", "Bewegung", 12) { bestWindow(it.sportDays, 30) },
        Achievement("sport4w", "Fester Termin", "4 Wochen in Folge Sport gemacht", "Bewegung", 4) { weeksInRow(it.sportDays) },
        Achievement("sport12w", "Gewohnheit", "12 Wochen in Folge Sport gemacht", "Bewegung", 12) { weeksInRow(it.sportDays) },
        Achievement("sportkinds5", "Vielseitig", "5 verschiedene Sportarten ausprobiert", "Bewegung", 5) { it.sportKinds },
        Achievement("minutes1000", "Tausend Minuten", "1.000 Minuten Sport insgesamt", "Bewegung", 1000) { it.sportMinutes },
        Achievement("sport50", "Fünfzig", "50 Sporttage insgesamt", "Bewegung", 50) { it.sportDays.size },
        Achievement("sport100", "Hundert Mal los", "100 Sporttage insgesamt", "Bewegung", 100) { it.sportDays.size },
        Achievement("setup", "Eingerichtet", "Alle Angaben für deinen Bedarf ausgefüllt", "Überblick", 1) { if (it.setUp) 1 else 0 },
        Achievement("weigh4", "Im Blick", "4 Wochen in Folge das Gewicht notiert", "Überblick", 4) { weeksInRow(it.weightDays) },
        Achievement("weigh12", "Ein Quartal im Blick", "12 Wochen in Folge das Gewicht notiert", "Überblick", 12) { weeksInRow(it.weightDays) },
        Achievement("confirm3", "Auf dem neuesten Stand", "3 Mal die Angaben bestätigt", "Überblick", 3) { it.confirmed },
        Achievement("backup1", "Doppelt hält besser", "Ein Backup gespeichert", "Überblick", 1) { it.backups },
    )

    fun longestStreak(days: Set<Long>): Int {
        var best = 0
        for (d in days) if (d - 1 !in days) {
            var n = 1
            while (d + n in days) n++
            if (n > best) best = n
        }
        return best
    }

    /** Aktuelle Serie. Heute darf noch offen sein. */
    fun currentStreak(days: Set<Long>, today: Long): Int {
        var d = if (today in days) today else today - 1
        var n = 0
        while (d in days) { n++; d-- }
        return n
    }

    fun bestWindow(days: Set<Long>, length: Int): Int =
        days.maxOfOrNull { start -> days.count { it in start until start + length } } ?: 0

    /** Kalenderwochen in Folge. epochDay 0 war ein Donnerstag, +3 verschiebt auf Montag. */
    fun weeksInRow(days: Set<Long>): Int = longestStreak(days.map { Math.floorDiv(it + 3, 7L) }.toSet())
}
