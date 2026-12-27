package app.tealspoon.core

/** Ein Tag in Zahlen, für Woche und Monat. */
data class DaySum(
    val day: Long,
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val planned: Double = 0.0,
    val target: Double? = null,
    val proteinGoal: Double? = null,
    val logged: Boolean = false,
    val sport: Boolean = false,
    val sportMinutes: Int = 0,
    val sportKcal: Double = 0.0,
    val activeMinutes: Int = 0,
)

/** Zusammenfassung mehrerer Tage. Der Durchschnitt zählt nur abgeschlossene Tage mit Einträgen, sonst zöge der laufende Tag ihn nach unten. */
class Overview(val days: List<DaySum>, today: Long) {
    private val counted = days.filter { it.logged && it.day < today }.ifEmpty { days.filter { it.logged && it.day == today } }
    val averageDays: Int = counted.size
    val onlyToday: Boolean = counted.singleOrNull()?.day == today
    val kcal: Double? = mean { it.kcal }
    val protein: Double? = mean { it.protein }
    val target: Double? = mean { it.target }
    val proteinGoal: Double? = mean { it.proteinGoal }
    val loggedDays: Int = days.count { it.logged }
    val sportDays: Int = days.count { it.sport }
    val sportMinutes: Int = days.sumOf { it.sportMinutes }
    val sportKcal: Double = days.sumOf { it.sportKcal }
    val activeMinutes: Int = days.sumOf { it.activeMinutes }

    private fun mean(pick: (DaySum) -> Double?): Double? = counted.mapNotNull(pick).takeIf { it.isNotEmpty() }?.average()
}

object Periods {
    /** Montag bis Sonntag. Tag 0 der Zählung war ein Donnerstag. */
    fun week(day: Long): LongRange {
        val monday = day - Math.floorMod(day + 3, 7L)
        return monday..monday + 6
    }
}
