package app.tealspoon.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tealspoon.BodyState
import app.tealspoon.MainVm
import app.tealspoon.core.Amount
import app.tealspoon.core.GoalKind
import app.tealspoon.core.Intake
import app.tealspoon.core.Lessons
import app.tealspoon.core.Nutrient
import app.tealspoon.core.Periods
import app.tealspoon.core.Sports
import app.tealspoon.core.WeekFacts
import app.tealspoon.data.DiaryEntry
import app.tealspoon.today

/** Mengen am Tag mit Richtwerten. In Woche und Monat der Durchschnitt aus abgeschlossenen Tagen mit Einträgen. */
class NutrientState(val amounts: Map<Nutrient, Amount>, val goals: Map<Nutrient, Double?>, val items: List<Intake.Item>, val days: Int)

fun nutrientState(range: LongRange, diary: List<DiaryEntry>, body: BodyState): NutrientState {
    val future = range.first > today()
    val all = diary.filter { it.day in range && it.planned == future }
    val days = all.map { it.day }.toSet()
    val counted = if (range.first == range.last) days else (days - today()).ifEmpty { days }
    val n = counted.size.coerceAtLeast(1)
    val items = all.filter { it.day in counted }.map { it.item() }
    val plans = counted.ifEmpty { setOf(range.first) }.mapNotNull { d -> body.planFor(d)?.takeIf { it.adult } }
    val target = plans.map { it.target }.average()
    val protein = plans.map { it.protein }.average()
    return NutrientState(
        Nutrient.entries.associateWith { Intake.sum(items, it).let { a -> Amount(a.value / n, a.partial) } },
        Nutrient.entries.associateWith { if (plans.isEmpty()) null else it.goal(target, protein) }, items, counted.size,
    )
}

private fun amount(n: Nutrient, a: Amount) = (if (a.partial) "≥ " else "") + fmt(a.value, if (n.digits == 0 && a.value > 0 && a.value < 9.5) 1 else n.digits) + " g"

/** Sechs Nährstoffe auf einen Blick. Ein Tipp öffnet die Erklärungen. */
@Composable
fun NutrientGrid(s: NutrientState, onClick: () -> Unit) {
    val rows = listOf(Nutrient.PROTEIN, Nutrient.FIBER, Nutrient.CARBS, Nutrient.FAT, Nutrient.SAT_FAT, Nutrient.SALT).chunked(if (roomy()) 3 else 2)
    val spoken = rows.flatten().joinToString(". ") { n -> "${n.label} ${amount(n, s.amounts.getValue(n))}" + (s.goals[n]?.let { " von ${n.rule} ${fmt(it, n.digits)}" } ?: "") }
    Column(
        Modifier.fillMaxWidth().clip(Corner).clickable(onClickLabel = "Nährstoffe erklären", onClick = onClick)
            .clearAndSetSemantics { contentDescription = "Nährstoffe: $spoken"; onClick("Nährstoffe erklären") { onClick(); true } },
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        rows.forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                r.forEach { n ->
                    val a = s.amounts.getValue(n)
                    val goal = s.goals[n]
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Txt(if (n == Nutrient.SAT_FAT) "davon gesättigt" else n.label, T.small, C.Soft, maxLines = 1, fit = true)
                        Txt(amount(n, a), T.num, if (n.over(a.value, goal)) C.Warn else C.Text)
                        NutrientBar(n, a.value, goal)
                        if (goal != null) Txt("${if (n.kind == GoalKind.MAX) "max. " else if (n.kind == GoalKind.MIN) "Ziel " else "etwa "}${fmt(goal, 0)} g", T.small, C.Soft, maxLines = 1, fit = true)
                    }
                }
            }
        }
    }
}

/** Grün füllt sich ein Ziel, türkis nähert sich eine Grenze, gelb ist sie überschritten. */
@Composable
private fun NutrientBar(n: Nutrient, value: Double, goal: Double?) {
    if (goal == null || goal <= 0) return
    Bar((value / goal).toFloat(), if (n.over(value, goal)) C.Warn else if (n.kind == GoalKind.MIN) C.Leaf else C.Teal, height = 6.dp)
}

@Composable
fun NutrientScreen(vm: MainVm, back: () -> Unit) {
    val day by vm.day.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    val diary by vm.diary.collectAsStateWithLifecycle()
    val body by vm.body.collectAsStateWithLifecycle()
    val range = when (view) { 0 -> day..day; 1 -> Periods.week(day); else -> monthOf(day) }
    val s = remember(range, diary, body) { nutrientState(range, diary, body) }
    Column(Modifier.fillMaxSize()) {
        TopLine("Nährstoffe", back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(26.dp)) {
            Txt(
                when {
                    s.days == 0 -> "Noch keine Einträge. Die Richtwerte siehst du trotzdem."
                    view == 0 -> "${dayTitle(day)}, ${rangeDay(day)}."
                    s.days == 1 -> "Bisher ein Tag mit Einträgen."
                    else -> "Durchschnitt am Tag, aus ${s.days} Tagen mit Einträgen."
                }, T.body, C.Body,
            )
            listOf(Nutrient.PROTEIN, Nutrient.FIBER, Nutrient.CARBS, Nutrient.SUGAR, Nutrient.FAT, Nutrient.SAT_FAT, Nutrient.SALT).forEach { n ->
                val a = s.amounts.getValue(n)
                val goal = s.goals[n]
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Ends {
                        Heading(n.label, modifier = Modifier.padding(end = 12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Txt(amount(n, a), T.num, if (n.over(a.value, goal)) C.Warn else C.Text)
                            if (goal != null) Txt("${n.rule} ${fmt(goal, 0)} g", T.body, C.Soft)
                        }
                    }
                    NutrientBar(n, a.value, goal)
                    Txt(n.text, T.body, C.Body)
                    val top = remember(s) { Intake.top(s.items, n) }
                    if (top.isNotEmpty()) Txt("Am meisten aus: " + top.joinToString(", ") { (name, v) -> "$name ${fmt(v / s.days.coerceAtLeast(1), if (v < 9.5) 1 else 0)} g" }, T.small, C.Text)
                    SourceLink(n.source, n.url)
                }
            }
            if (s.amounts.values.any { it.partial }) Hint("≥ heißt: Bei einem Teil deines Essens fehlt diese Angabe, die echte Menge liegt höher.")
        }
    }
}

private fun rangeDay(day: Long) = java.time.LocalDate.ofEpochDay(day).format(dayShort)

@Composable
fun SourceLink(source: String, url: String) {
    val context = LocalContext.current
    Txt(source, T.small, C.Teal, Modifier.clip(Corner).clickable(onClickLabel = "Quelle öffnen") {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
    }.padding(vertical = 6.dp))
}

/** Jeden Tag ein kurzes Stück Wissen, passend zu den letzten sieben Tagen. */
@Composable
fun LessonCard(diary: List<DiaryEntry>, body: BodyState) {
    val lesson = remember(diary, body) {
        val week = nutrientState(today() - 7..today() - 1, diary, body)
        fun known(n: Nutrient) = week.amounts.getValue(n).takeIf { week.days >= 3 && !it.partial }?.value
        val kcal = if (week.days > 0) week.items.sumOf { it.kcal } / week.days else 0.0
        val sport = body.sportEntries.filterKeys { it in today() - 7..today() - 1 }.values.flatten().sumOf { Sports.activeMinutes(it.code, it.minutes) }
        Lessons.of(
            today(),
            WeekFacts(
                fiber = known(Nutrient.FIBER), salt = known(Nutrient.SALT), satFatShare = known(Nutrient.SAT_FAT)?.takeIf { kcal > 0 }?.let { it * 9 / kcal },
                activeMinutes = sport.takeIf { body.sportDays.keys.count { it >= today() - 7 } >= 3 },
            ),
        )
    }
    Panel {
        Txt("Kurz erklärt", T.small, C.Leaf)
        Gap(2.dp)
        Heading(lesson.title)
        Gap(4.dp)
        Txt(lesson.text, T.body, C.Body)
        SourceLink(lesson.source, lesson.url)
    }
}
