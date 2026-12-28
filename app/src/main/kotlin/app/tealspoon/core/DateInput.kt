package app.tealspoon.core

/** Ein getippter Tag oder Monat: der Wert, was schon zum nächsten Feld gehört, und ob er fertig ist. */
data class DatePart(val value: String, val rest: String, val done: Boolean)

/**
 * Zerlegt, was in einem Datumsfeld steht. Fertig heißt, der Cursor springt weiter.
 * „28“ ja. „2“ nein, daraus kann noch 28 werden. „5“ ja, denn einen 50. gibt es nicht. „1.“ ja, der Punkt beendet die Zahl.
 * Wer schneller tippt, als der Cursor springt, verliert nichts: Aus „2812“ wird der 28. und „12“ für das nächste Feld.
 */
fun datePart(text: String, max: Int): DatePart {
    val t = text.dropWhile { it !in '0'..'9' }
    val digits = t.takeWhile { it in '0'..'9' }
    if (digits.isEmpty()) return DatePart("", "", false)
    val length = if (digits[0].digitToInt() * 10 > max) 1 else 2
    val value = digits.take(length)
    val ended = digits.length >= length || digits.length < t.length
    return DatePart(value, t.drop(value.length).trimStart { it !in '0'..'9' }, ended && value.toInt() in 1..max)
}
