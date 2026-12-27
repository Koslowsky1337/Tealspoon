package app.tealspoon.core

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/**
 * Alle Berechnungen der App an einer Stelle, jede mit ihrer Quelle.
 * Ausführlich erklärt in docs/BERECHNUNGEN.md.
 */
object Science {
    /** Die verwendeten Formeln und Referenzwerte gelten für Erwachsene. */
    const val MIN_AGE = 18

    const val KJ_PER_KCAL = 4.184

    // ---------- BMI ----------

    /** Gewicht in kg geteilt durch das Quadrat der Größe in m. */
    fun bmi(weightKg: Double, heightCm: Double): Double {
        val m = heightCm / 100.0
        return weightKg / (m * m)
    }

    /** Gewicht, das bei dieser Größe zu einem bestimmten BMI gehört. */
    fun weightAtBmi(bmi: Double, heightCm: Double): Double {
        val m = heightCm / 100.0
        return bmi * m * m
    }

    /** WHO-Einteilung für Erwachsene, wie in der S3-Leitlinie Adipositas (AWMF 050-001, 2024). */
    fun bmiClass(bmi: Double): BmiClass = when {
        bmi < 18.5 -> BmiClass.UNDER
        bmi < 25.0 -> BmiClass.NORMAL
        bmi < 30.0 -> BmiClass.PRE_OBESE
        bmi < 35.0 -> BmiClass.OBESE_1
        bmi < 40.0 -> BmiClass.OBESE_2
        else -> BmiClass.OBESE_3
    }

    /**
     * Taillenumfang geteilt durch Größe, beides in cm. Erfasst Bauchfett, das der BMI nicht sieht.
     * Grenzen nach NICE NG246 (2025), für Erwachsene mit einem BMI unter 35. Die Lancet-Kommission zu Adipositas (2025)
     * empfiehlt, den BMI immer um so ein Maß zu ergänzen.
     */
    fun waistToHeight(waistCm: Double, heightCm: Double): Double = waistCm / heightCm

    fun waistClass(ratio: Double, bmi: Double): WaistClass? = when {
        bmi >= 35.0 || ratio < 0.4 -> null
        ratio < 0.5 -> WaistClass.HEALTHY
        ratio < 0.6 -> WaistClass.INCREASED
        else -> WaistClass.HIGH
    }

    // ---------- Ruheenergieverbrauch ----------

    /**
     * Mifflin MD, St Jeor ST et al., Am J Clin Nutr 1990;51:241-247.
     * Vereinfachte Fassung aus derselben Arbeit, in kcal pro Tag.
     */
    fun restingMifflin(sex: Sex, weightKg: Double, heightCm: Double, ageYears: Int): Double =
        10.0 * weightKg + 6.25 * heightCm - 5.0 * ageYears + if (sex == Sex.MALE) 5.0 else -161.0

    /**
     * Cunningham JJ, Am J Clin Nutr 1991;54:963-969: 370 + 21,6 x fettfreie Masse.
     * In Apps oft "Katch-McArdle" genannt.
     */
    fun restingCunningham(weightKg: Double, bodyFatPercent: Double): Double =
        370.0 + 21.6 * fatFreeMass(weightKg, bodyFatPercent)

    fun fatFreeMass(weightKg: Double, bodyFatPercent: Double): Double =
        weightKg * (1.0 - bodyFatPercent / 100.0)

    fun plausibleBodyFat(percent: Double?): Boolean = percent != null && percent >= 3.0 && percent <= 65.0

    // ---------- Körperfett aus Umfängen ----------

    /**
     * Hodgdon JA, Beckett MB, Naval Health Research Center, Berichte 84-11 (Männer) und 84-29 (Frauen), 1984.
     * Umfänge in cm. Männer: Bauch auf Nabelhöhe. Frauen: schmalste Stelle der Taille plus Hüfte.
     * Dichte nach Hodgdon/Beckett, Umrechnung in Körperfett nach Siri 1961.
     */
    fun bodyFatFromCircumference(sex: Sex, heightCm: Double, neckCm: Double, waistCm: Double, hipCm: Double?): Double? {
        val density = if (sex == Sex.MALE) {
            val d = waistCm - neckCm
            if (d <= 0) return null
            1.0324 - 0.19077 * log10(d) + 0.15456 * log10(heightCm)
        } else {
            val d = waistCm + (hipCm ?: return null) - neckCm
            if (d <= 0) return null
            1.29579 - 0.35004 * log10(d) + 0.22100 * log10(heightCm)
        }
        val percent = 495.0 / density - 450.0
        return percent.takeIf { plausibleBodyFat(it) }
    }

    // ---------- Eiweiß ----------

    /**
     * D-A-CH-Referenzwerte: 0,8 g/kg (19 bis unter 65 Jahre), 1,0 g/kg ab 65.
     */
    fun proteinFactorDge(ageYears: Int): Double = if (ageYears >= 65) 1.0 else 0.8

    /**
     * Die g/kg-Werte gelten für Normalgewicht. Bei Übergewicht rechnet die DGE mit dem
     * Gewicht, das einem BMI von 22 entspricht (DGE, FAQ Protein, 2021).
     */
    fun proteinReferenceWeight(weightKg: Double, heightCm: Double): Double =
        if (bmi(weightKg, heightCm) >= 25.0) weightAtBmi(22.0, heightCm) else weightKg

    /**
     * Eiweiß beim Abnehmen: Eine Auswertung randomisierter Studien (Clin Nutr ESPEN 2024;63:417-426) fand bei Erwachsenen mit
     * Übergewicht Vorteile für die Muskeln ab 1,3 g pro kg und mehr Verlust unter 1,0 g. Bezugsgröße ist dort das tatsächliche
     * Gewicht. Die Deckelung auf das Gewicht bei BMI 30 ist eine Vorsichtsgrenze der App.
     */
    const val PROTEIN_WHEN_LOSING = 1.3

    // ---------- Gegenprobe und eigene Daten ----------

    /**
     * Gesamtverbrauch nach den Gleichungen der US-Akademien (National Academies, Dietary Reference Intakes for Energy, 2023, Tabelle 5-5),
     * abgeleitet aus Messungen mit doppelt markiertem Wasser. Nur zum Vergleich mit Grundumsatz x PAL. Typischer Fehler 339 (Männer) und 246 kcal (Frauen).
     */
    fun totalNationalAcademies(sex: Sex, age: Int, heightCm: Double, weightKg: Double, pal: Double): Double {
        val c = when {
            pal < 1.53 -> if (sex == Sex.MALE) listOf(753.07, 6.50, 14.10) else listOf(584.90, 5.72, 11.71)
            pal < 1.68 -> if (sex == Sex.MALE) listOf(581.47, 8.30, 14.94) else listOf(575.77, 6.60, 12.14)
            pal < 1.85 -> if (sex == Sex.MALE) listOf(1004.82, 6.52, 15.91) else listOf(710.25, 6.54, 12.34)
            else -> if (sex == Sex.MALE) listOf(-517.88, 15.61, 19.11) else listOf(511.83, 9.07, 12.56)
        }
        return c[0] - (if (sex == Sex.MALE) 10.83 else 7.01) * age + c[1] * heightCm + c[2] * weightKg
    }

    /**
     * Verbrauch aus den eigenen Daten der letzten vier Wochen: gegessene Energie minus Energie der Gewichtsänderung.
     * 1 kg entspricht dabei rund 7.700 kcal (Hall KD, Int J Obes 2008;32:573-576). Das Prinzip ist an Messungen geprüft
     * (Sanghvi A et al., Am J Clin Nutr 2015;102:353-358). Erst ab 21 Tagen mit Einträgen und 4 Messungen über 3 Wochen.
     */
    fun measuredNeed(kcalByDay: Map<Long, Double>, weights: List<Pair<Long, Double>>, today: Long): MeasuredNeed? {
        val window = today - 28 until today
        val days = kcalByDay.filterKeys { it in window }.values
        val w = weights.filter { it.first in today - 28..today }
        if (days.size < 21 || w.size < 4 || w.maxOf { it.first } - w.minOf { it.first } < 21) return null
        val pace = trendKgPerWeek(w, 28) ?: return null
        val eaten = days.average()
        return MeasuredNeed(eaten, pace, eaten - pace / 7.0 * 7700.0).takeIf { it.need in 1000.0..6000.0 }
    }

    // ---------- Sport ----------

    /**
     * Kalorien einer Aktivität, ohne den Ruheanteil.
     * 1 MET = 1 kcal pro kg und Stunde (2024 Adult Compendium of Physical Activities,
     * Herrmann SD et al., J Sport Health Sci 2024;13:6-12). Der Ruheanteil (1 MET) steckt
     * schon im Tagesbedarf und wird deshalb abgezogen.
     */
    fun sportNetKcal(met: Double, weightKg: Double, minutes: Int): Double =
        max(0.0, met - 1.0) * weightKg * (minutes / 60.0)

    // ---------- Tagesplan ----------

    fun plan(input: PlanInput): EnergyPlan? {
        val sex = input.sex ?: return null
        val age = input.ageYears ?: return null
        val height = input.heightCm ?: return null
        val weight = input.weightKg ?: return null
        if (height !in 120.0..230.0 || weight !in 30.0..350.0 || age !in 1..120) return null

        val bmi = bmi(weight, height)
        val adult = age >= MIN_AGE
        val useBodyFat = plausibleBodyFat(input.bodyFatPercent)
        val resting = if (useBodyFat) restingCunningham(weight, input.bodyFatPercent!!)
        else restingMifflin(sex, weight, height, age)
        val everyday = resting * input.pal.factor
        val goal = if (allowedGoals(bmi).contains(input.goal)) input.goal else Goal.KEEP
        val sport = if (input.addSport) input.sportKcal else 0.0
        val wanted = everyday + goal.delta + sport
        val target = max(wanted, resting)

        val factor = input.proteinFactor ?: proteinFactorDge(age)
        val proteinWeight = if (factor == PROTEIN_WHEN_LOSING) min(weight, weightAtBmi(30.0, height)) else proteinReferenceWeight(weight, height)
        return EnergyPlan(
            adult = adult,
            bmi = bmi,
            bmiClass = bmiClass(bmi),
            resting = resting,
            usedBodyFat = useBodyFat,
            everyday = everyday,
            goal = goal,
            sport = sport,
            target = target,
            raisedToResting = wanted < resting,
            proteinFactor = factor,
            proteinWeight = proteinWeight,
            protein = factor * proteinWeight,
        )
    }

    /** Bei Untergewicht bietet die App kein Defizit an, bei Normalgewicht nur das kleine. */
    fun allowedGoals(bmi: Double): List<Goal> = when {
        bmi < 18.5 -> listOf(Goal.KEEP, Goal.GAIN)
        bmi < 25.0 -> listOf(Goal.LOSE_SLOW, Goal.KEEP, Goal.GAIN)
        else -> Goal.entries.toList()
    }

    /** Ein Zielgewicht muss im Bereich ab BMI 18,5 liegen. */
    fun targetWeightAllowed(targetKg: Double, heightCm: Double): Boolean = bmi(targetKg, heightCm) >= 18.5

    // ---------- Nährwerte ----------

    /**
     * Brennwert aus den Nährstoffen, Faktoren nach Anhang XIV der EU-Verordnung 1169/2011:
     * Eiweiß und Kohlenhydrate 4, Fett 9, Ballaststoffe 2, Alkohol 7 kcal pro g.
     */
    fun kcalFromNutrients(protein: Double, carbs: Double, fat: Double, fiber: Double = 0.0, alcohol: Double = 0.0): Double =
        4.0 * protein + 4.0 * carbs + 9.0 * fat + 2.0 * fiber + 7.0 * alcohol

    /**
     * Passt der angegebene Brennwert zu den Nährstoffen? Hinweis erst ab deutlicher Abweichung,
     * weil Rundung, Alkohol und Zuckeralkohole kleinere Unterschiede erklären.
     */
    fun nutritionLooksWrong(n: Nutrition): Boolean {
        val carbs = n.carbs ?: return false
        val fat = n.fat ?: return false
        if (n.kcal > 905 || n.protein + carbs + fat > 105) return true
        val low = kcalFromNutrients(n.protein, carbs, fat)
        val high = kcalFromNutrients(n.protein, carbs, fat, n.fiber ?: 0.0)
        val tolerance = max(25.0, 0.2 * high)
        return n.kcal < low - tolerance || n.kcal > high + tolerance
    }

    // ---------- Gewichtsverlauf ----------

    /**
     * Steigung einer Ausgleichsgeraden (kleinste Quadrate) in kg pro Woche.
     * Nur aus gemessenen Werten, erst ab 3 Messungen über mindestens 14 Tage.
     */
    fun trendKgPerWeek(points: List<Pair<Long, Double>>, windowDays: Long = 42): Double? {
        if (points.isEmpty()) return null
        val last = points.maxOf { it.first }
        val p = points.filter { it.first >= last - windowDays }
        if (p.size < 3 || last - p.minOf { it.first } < 14) return null
        val mx = p.map { it.first.toDouble() }.average()
        val my = p.map { it.second }.average()
        val sxx = p.sumOf { (it.first - mx) * (it.first - mx) }
        val sxy = p.sumOf { (it.first - mx) * (it.second - my) }
        return if (sxx == 0.0) null else sxy / sxx * 7.0
    }

    /** Wochen bis zum Zielgewicht bei gleichbleibendem gemessenem Tempo, sonst null. */
    fun weeksToTarget(currentKg: Double, targetKg: Double, kgPerWeek: Double?): Double? {
        val pace = kgPerWeek ?: return null
        val diff = targetKg - currentKg
        if (kotlin.math.abs(pace) < 0.05 || diff * pace <= 0) return null
        return (diff / pace).takeIf { it <= 104 }
    }
}

enum class Sex { MALE, FEMALE }

enum class WaistClass(val label: String) { HEALTHY("im grünen Bereich"), INCREASED("erhöht"), HIGH("stark erhöht") }

/** Im Schnitt gegessen, Gewichtsänderung in kg pro Woche und der Verbrauch, der dazu passt. */
data class MeasuredNeed(val eaten: Double, val kgPerWeek: Double, val need: Double)

enum class BmiClass(val label: String) {
    UNDER("Untergewicht"),
    NORMAL("Normalgewicht"),
    PRE_OBESE("Übergewicht"),
    OBESE_1("Adipositas Grad I"),
    OBESE_2("Adipositas Grad II"),
    OBESE_3("Adipositas Grad III"),
}

/** PAL-Werte der DGE. Bewusst nur für den Alltag, Sport wird einzeln eingetragen. */
enum class Pal(val factor: Double, val title: String, val hint: String) {
    LYING(1.2, "Fast nur sitzen oder liegen", "zum Beispiel bei Gebrechlichkeit"),
    SITTING(1.4, "Überwiegend sitzen", "Büro, wenig Bewegung in der Freizeit"),
    MIXED(1.6, "Sitzen, stehen und gehen", "Labor, Studium, Fahrdienst"),
    STANDING(1.8, "Überwiegend stehen und gehen", "Verkauf, Service, Handwerk, Pflege"),
    HEAVY(2.2, "Körperlich schwere Arbeit", "Bau, Landwirtschaft, Forst"),
}

enum class Goal(val delta: Double, val title: String) {
    LOSE(-500.0, "Abnehmen"),
    LOSE_SLOW(-300.0, "Langsam abnehmen"),
    KEEP(0.0, "Halten"),
    GAIN(300.0, "Zunehmen"),
}

data class PlanInput(
    val sex: Sex?,
    val ageYears: Int?,
    val heightCm: Double?,
    val weightKg: Double?,
    val bodyFatPercent: Double? = null,
    val pal: Pal = Pal.SITTING,
    val goal: Goal = Goal.KEEP,
    val proteinFactor: Double? = null,
    val addSport: Boolean = true,
    val sportKcal: Double = 0.0,
)

data class EnergyPlan(
    val adult: Boolean,
    val bmi: Double,
    val bmiClass: BmiClass,
    val resting: Double,
    val usedBodyFat: Boolean,
    val everyday: Double,
    val goal: Goal,
    val sport: Double,
    val target: Double,
    val raisedToResting: Boolean,
    val proteinFactor: Double,
    val proteinWeight: Double,
    val protein: Double,
)
