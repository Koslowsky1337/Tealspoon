package app.tealspoon.core

import java.time.LocalDateTime
import java.time.LocalTime

/** Wann kommt nach „Später“ die Erinnerung an die Sportfrage? */
object SportTime {
    val EVENING: LocalTime = LocalTime.of(20, 0)
    private val LATEST = LocalTime.of(22, 30)

    /** Abends um acht. Wer erst danach „Später“ wählt, bekommt sie zwei Stunden später, aber nie nach halb elf. null: Dafür ist es heute zu spät. */
    fun reminder(now: LocalDateTime): LocalDateTime? {
        val evening = now.toLocalDate().atTime(EVENING)
        val latest = now.toLocalDate().atTime(LATEST)
        return when {
            now.plusMinutes(30).isBefore(evening) -> evening
            !now.plusHours(2).isAfter(latest) -> now.plusHours(2)
            !now.plusMinutes(30).isAfter(latest) -> latest
            else -> null
        }
    }
}
