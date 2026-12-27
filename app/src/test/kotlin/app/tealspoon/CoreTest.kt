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
