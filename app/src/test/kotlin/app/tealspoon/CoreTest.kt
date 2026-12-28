package app.tealspoon

import app.tealspoon.core.*
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    private fun n(kcal: Double, protein: Double) = Nutrition(kcal, protein)

    @Test fun recipeTotals() {
        val items = listOf(
            Portion(250.0, n(338.0, 23.4)), Portion(500.0, n(32.0, 1.5)), Portion(400.0, n(350.0, 13.0)),
            Portion(150.0, n(28.0, 1.2)), Portion(20.0, n(884.0, 0.0)), Portion(60.0, n(402.0, 33.0)),
        )
        assertEquals(2865.0, RecipeMath.total(items).kcal, 0.01)
        assertEquals(716.25, RecipeMath.perPortion(items, 4).kcal, 0.01)
        assertEquals(34.9, RecipeMath.perPortion(items, 4).protein, 0.01)
        assertEquals(2865.0 / 23.5, RecipeMath.per100(items, 2350.0).kcal, 0.01)
        assertEquals(2865.0 / 13.8, RecipeMath.per100(items, null).kcal, 0.01)
        assertEquals(0.0, RecipeMath.per100(emptyList(), null).kcal, 0.0)
    }

    @Test fun barcodes() {
        assertTrue(Barcode.isValid("4000540000108")); assertTrue(Barcode.isValid("3017620422003"))
        assertTrue(Barcode.isValid("96385074")); assertTrue(Barcode.isValid("036000291452"))
        assertFalse(Barcode.isValid("4000540000109")); assertFalse(Barcode.isValid("12345")); assertFalse(Barcode.isValid("40005400001A8"))
        assertEquals("0036000291452", Barcode.normalize("036000291452"))
    }

    @Test fun changesIgnoreRounding() {
        val a = Nutrition(350.0, 13.0, 2.5, null, 64.0)
        assertFalse(a.differsFrom(a.copy(kcal = 350.4, protein = 13.04)))
        assertTrue(a.differsFrom(a.copy(protein = 12.0)))
        assertTrue(a.differsFrom(a.copy(satFat = 0.5)))
    }

    @Test fun streaks() {
        assertEquals(3, Achievements.longestStreak(setOf(1, 2, 3, 7, 8)))
        assertEquals(2, Achievements.currentStreak(setOf(1, 2, 3, 7, 8), 9))
        assertEquals(0, Achievements.currentStreak(setOf(1, 2, 3), 9))
        assertEquals(3, Achievements.bestWindow(setOf(1, 4, 7, 20), 7))
        // Vier Montage in Folge, 5. Januar 1970 war ein Montag
        assertEquals(4, Achievements.weeksInRow(setOf(4, 11, 18, 25)))
        assertEquals(Achievements.all.size, Achievements.all.map { it.id }.toSet().size)
    }

    @Test fun sportCatalogIsSane() {
        assertEquals(Sports.all.size, Sports.all.map { it.code }.toSet().size)
        assertTrue(Sports.all.all { it.met in 2.0..12.0 })
    }
}

class DateInputTest {
    @Test fun jumpsOnlyWhenDayOrMonthIsComplete() {
        listOf("28", "4", "9", "05", "31", "1.", "3,").forEach { assertTrue(it, datePart(it, 31).done) }
        listOf("", "1", "2", "3", "0", "00", "32", "39", ".", ".1").forEach { assertFalse(it, datePart(it, 31).done) }
        listOf("2", "9", "10", "12", "01", "1.").forEach { assertTrue(it, datePart(it, 12).done) }
        listOf("1", "0", "13", "19", "00").forEach { assertFalse(it, datePart(it, 12).done) }
    }

    @Test fun fastTypingLosesNothing() {
        fun all(text: String): String {
            val d = datePart(text, 31)
            val m = datePart(d.rest, 12)
            return "${d.value}/${m.value}/${m.rest}"
        }
        assertEquals("28/12/1985", all("28121985"))
        assertEquals("14/5/1990", all("1451990"))
        assertEquals("5/12/1985", all("5121985"))
        assertEquals("1/5/1990", all("1.5.1990"))
        assertEquals("28/1/", all("281"))
    }

    /** Dieselbe Logik wie im Formular. Die Felder zeichnen sich zu beliebigen Zeitpunkten neu, und der Cursor springt beliebig spät. */
    private fun typed(text: String, random: java.util.Random, start: Triple<String, String, String>): String {
        var (d, m, y) = start
        val seen = DateTyping()
        var at = 0
        var jump = 0
        var monthBegun = false
        var yearBegun = false
        var shown = ""  // Der Cursor kam gerade an, der alte Inhalt ist markiert und wird ersetzt.
        fun setMonth(p: DatePart) {
            m = p.value
            if (!p.done) return
            if (p.rest.any { it.isDigit() } && (y.isEmpty() || jump != 0)) { y = seen.forYear(p.rest); yearBegun = true }
            jump = 2
        }
        text.forEach { c ->
            val now = shown + c
            shown = now
            when (at) {
                0 -> {
                    val p = seen.day(now)
                    d = p.value
                    if (p.done) {
                        if (p.rest.isNotEmpty() && (m.isEmpty() || jump != 0)) { monthBegun = true; setMonth(seen.forMonth(p.rest)) }
                        if (jump != 2) jump = 1
                    }
                }
                1 -> setMonth(seen.month(now))
                else -> { y = now.filter { it.isDigit() }.take(4); shown = y }
            }
            if (random.nextInt(3) == 0) shown = when (at) { 0 -> d; 1 -> m; else -> y }
            if (jump != 0 && random.nextInt(3) == 0) { at = jump; shown = if (at == 1 && monthBegun) m else if (at == 2 && yearBegun) y else ""; jump = 0; monthBegun = false; yearBegun = false; seen.jumped() }
        }
        return "${d.toIntOrNull()}/${m.toIntOrNull()}/$y"
    }

    @Test fun digitsNeverGetLostOrSwapped() {
        val random = java.util.Random(7)
        repeat(40_000) {
            val date = java.time.LocalDate.ofEpochDay((random.nextInt(40_000) - 23_000).toLong())
            val text = date.format(java.time.format.DateTimeFormatter.ofPattern(if (random.nextInt(3) == 0) "d.M.yyyy" else "ddMMyyyy"))
            val start = if (random.nextBoolean()) Triple("", "", "") else Triple("14", "05", "1990")
            assertEquals(text, "${date.dayOfMonth}/${date.monthValue}/${date.year}", typed(text, random, start))
        }
    }
}

class ShoppingTest {
    @Test fun packSizes() {
        assertEquals(500.0, Shopping.packSize("500 g", "g")!!, 0.0)
        assertEquals(1500.0, Shopping.packSize("1,5 l", "ml")!!, 0.0)
        assertEquals(3000.0, Shopping.packSize("6 x 0,5 l", "ml")!!, 0.0)
        assertEquals(1000.0, Shopping.packSize("1kg", "g")!!, 0.0)
        assertNull(Shopping.packSize("500 ml", "g")); assertNull(Shopping.packSize("", "g")); assertNull(Shopping.packSize("6 Stück", "g"))
    }

    @Test fun amounts() {
        assertEquals("420 g", Shopping.amount(420.0, "g")); assertEquals("421 g", Shopping.amount(420.2, "g"))
        assertEquals("1 kg", Shopping.amount(1000.0, "g")); assertEquals("1,25 kg", Shopping.amount(1250.0, "g")); assertEquals("1,5 l", Shopping.amount(1500.0, "ml"))
        assertEquals("1,05 kg", Shopping.amount(1050.0, "g"))
    }

    @Test fun listIsSummedAndSorted() {
        val items = Shopping.build(
            listOf(
                Need(1, "Haferflocken", 60.0, "g", Aisle.PANTRY, "500 g"), Need(2, "Banane roh", 120.0, "g", Aisle.PRODUCE),
                Need(1, "Haferflocken", 480.0, "g", Aisle.PANTRY, "500 g"), Need(3, "Apfel roh", 150.0, "g", Aisle.PRODUCE), Need(4, "Milch", 1000.0, "ml", Aisle.CHILLED, "1 l"),
            ),
        )
        assertEquals(
            "Einkaufsliste\n\nObst und Gemüse\n- Apfel, 150 g\n- Banane, 120 g\n\nKühlregal\n- Milch, 1 l (1 Packung)\n\nVorratsregal\n- Haferflocken, 540 g (2 Packungen)\n",
            Shopping.text("Einkaufsliste", items),
        )
    }

    @Test fun aisles() {
        assertEquals(Aisle.PRODUCE, Aisle.ofBls("F503100")); assertEquals(Aisle.CHILLED, Aisle.ofBls("E111100")); assertEquals(Aisle.PANTRY, Aisle.ofBls("E400000"))
        assertEquals(Aisle.FROZEN, Aisle.ofBls("G312100", "Spinat tiefgefroren"))
        assertEquals(Aisle.PANTRY, Aisle.ofTags(listOf("en:plant-based-foods-and-beverages", "en:plant-based-foods", "en:cereals-and-potatoes")))
        assertEquals(Aisle.CHILLED, Aisle.ofTags(listOf("en:dairies", "en:desserts"))); assertEquals(Aisle.SNACKS, Aisle.ofTags(listOf("en:snacks", "en:sweet-snacks")))
        assertNull(Aisle.ofTags(listOf("de:irgendwas")))
    }
}

class OverviewTest {
    @Test fun weeksStartOnMonday() {
        val sunday = java.time.LocalDate.of(2026, 12, 27).toEpochDay()
        assertEquals(java.time.LocalDate.of(2026, 12, 21).toEpochDay()..sunday, Periods.week(sunday))
        assertEquals(sunday + 1..sunday + 7, Periods.week(sunday + 1))
    }

    @Test fun averageIgnoresTodayAndEmptyDays() {
        val o = Overview(listOf(DaySum(1, 2000.0, 80.0, target = 2200.0, logged = true), DaySum(2), DaySum(3, 2400.0, 100.0, target = 2400.0, logged = true), DaySum(4, 300.0, 5.0, target = 2200.0, logged = true)), today = 4)
        assertEquals(2200.0, o.kcal!!, 0.0); assertEquals(90.0, o.protein!!, 0.0); assertEquals(2300.0, o.target!!, 0.0); assertEquals(2, o.averageDays); assertEquals(3, o.loggedDays)
        assertTrue(Overview(listOf(DaySum(4, 300.0, logged = true)), 4).onlyToday)
        assertNull(Overview(listOf(DaySum(4)), 4).kcal)
    }

    @Test fun activeMinutesFollowWho() {
        assertEquals(60, Sports.activeMinutes("12020", 30)) // Joggen, 7,5 MET
        assertEquals(30, Sports.activeMinutes("17200", 30)) // zügiges Gehen, 4,8 MET
        assertEquals(0, Sports.activeMinutes("02050", 30)) // Krafttraining
        assertEquals(0, Sports.activeMinutes("02175", 30)) // Yoga, 2,3 MET
        assertEquals(30, Sports.activeMinutes(Sports.OTHER, 30))
    }

    @Test fun optionalNutrientsStayUnknown() {
        val a = Portion(200.0, Nutrition(100.0, 5.0, sugar = 3.0)); val b = Portion(100.0, Nutrition(50.0, 1.0, sugar = 1.0, salt = 0.5))
        val t = RecipeMath.perPortion(listOf(a, b), 2)
        assertEquals(3.5, t.sugar!!, 1e-9); assertEquals(0.25, t.salt!!, 1e-9); assertNull(t.fiber)
    }
}

class NutrientTest {
    @Test fun goalsForTwoThousandKcal() {
        fun g(n: Nutrient) = n.goal(2000.0, 56.0)
        assertEquals(66.7, g(Nutrient.FAT)!!, 0.05); assertEquals(22.2, g(Nutrient.SAT_FAT)!!, 0.05); assertEquals(250.0, g(Nutrient.CARBS)!!, 0.0)
        assertEquals(30.0, g(Nutrient.FIBER)!!, 0.0); assertEquals(6.0, g(Nutrient.SALT)!!, 0.0); assertEquals(56.0, g(Nutrient.PROTEIN)!!, 0.0); assertNull(g(Nutrient.SUGAR))
        assertTrue(Nutrient.SALT.over(7.0, 6.0)); assertFalse(Nutrient.SALT.over(6.1, 6.0)); assertFalse(Nutrient.FIBER.over(60.0, 30.0))
    }

    @Test fun missingValuesAreMarked() {
        val a = Intake.Item("Brot", 200.0, mapOf(Nutrient.SALT to 1.0)); val b = Intake.Item("Unbekannt", 50.0, mapOf(Nutrient.SALT to null)); val c = Intake.Item("Brot", 200.0, mapOf(Nutrient.SALT to 0.5))
        assertEquals(Amount(1.5, true), Intake.sum(listOf(a, b, c), Nutrient.SALT)); assertEquals(Amount(1.5, false), Intake.sum(listOf(a, c), Nutrient.SALT))
        assertEquals(listOf("Brot" to 1.5), Intake.top(listOf(a, b, c), Nutrient.SALT))
    }

    @Test fun lessonsFitTheWeek() {
        assertEquals(emptyList<Lesson>(), Lessons.personal(WeekFacts(fiber = 31.0, salt = 5.0, satFatShare = 0.09, activeMinutes = 200)))
        assertEquals(listOf("fiber", "salt", "satfat", "move"), Lessons.personal(WeekFacts(15.0, 9.0, 0.15, 0)).map { it.id })
        val ids = (20000L until 20012L).map { Lessons.of(it, WeekFacts()).id }
        assertEquals(12, ids.toSet().size)
        assertEquals("fiber", Lessons.of(20000, WeekFacts(fiber = 10.0)).id)
    }
}
