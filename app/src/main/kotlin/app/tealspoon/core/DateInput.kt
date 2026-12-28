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

/**
 * Merkt sich, was getippt wird, solange der Cursor noch nicht gesprungen ist. Ein fertiger Tag steht fest, alles Weitere gehört ins nächste Feld,
 * auch wenn sich das Feld zwischendurch neu zeichnet und die weitergereichten Zeichen daraus verschwinden.
 */
class DateTyping {
    private class Part(val max: Int) {
        private var fixed: String? = null
        private var before = ""

        fun type(typed: String): DatePart {
            val text = typed.dropWhile { it !in '0'..'9' }
            val f = fixed
            if (f != null && text.startsWith(f)) {
                val known = if (text.length > before.length && text.startsWith(before)) before else f
                before = text
                return DatePart(f, text.drop(known.length), true)
            }
            val p = datePart(text, max)
            fixed = if (p.done) p.value else null
            before = text
            return p
        }

        fun clear() { fixed = null; before = "" }
    }

    private val days = Part(31)
    private val months = Part(12)
    private var toMonth = ""
    private var toYear = ""

    /** rest ist nur das, was seit dem letzten Mal dazukam und nicht mehr in dieses Feld gehört. */
    fun day(text: String): DatePart = days.type(text)

    fun month(text: String): DatePart = months.type(text)

    /** Reicht Zeichen aus dem Tag weiter. Was nicht mehr in den Monat passt, ist für das Jahr. */
    fun forMonth(more: String): DatePart {
        val done = datePart(toMonth, 12).done
        toMonth += more
        val p = datePart(toMonth, 12)
        return if (done) p.copy(rest = more) else p
    }

    fun forYear(more: String): String { toYear += more.filter { it in '0'..'9' }; return toYear.take(4) }

    /** Der Cursor ist angekommen, ab jetzt landet alles Weitere im richtigen Feld. */
    fun jumped() { days.clear(); months.clear(); toMonth = ""; toYear = "" }
}
