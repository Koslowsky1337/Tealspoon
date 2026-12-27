package app.tealspoon.core

/**
 * MET-Werte aus dem 2024 Adult Compendium of Physical Activities (pacompendium.com).
 * Die Codes stehen dabei, damit sich jeder Wert nachschlagen lässt.
 */
data class Sport(val code: String, val name: String, val met: Double, val group: String)

object Sports {
    const val OTHER = "other"

    val all: List<Sport> = listOf(
        Sport("17250", "Spaziergang", 3.5, "Gehen und Laufen"),
        Sport("17200", "Zügiges Gehen", 4.8, "Gehen und Laufen"),
        Sport("17302", "Nordic Walking", 4.3, "Gehen und Laufen"),
        Sport("17082", "Wandern", 5.3, "Gehen und Laufen"),
        Sport("12020", "Joggen, eigenes Tempo", 7.5, "Gehen und Laufen"),
        Sport("12030", "Laufen, etwa 8 km/h", 8.5, "Gehen und Laufen"),
        Sport("12050", "Laufen, etwa 10 km/h", 9.3, "Gehen und Laufen"),
        Sport("12080", "Laufen, etwa 12 km/h", 11.8, "Gehen und Laufen"),
        Sport("01015", "Radfahren, gemütlich", 4.3, "Rad"),
        Sport("01016", "Radfahren, mittleres Tempo", 7.0, "Rad"),
        Sport("01040", "Radfahren, 23 bis 25 km/h", 10.0, "Rad"),
        Sport("01270", "Spinning", 9.0, "Rad"),
        Sport("02054", "Krafttraining, 8 bis 15 Wdh.", 3.5, "Fitness"),
        Sport("02050", "Krafttraining, schwer", 6.0, "Fitness"),
        Sport("02056", "Körpergewicht-Training", 3.0, "Fitness"),
        Sport("02057", "Körpergewicht-Training, intensiv", 6.5, "Fitness"),
        Sport("02035", "Zirkeltraining", 5.0, "Fitness"),
        Sport("02210", "HIIT, mittel", 7.0, "Fitness"),
        Sport("02048", "Crosstrainer", 5.0, "Fitness"),
        Sport("02071", "Rudergerät, unter 100 Watt", 5.0, "Fitness"),
        Sport("02068", "Seilspringen", 11.0, "Fitness"),
        Sport("02000", "Aerobic", 7.3, "Fitness"),
        Sport("02175", "Yoga", 2.3, "Fitness"),
        Sport("02105", "Pilates", 2.8, "Fitness"),
        Sport("18310", "Schwimmen, Freizeit", 6.0, "Wasser"),
        Sport("18265", "Brustschwimmen, Freizeit", 5.3, "Wasser"),
        Sport("18240", "Kraulbahnen, langsam", 5.8, "Wasser"),
        Sport("15610", "Fußball, Freizeit", 7.0, "Spiel und Kampf"),
        Sport("15055", "Basketball", 7.5, "Spiel und Kampf"),
        Sport("15710", "Volleyball", 4.0, "Spiel und Kampf"),
        Sport("15030", "Badminton, Freizeit", 5.5, "Spiel und Kampf"),
        Sport("15675", "Tennis", 6.8, "Spiel und Kampf"),
        Sport("15660", "Tischtennis", 4.0, "Spiel und Kampf"),
        Sport("15652", "Squash", 7.3, "Spiel und Kampf"),
        Sport("15425", "Kampfsport, Technik", 5.3, "Spiel und Kampf"),
        Sport("15430", "Kampfsport, mittleres Tempo", 10.3, "Spiel und Kampf"),
        Sport("15534", "Klettern und Bouldern", 8.8, "Sonstiges"),
        Sport("15591", "Inlineskaten, Freizeit", 7.5, "Sonstiges"),
        Sport("03042", "Paartanz, Freizeit", 6.0, "Sonstiges"),
        Sport("15370", "Reiten", 5.5, "Sonstiges"),
        Sport("15255", "Golf", 4.5, "Sonstiges"),
    )

    private val strength = setOf("02054", "02050", "02056", "02057")

    /**
     * Minuten im Sinne der WHO-Empfehlung von 2020: mäßige Ausdauer (3 bis unter 6 MET) zählt einfach, anstrengende (ab 6 MET) doppelt.
     * Krafttraining empfiehlt die WHO zusätzlich, es zählt hier nicht mit. Eigene Sportarten zählen einfach.
     */
    fun activeMinutes(code: String, minutes: Int): Int {
        if (code in strength) return 0
        val met = byCode(code)?.met ?: return minutes
        return when {
            met >= 6 -> minutes * 2
            met >= 3 -> minutes
            else -> 0
        }
    }

    const val WHO_MINUTES = 150

    fun byCode(code: String?): Sport? = all.firstOrNull { it.code == code }
}
