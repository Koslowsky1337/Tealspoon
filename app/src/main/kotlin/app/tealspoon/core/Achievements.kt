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
)

object Achievements {
    val all: List<Achievement> = listOf(
        Achievement("streak3", "Warmgelaufen", "3 Tage in Folge eingetragen", "Dranbleiben", 3) { longestStreak(it.diaryDays) },
        Achievement("streak7", "Volle Woche", "7 Tage in Folge eingetragen", "Dranbleiben", 7) { longestStreak(it.diaryDays) },
        Achievement("streak30", "Ein Monat am Stück", "30 Tage in Folge eingetragen", "Dranbleiben", 30) { longestStreak(it.diaryDays) },
        Achievement("days100", "Hundert Tage", "An 100 Tagen eingetragen, Pausen erlaubt", "Dranbleiben", 100) { it.diaryDays.size },
        Achievement("scan1", "Piep", "Das erste Produkt gescannt", "Vorrat", 1) { it.scanned },
        Achievement("scan25", "Vorratskammer", "25 Produkte gescannt", "Vorrat", 25) { it.scanned },
        Achievement("scan100", "Eigener Supermarkt", "100 Produkte gescannt", "Vorrat", 100) { it.scanned },
        Achievement("review1", "Genau hingesehen", "Eine geänderte Angabe geprüft", "Vorrat", 1) { it.reviewed },
        Achievement("recipe1", "Erstes Rezept", "Ein Rezept angelegt", "Küche", 1) { it.recipes },
        Achievement("recipe10", "Kochbuch", "10 Rezepte angelegt", "Küche", 10) { it.recipes },
        Achievement("cook20", "Selbst gekocht", "20 Mal ein eigenes Rezept gegessen", "Küche", 20) { it.recipeMeals },
        Achievement("variety20", "Bunt gemischt", "20 verschiedene Lebensmittel in 7 Tagen", "Küche", 20) { it.varietyBestWeek },
        Achievement("protein7", "Gut versorgt", "An 7 Tagen das Eiweißziel erreicht", "Küche", 7) { it.proteinDays },
        Achievement("sport1", "Los geht's", "Das erste Mal Sport eingetragen", "Bewegung", 1) { it.sportDays.size },
        Achievement("sport3w", "Dreimal die Woche", "3 Sporttage in 7 Tagen", "Bewegung", 3) { bestWindow(it.sportDays, 7) },
        Achievement("sport12", "Aktiver Monat", "12 Sporttage in 30 Tagen", "Bewegung", 12) { bestWindow(it.sportDays, 30) },
        Achievement("sport50", "Fünfzig", "50 Sporttage insgesamt", "Bewegung", 50) { it.sportDays.size },
        Achievement("weigh4", "Im Blick", "4 Wochen in Folge das Gewicht notiert", "Überblick", 4) { weeksInRow(it.weightDays) },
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
