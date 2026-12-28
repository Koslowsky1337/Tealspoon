package app.tealspoon.core

/**
 * Ist Tag oder Monat fertig getippt? Dann springt der Cursor weiter.
 * „28“ ja. „2“ nein, daraus kann noch 28 werden. „5“ ja, denn einen 50. gibt es nicht. „1.“ ja, der Punkt beendet die Zahl.
 */
fun datePartDone(text: String, max: Int): Boolean {
    val digits = text.filter { it in '0'..'9' }.take(2)
    val n = digits.toIntOrNull() ?: return false
    return n in 1..max && (digits.length == 2 || n * 10 > max || text.last() !in '0'..'9')
}
