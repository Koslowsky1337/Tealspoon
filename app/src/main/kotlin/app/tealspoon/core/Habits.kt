package app.tealspoon.core

/** Was wird oft gegessen, und wie viel war es zuletzt? */
object Habits {
    data class Eaten(val key: String, val day: Long, val meal: Int, val amount: Double, val unit: String)

    data class Habit(val key: String, val times: Int, val score: Double, val amount: Double, val unit: String)

    /** So viele Tage schaut die App zurück. */
    const val DAYS = 90

    /** Häufiges zuerst. Dieselbe Mahlzeit zählt dreifach, ältere Einträge nach und nach weniger. */
    fun of(eaten: List<Eaten>, today: Long, meal: Int?): List<Habit> = eaten.filter { it.day in today - DAYS..today }
        .groupBy { it.key }
        .map { (key, l) ->
            // Morgens Milch ins Müsli, nachmittags in den Kaffee: Die Menge kommt aus derselben Mahlzeit, wenn es sie dort schon gab.
            val here = l.filter { it.meal == meal }.ifEmpty { l }
            val lastDay = here.maxOf { it.day }
            val last = here.last { it.day == lastDay }
            Habit(key, l.size, l.sumOf { (if (it.meal == meal) 3.0 else 1.0) * (1 - (today - it.day) / (DAYS + 1.0)) }, last.amount, last.unit)
        }
        .sortedByDescending { it.score }

    /** Für die Liste „Oft gegessen“: mindestens zweimal, höchstens sechs. */
    fun often(all: List<Habit>): List<Habit> = all.filter { it.times >= 2 }.take(6)
}

/** Wann erinnert die App an ein Backup? */
object BackupRule {
    private const val DAY = 86_400_000L

    /**
     * auto: ein automatisches Backup ist eingerichtet, dann stört nur ein längerer Ausfall.
     * Sonst einmal im Monat, aber erst, wenn es nach zwei Wochen etwas zu verlieren gibt.
     */
    fun due(now: Long, last: Long, firstEntry: Long?, auto: Boolean, failed: Boolean, hiddenUntil: Long): Boolean = when {
        now < hiddenUntil -> false
        auto -> failed && now - last > 7 * DAY
        else -> firstEntry != null && now - firstEntry > 14 * DAY && now - last > 30 * DAY
    }

    /** Wo liegt die gewählte Datei? null heißt: nur auf dem Handy selbst. */
    fun cloud(authority: String?): String? = when {
        authority.isNullOrEmpty() || authority.startsWith("com.android.") || authority.startsWith("com.google.android.documentsui") -> null
        "google.android.apps.docs" in authority -> "Google Drive"
        "skydrive" in authority || "onedrive" in authority -> "OneDrive"
        "nextcloud" in authority || "owncloud" in authority -> "Nextcloud"
        "dropbox" in authority -> "Dropbox"
        else -> "Eigener Speicherort"
    }
}
