package app.tealspoon

import app.tealspoon.core.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.log10

class ScienceTest {
    private fun near(expected: Double, actual: Double, tol: Double = 0.01) = assertEquals(expected, actual, tol)

    @Test fun bmiAndWhoClasses() {
        near(25.88, Science.bmi(82.0, 178.0))
        assertEquals(BmiClass.UNDER, Science.bmiClass(18.49))
        assertEquals(BmiClass.NORMAL, Science.bmiClass(18.5))
        assertEquals(BmiClass.NORMAL, Science.bmiClass(24.99))
        assertEquals(BmiClass.PRE_OBESE, Science.bmiClass(25.0))
        assertEquals(BmiClass.OBESE_1, Science.bmiClass(30.0))
        assertEquals(BmiClass.OBESE_2, Science.bmiClass(35.0))
        assertEquals(BmiClass.OBESE_3, Science.bmiClass(40.0))
    }

    @Test fun mifflinMatchesPublishedEquation() {
        near(1767.5, Science.restingMifflin(Sex.MALE, 82.0, 178.0, 34))
        near(1349.0, Science.restingMifflin(Sex.FEMALE, 64.0, 168.0, 36)) // 640 + 1050 - 180 - 161
        // Ungerundete Fassung derselben Arbeit: 9,99 W + 6,25 H - 4,92 A + 166 (Mann) - 161
        for (w in listOf(50.0, 80.0, 120.0)) for (a in listOf(20, 45, 75)) {
            val raw = 9.99 * w + 6.25 * 175 - 4.92 * a + 166 - 161
            near(raw, Science.restingMifflin(Sex.MALE, w, 175.0, a), 8.0)
        }
    }

    @Test fun cunningham1991() {
        near(65.6, Science.fatFreeMass(82.0, 20.0))
        near(1786.96, Science.restingCunningham(82.0, 20.0))
    }

    @Test fun navyBodyFatBothPublishedFormsAgree() {
        // Zweite, unabhängige Schreibweise (Zoll) aus Hodgdon & Friedl 1999, DTIC ADA370158.
        val inch = 2.54
        for (waist in listOf(80.0, 90.0, 105.0)) {
            val metric = Science.bodyFatFromCircumference(Sex.MALE, 178.0, 39.0, waist, null)!!
            val imperial = 86.010 * log10((waist - 39.0) / inch) - 70.041 * log10(178.0 / inch) + 36.76
            near(imperial, metric, 0.6)
        }
        for (waist in listOf(68.0, 78.0, 92.0)) {
            val metric = Science.bodyFatFromCircumference(Sex.FEMALE, 168.0, 33.0, waist, 100.0)!!
            val imperial = 163.205 * log10((waist + 100.0 - 33.0) / inch) - 97.684 * log10(168.0 / inch) - 78.387
            near(imperial, metric, 0.8)
        }
        assertNull(Science.bodyFatFromCircumference(Sex.MALE, 178.0, 40.0, 39.0, null))
        assertNull(Science.bodyFatFromCircumference(Sex.FEMALE, 168.0, 33.0, 70.0, null))
    }

    @Test fun proteinFollowsDge() {
        near(0.8, Science.proteinFactorDge(64)); near(1.0, Science.proteinFactorDge(65))
        // Beispiel der DGE: 1,70 m und 80 kg ergeben 63 kg Referenzgewicht und 50 g Eiweiß.
        near(63.6, Science.proteinReferenceWeight(80.0, 170.0), 0.1)
        near(50.9, 0.8 * Science.proteinReferenceWeight(80.0, 170.0), 0.1)
        near(65.0, Science.proteinReferenceWeight(65.0, 170.0))
    }

    @Test fun sportCountsOnlyExtraEnergy() {
        near(533.0, Science.sportNetKcal(7.5, 82.0, 60))
        near(0.0, Science.sportNetKcal(1.0, 82.0, 60))
        near(266.5, Science.sportNetKcal(7.5, 82.0, 30))
    }

    private val base = PlanInput(Sex.MALE, 34, 178.0, 82.0, 20.0, Pal.SITTING, Goal.LOSE)

    @Test fun planAddsUp() {
        val p = Science.plan(base.copy(sportKcal = 200.0))!!
        near(1786.96 * 1.4, p.everyday)
        near(1786.96 * 1.4 - 500 + 200, p.target)
        near(0.8 * 22 * 1.78 * 1.78, p.protein)
        assertTrue(p.usedBodyFat)
        near(1786.96 * 1.4 - 500, Science.plan(base.copy(sportKcal = 200.0, addSport = false))!!.target)
        near(1767.5, Science.plan(base.copy(bodyFatPercent = null))!!.resting)
    }

    @Test fun neverBelowResting() {
        val p = Science.plan(PlanInput(Sex.FEMALE, 60, 160.0, 70.0, null, Pal.LYING, Goal.LOSE))!!
        assertTrue(p.raisedToResting)
        near(p.resting, p.target)
    }

    @Test fun noDeficitWhenUnderweight() {
        val p = Science.plan(PlanInput(Sex.FEMALE, 30, 170.0, 52.0, null, Pal.MIXED, Goal.LOSE))!!
        assertEquals(BmiClass.UNDER, p.bmiClass)
        assertEquals(Goal.KEEP, p.goal)
        near(p.everyday, p.target)
        assertFalse(Science.targetWeightAllowed(52.0, 170.0))
        assertTrue(Science.targetWeightAllowed(54.0, 170.0))
    }

    @Test fun minorsAndNonsense() {
        assertFalse(Science.plan(base.copy(ageYears = 16))!!.adult)
        assertNull(Science.plan(base.copy(heightCm = 17.8)))
        assertNull(Science.plan(base.copy(weightKg = null)))
        assertFalse(Science.plan(base.copy(bodyFatPercent = 0.0))!!.usedBodyFat)
    }

    @Test fun euEnergyFactors() {
        near(61.8, Science.kcalFromNutrients(11.0, 4.0, 0.2))
        assertFalse(Science.nutritionLooksWrong(Nutrition(63.0, 11.0, 0.2, 0.1, 4.0, 4.0, 0.0, 0.13)))
        assertTrue(Science.nutritionLooksWrong(Nutrition(264.0, 11.0, 0.2, 0.1, 4.0, 4.0, 0.0, 0.13))) // kJ als kcal
        assertFalse(Science.nutritionLooksWrong(Nutrition(884.0, 0.0, 99.8, 14.0, 0.0)))
    }

    @Test fun trend() {
        val falling = (0..6).map { it * 7L to 84.0 - it * 0.25 }
        near(-0.25, Science.trendKgPerWeek(falling)!!, 1e-6)
        assertNull(Science.trendKgPerWeek(falling.take(2)))
        assertNull(Science.trendKgPerWeek(listOf(0L to 80.0, 1L to 79.0, 2L to 78.0)))
        near(16.0, Science.weeksToTarget(82.0, 78.0, -0.25)!!)
        assertNull(Science.weeksToTarget(82.0, 78.0, 0.2))
    }

    @Test fun waistToHeightFollowsNice() {
        assertEquals(0.5, Science.waistToHeight(89.0, 178.0), 1e-9)
        assertEquals(WaistClass.HEALTHY, Science.waistClass(0.49, 24.0)); assertEquals(WaistClass.INCREASED, Science.waistClass(0.5, 27.0)); assertEquals(WaistClass.HIGH, Science.waistClass(0.6, 31.0))
        assertNull(Science.waistClass(0.55, 36.0)); assertNull(Science.waistClass(0.38, 19.0))
    }

    /** Beispiel von Hand: 753,07 - 10,83 x 34 + 6,50 x 178 + 14,10 x 82 = 2698,05. */
    @Test fun nationalAcademies2023() {
        assertEquals(2698.05, Science.totalNationalAcademies(Sex.MALE, 34, 178.0, 82.0, 1.4), 0.01)
        assertEquals(575.77 - 7.01 * 45 + 6.60 * 165 + 12.14 * 68, Science.totalNationalAcademies(Sex.FEMALE, 45, 165.0, 68.0, 1.6), 0.01)
    }

    /** Grundumsatz x PAL liegt für übliche Körpermaße innerhalb von 15 % der neuen Gleichungen. */
    @Test fun ourNeedAgreesWithTheNewEquations() {
        for (sex in Sex.entries) for (age in listOf(25, 40, 60)) for (h in listOf(165.0, 180.0)) for (bmi in listOf(21.0, 25.0, 30.0)) for (pal in listOf(1.4, 1.6, 1.8)) {
            val w = Science.weightAtBmi(bmi, h)
            val ours = Science.restingMifflin(sex, w, h, age) * pal
            val new = Science.totalNationalAcademies(sex, age, h, w, pal)
            assertTrue("$sex $age $h $bmi $pal: $ours / $new", ours / new in 0.85..1.15)
        }
    }

    @Test fun needFromOwnData() {
        val eaten = (1L..28L).associate { 100L - it to 2300.0 }
        val losing = listOf(72L to 83.0, 79L to 82.5, 86L to 82.0, 93L to 81.5, 100L to 81.0)
        assertEquals(2850.0, Science.measuredNeed(eaten, losing, 100)!!.need, 0.5) // 0,5 kg pro Woche = 550 kcal am Tag
        assertNull(Science.measuredNeed(eaten.filterKeys { it > 90 }, losing, 100)); assertNull(Science.measuredNeed(eaten, losing.take(3), 100))
    }

    @Test fun moreProteinWhileLosing() {
        val p = Science.plan(PlanInput(Sex.MALE, 34, 178.0, 82.0, goal = Goal.LOSE, proteinFactor = 1.3))!!
        assertEquals(106.6, p.protein, 0.01)
        assertEquals(1.3 * Science.weightAtBmi(30.0, 178.0), Science.plan(PlanInput(Sex.MALE, 34, 178.0, 130.0, proteinFactor = 1.3))!!.protein, 0.01)
    }
}
