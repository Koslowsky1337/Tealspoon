package app.tealspoon.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import app.tealspoon.BodyState
import app.tealspoon.MEALS
import app.tealspoon.MainVm
import app.tealspoon.PLAN_DAYS
import app.tealspoon.core.Achievements
import app.tealspoon.core.BackupRule
import app.tealspoon.core.DaySum
import app.tealspoon.core.Overview
import app.tealspoon.core.Periods
import app.tealspoon.core.SportTime
import app.tealspoon.core.Sports
import app.tealspoon.core.Totals
import app.tealspoon.data.DiaryEntry
import app.tealspoon.data.SportAnswer
import app.tealspoon.data.SportEntry
import app.tealspoon.daySum
import app.tealspoon.today
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Locale

private val dayLong = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)
val dayShort: DateTimeFormatter = DateTimeFormatter.ofPattern("d. MMMM", Locale.GERMANY)

fun dayTitle(day: Long): String = when (day - today()) {
    0L -> "Heute"
    -1L -> "Gestern"
    1L -> "Morgen"
    else -> LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEEE", Locale.GERMANY))
}

private val monthName = DateTimeFormatter.ofPattern("MMMM", Locale.GERMANY)

fun monthOf(day: Long): LongRange = LocalDate.ofEpochDay(day).withDayOfMonth(1).let { it.toEpochDay() until it.plusMonths(1).toEpochDay() }

private fun date(day: Long) = LocalDate.ofEpochDay(day)

private fun weekTitle(day: Long): String = when ((Periods.week(day).first - Periods.week(today()).first) / 7) {
    0L -> "Diese Woche"
    -1L -> "Letzte Woche"
    1L -> "Nächste Woche"
    else -> "Woche ${date(day).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
}

/** "21. bis 27. Dezember", über den Monatswechsel "28. Dezember bis 3. Januar". */
fun rangeText(from: Long, to: Long): String {
    val same = date(from).month == date(to).month
    return "${if (same) "${date(from).dayOfMonth}." else date(from).format(dayShort)} bis ${date(to).format(dayShort)}"
}

/** Startseite. Sie öffnet immer mit heute, Woche und Monat liegen einen Tipp daneben. */
@Composable
fun TodayScreen(vm: MainVm, go: (String) -> Unit) {
    val day by vm.day.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    val diary by vm.diary.collectAsStateWithLifecycle()
    val body by vm.body.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    val last = today() + PLAN_DAYS
    BackHandler(day != today() || view != 0) { vm.showToday() }
    val scroll = rememberScrollState()
    LaunchedEffect(view) { scroll.scrollTo(0) }

    fun step(n: Int) {
        vm.day.value = when (view) {
            0 -> day + n
            1 -> day + n * 7
            else -> date(day).withDayOfMonth(1).plusMonths(n.toLong()).toEpochDay()
        }.coerceAtMost(last)
    }
    fun openDay(d: Long) {
        vm.day.value = d
        vm.view.value = 0
    }
    val range = when (view) { 0 -> day..day; 1 -> Periods.week(day); else -> monthOf(day) }

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f).clip(Corner).clickable(onClickLabel = "Datum wählen") { picking = true }) {
                Heading(when (view) { 0 -> dayTitle(day); 1 -> weekTitle(day); else -> date(day).format(monthName) }, T.h1, fit = true)
                Txt(when (view) { 0 -> date(day).format(dayLong); 1 -> rangeText(range.first, range.last); else -> "${date(day).year}" }, T.body, C.Soft)
            }
            RoundButton(I.Info, "Hilfe", { go("help") }, Modifier.spot("help"))
            RoundButton(I.Trophy, "Erfolge", { go("achievements") }, Modifier.spot("trophy"))
            RoundButton(I.Settings, "Einstellungen", { go("settings") })
        }
        Row(Modifier.spot("range"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Segments(listOf("Tag", "Woche", "Monat"), view, { v ->
                // Zurück zum Tag heißt zurück zu heute, solange heute im gezeigten Zeitraum liegt.
                if (v == 0 && today() in range) vm.day.value = today()
                vm.view.value = v
            }, Modifier.weight(1f))
            val unit = when (view) { 0 -> "Tag"; 1 -> "Woche"; else -> "Monat" }
            RoundButton(I.Back, if (view == 1) "Vorherige Woche" else "Vorheriger $unit", { step(-1) })
            RoundButton(I.Next, if (view == 1) "Nächste Woche" else "Nächster $unit", { step(1) }, Modifier.spot("next"), enabled = range.last < last)
        }
        when (view) {
            0 -> DayView(vm, day, diary, body, go)
            1 -> WeekView(vm, range, diary, body, ::openDay, go)
            else -> MonthView(range, diary, body, ::openDay, go)
        }
    }
    if (picking) DateDialog(day, last, { picking = false }) { vm.day.value = it; picking = false }
}

@Composable
private fun DayView(vm: MainVm, day: Long, diary: List<DiaryEntry>, body: BodyState, go: (String) -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val entries = remember(diary, day) { diary.filter { it.day == day } }
    val (planned, eaten) = remember(entries) { entries.partition { it.planned } }
    val plan = remember(body, day) { body.planFor(day) }
    var editing by remember { mutableStateOf<DiaryEntry?>(null) }
    var copying by remember { mutableStateOf(false) }
    val future = day > today()
    // An kommenden Tagen geht es um den Plan, sonst um das Gegessene.
    val shown = if (future) planned else eaten

    if (day == today()) NewsCard(vm, body, diary, go)

    if (plan == null || !plan.adult) {
        LabelCard(Modifier.spot("label")) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Txt(fmt(shown.sumOf { it.kcal }), T.big, C.Ink); Txt(if (future) "kcal geplant" else "kcal gegessen", T.strong, C.Ink, Modifier.padding(bottom = 5.dp))
            }
            Txt("${fmt(shown.sumOf { it.protein }, 1)} g Eiweiß", T.strong, C.Ink)
        }
        if (body.loaded && plan == null) {
            Panel {
                Heading("Wie viel brauchst du am Tag?")
                Gap(4.dp)
                Txt("Mit Größe, Gewicht und Alter berechnet die App deinen Bedarf und zeigt hier dein Tagesziel.", T.body, C.Body)
                Gap(14.dp)
                MainButton("Angaben eintragen", { go("body/0") }, Modifier.fillMaxWidth())
            }
        }
    } else {
        DayLabel(eaten, planned, plan.target, plan.sport, future)
        Box(Modifier.spot("nutrients")) { NutrientGrid(remember(diary, body, day) { nutrientState(day..day, diary, body) }) { go("nutrients") } }
    }

    if (!future) Box(Modifier.spot("sport")) { SportCard(vm, body, day) }
    if (future && entries.isEmpty()) Hint("Plane hier dein Essen. Es zählt erst mit, wenn du es an dem Tag abhakst.")

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (!future && planned.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(if (planned.size == 1) "Ein Eintrag ist noch geplant." else "${planned.size} Einträge sind noch geplant.", T.body, C.Body, Modifier.weight(1f))
            Txt("Alles gegessen", T.button, C.Teal, Modifier.clip(Corner).clickable { vm.markEaten(planned) }.padding(vertical = 12.dp, horizontal = 6.dp))
        }
        MEALS.forEachIndexed { i, name ->
            val list = entries.filter { it.meal == i }
            val sum = list.filter { it.planned == future }
            Column {
                Row((if (i == 0) Modifier.spot("meal") else Modifier).fillMaxWidth().clickable(onClickLabel = if (future) "$name planen" else "$name eintragen") { go("pick/diary/$day/$i") }, verticalAlignment = Alignment.CenterVertically) {
                    Heading(name, modifier = Modifier.weight(1f))
                    if (sum.isNotEmpty()) Txt("${fmt(sum.sumOf { it.kcal })} kcal, ${fmt(sum.sumOf { it.protein })} g", T.body, C.Soft)
                    Icon(I.Plus, null, tint = C.Teal, modifier = Modifier.padding(start = 10.dp, top = 11.dp, bottom = 11.dp).size(24.dp))
                }
                Rule(C.LineStrong)
                list.forEach { e -> EntryRow(e, !future, { vm.markEaten(listOf(e)) }) { editing = e } }
            }
        }
    }

    if (entries.isNotEmpty()) LineButton("Diesen Tag kopieren", { copying = true }, Modifier.fillMaxWidth(), color = C.Outline)
    // Auch heute erreichbar, sobald für die nächsten Tage etwas geplant ist.
    if (if (future) planned.isNotEmpty() else day == today() && diary.any { it.planned && it.day in day..day + 6 })
        LineButton("Einkaufsliste", { go(if (future) "shopping/2" else "shopping/0") }, Modifier.fillMaxWidth())

    val streak = Achievements.currentStreak(stats.diaryDays, today())
    if (day == today()) {
        LessonCard(diary, body)
        if (streak >= 2) Hint("$streak Tage in Folge eingetragen.", icon = I.Flame)
    }

    if (copying) CopySheet(day, entries.size, { copying = false }) { vm.copyDay(day, it); copying = false }
    editing?.let { e ->
        val per = if (e.amount > 0) 1.0 / e.amount else 0.0
        val extra = when {
            future -> null
            e.planned -> "Als gegessen abhaken" to { vm.markEaten(listOf(e)); editing = null }
            day == today() -> "Nur geplant" to { vm.markPlanned(e); editing = null }
            else -> null
        }
        if (e.quick) QuickSheet(e.name, e.meal, "Änderung speichern", { editing = null }, e, extra = extra, onDelete = { vm.delete(e); editing = null }) { name, kcal, protein, m ->
            vm.changeQuick(e, name, kcal, protein, m); editing = null
        } else AmountSheet(
            title = e.name, unit = if (e.unit == "Portion") "Portionen" else e.unit, start = e.amount, meal = e.meal, quick = emptyList(),
            totals = { a -> Totals(e.kcal * per * a, e.protein * per * a) }, confirm = "Änderung speichern", onClose = { editing = null },
            extra = extra,
            onDelete = { vm.delete(e); editing = null },
        ) { a, m -> vm.changeAmount(e, a, m); editing = null }
    }
}

/** Ein Eintrag. Geplantes ist blasser und lässt sich mit dem Kreis abhaken. */
@Composable
private fun EntryRow(e: DiaryEntry, canTick: Boolean, tick: () -> Unit, open: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (e.planned && canTick) Box(
            Modifier.padding(end = 6.dp).size(44.dp).clip(CircleShape).clickable(role = Role.Checkbox, onClick = tick).semantics { contentDescription = "${e.name} als gegessen abhaken" },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(24.dp).border(2.dp, C.Teal, CircleShape)) }
        Row(Modifier.weight(1f).clickable(onClickLabel = "Eintrag ändern", onClick = open).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val faded = e.planned && canTick
            Column(Modifier.weight(1f)) {
                Txt(e.name, T.body, if (faded) C.Soft else C.Text, maxLines = 2)
                Txt((if (e.quick) "Schnelleintrag" else amountText(e.amount, e.unit)) + if (faded) ", geplant" else "", T.small, C.Soft)
            }
            Column(horizontalAlignment = Alignment.End) {
                Txt(fmt(e.kcal), T.num, if (faded) C.Soft else C.Text)
                if (!e.quick || e.protein > 0) Txt("${fmt(e.protein, 1)} g", T.num.copy(fontSize = T.small.fontSize), if (faded) C.Soft else C.Leaf)
            }
        }
    }
}

/** Höchstens ein Hinweis auf einmal, der wichtigste zuerst. */
@Composable
private fun NewsCard(vm: MainVm, body: BodyState, diary: List<DiaryEntry>, go: (String) -> Unit) {
    val update by vm.update.collectAsStateWithLifecycle()
    val changes by vm.prefs.changes.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val first = remember(diary) { diary.firstOrNull { !it.planned }?.let { LocalDate.ofEpochDay(it.day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() } }
    key(changes) {
        val p = vm.prefs
        when {
            update.found != null && now > p.updateHiddenUntil -> UpdateCard(vm, update)
            body.checkDue(today()) -> CheckCard(vm, body, go)
            BackupRule.due(now, p.backupAt, first, p.backupUri != null, p.backupFailedAt > 0, p.backupHiddenUntil) -> BackupCard(vm, go)
        }
    }
}

/** Alle paar Wochen: Stimmen Gewicht, Alltag und Ziel noch? */
@Composable
private fun CheckCard(vm: MainVm, body: BodyState, go: (String) -> Unit) {
    var weight by remember { mutableStateOf(false) }
    val p = body.profile
    val w = body.weights.last()
    Panel {
        Heading("Stimmen deine Angaben noch?")
        Gap(4.dp)
        Txt("${fmt(w.kg, 1)} kg vom ${date(w.day).format(dayShort)}, ${fmtAmount(p.heightCm ?: 0.0)} cm. Alltag: ${p.pal.title}. Ziel: ${p.goal.title}.", T.body, C.Body)
        Gap(12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MainButton("Stimmt noch", { vm.confirmProfile() }, Modifier.weight(1f))
            LineButton("Neues Gewicht", { weight = true }, Modifier.weight(1f))
        }
        Txt("Andere Angaben ändern", T.button, C.Teal, Modifier.clip(Corner).clickable { vm.confirmProfile(); go("body/0") }.padding(top = 14.dp, bottom = 4.dp))
    }
    if (weight) NumberSheet("Gewicht heute", "kg", w.kg, 30.0..350.0, "Am besten morgens und ohne Kleidung wiegen.", { weight = false }) { vm.saveWeight(today(), it); vm.confirmProfile(); weight = false }
}

/** Der Tag als Barcode: jeder Block ist ein Eintrag, seine Breite entspricht den Kalorien. Geplantes steht blasser dahinter. */
@Composable
private fun DayLabel(eaten: List<DiaryEntry>, planned: List<DiaryEntry>, target: Double, sport: Double, future: Boolean) {
    val sum = eaten.sumOf { it.kcal }
    val plan = planned.sumOf { it.kcal }
    val left = target - sum
    LabelCard(Modifier.spot("label")) {
        Ends {
            Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Txt(fmt(if (future) plan else kotlin.math.abs(left)), T.big, C.Ink)
                Txt(if (future) "kcal geplant" else if (left >= 0) "kcal übrig" else "kcal darüber", T.strong, C.Ink, Modifier.padding(bottom = 5.dp))
            }
            Txt("Ziel ${fmt(target)}", T.medium, C.InkSoft, Modifier.padding(bottom = 5.dp))
        }
        Gap(12.dp)
        DayBarcode(
            eaten.map { it.kcal }, planned.map { it.kcal }, target,
            Modifier.fillMaxWidth().height(80.dp).semantics { contentDescription = "Tagesbarcode: ${fmt(sum)} von ${fmt(target)} Kilokalorien" + if (plan > 0) ", ${fmt(plan)} geplant" else "" },
        )
        if (!future) {
            Gap(8.dp)
            Ends {
                Txt("${fmt(sum)} gegessen" + if (plan > 0) ", ${fmt(plan)} geplant" else "", T.small, C.Ink, Modifier.padding(end = 12.dp))
                if (sport > 0) Txt("${fmt(sport)} durch Sport im Ziel", T.small, C.InkSoft)
            }
        }
    }
}

@Composable
fun DayBarcode(kcal: List<Double>, planned: List<Double>, target: Double, modifier: Modifier) {
    Canvas(modifier) {
        val unit = 1.dp.toPx()
        val widths = floatArrayOf(3f, 1.5f, 4.5f, 2f, 1.5f, 5f, 2.5f, 1.5f, 3.5f, 2f)
        val total = maxOf(target, kcal.sum() + planned.sum(), 1.0)
        var x = 0f
        var k = 0
        fun fill(end: Float, color: Color) {
            while (x < end - unit) {
                val w = minOf(widths[k % 10] * unit, end - x)
                drawRect(color, Offset(x, 0f), Size(w, size.height))
                x += w + (1.4f + (k % 3) * .6f) * unit
                k++
            }
        }
        var sum = 0.0
        val gap = 7 * unit
        for ((list, color) in listOf(kcal to C.Ink, planned to C.Planned)) for (v in list) {
            sum += v
            val end = (sum / total).toFloat() * size.width
            fill(end - gap / 2, color)
            x = end + gap / 2
        }
        fill(size.width, C.LabelEmpty)
    }
}

// ---------- Woche und Monat ----------

@Composable
private fun rememberDays(range: LongRange, diary: List<DiaryEntry>, body: BodyState): List<DaySum> = remember(range, diary, body) {
    val byDay = diary.filter { it.day in range }.groupBy { it.day }
    range.map { daySum(it, byDay[it].orEmpty(), body) }
}

private fun averageText(o: Overview): String = when {
    o.averageDays == 0 -> "Noch keine Einträge in diesem Zeitraum."
    o.onlyToday -> "Bisher nur der heutige Tag."
    o.averageDays == 1 -> "Durchschnitt aus einem Tag mit Einträgen, ohne heute."
    else -> "Durchschnitt aus ${o.averageDays} Tagen mit Einträgen, ohne heute."
}

@Composable
private fun WeekView(vm: MainVm, range: LongRange, diary: List<DiaryEntry>, body: BodyState, openDay: (Long) -> Unit, go: (String) -> Unit) {
    val days = rememberDays(range, diary, body)
    val o = remember(days) { Overview(days, today()) }
    val future = range.first > today()
    LabelCard {
        Ends {
            Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val withPlan = days.filter { it.planned > 0 }
                Txt(if (future) (if (withPlan.isEmpty()) "0" else fmt(withPlan.map { it.planned }.average())) else o.kcal?.let { fmt(it) } ?: "0", T.big, C.Ink)
                Txt(if (future) "kcal am Tag geplant" else "kcal am Tag", T.strong, C.Ink, Modifier.padding(bottom = 5.dp))
            }
            (if (future) days.mapNotNull { it.target }.takeIf { it.isNotEmpty() }?.average() else o.target)?.let { Txt("Ziel ${fmt(it)}", T.medium, C.InkSoft, Modifier.padding(bottom = 5.dp)) }
        }
        Gap(14.dp)
        val scale = days.maxOf { maxOf(it.target ?: 0.0, it.kcal + it.planned, 1.0) }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { days.forEach { DayColumn(it, scale, Modifier.weight(1f)) { openDay(it.day) } } }
        if (!future) { Gap(10.dp); Txt(averageText(o), T.small, C.InkSoft) }
    }
    if (o.averageDays > 0 || days.any { it.planned > 0 }) NutrientGrid(remember(range, diary, body) { nutrientState(range, diary, body) }) { go("nutrients") }

    if (!future) Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(I.Run, null, tint = C.Teal, modifier = Modifier.size(24.dp))
            Heading("Bewegung")
        }
        Gap(12.dp)
        Numbers(C.Text, C.Soft, fmt(o.sportDays.toDouble()) to if (o.sportDays == 1) "Sporttag" else "Sporttage", fmt(o.sportMinutes.toDouble()) to "Minuten", fmt(o.sportKcal) to "kcal")
        Gap(14.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Txt("Aktive Minuten", T.strong)
            Row { Txt("${o.activeMinutes}", T.strong); Txt(" von ${Sports.WHO_MINUTES}", T.body, C.Soft) }
        }
        Gap(8.dp)
        Bar(o.activeMinutes / Sports.WHO_MINUTES.toFloat(), C.Teal)
        Gap(10.dp)
        Txt("Die WHO empfiehlt mindestens 150 Minuten Ausdauer pro Woche. Anstrengendes zählt doppelt. Dazu kommt Krafttraining an zwei Tagen, das hier nicht mitzählt.", T.small, C.Soft)
    }

    if (range.last >= today()) {
        val window = if (future) range else today()..today() + 6
        val count = diary.count { it.planned && it.day in window }
        Panel {
            Heading("Essensplan")
            Gap(4.dp)
            if (count == 0) {
                Txt("Tippe oben auf einen kommenden Tag und trag ein, was du essen willst. Daraus macht die App eine Einkaufsliste.", T.body, C.Body)
                Gap(12.dp)
                val next = maxOf(range.first, today() + 1)
                LineButton("${dayTitle(next)} planen", { openDay(next) }, Modifier.fillMaxWidth())
            } else {
                Txt((if (count == 1) "Ein Eintrag geplant" else "$count Einträge geplant") + (if (future) "." else ", ab heute für sieben Tage."), T.body, C.Body)
                Gap(12.dp)
                MainButton("Einkaufsliste", { go(if (future) "shopping/1" else "shopping/0") }, Modifier.fillMaxWidth())
            }
        }
    }
}

/** Ein Wochentag als stehender Barcode: dunkel gegessen, mittel geplant, hell bis zum Ziel. */
@Composable
private fun DayColumn(d: DaySum, scale: Double, modifier: Modifier, onClick: () -> Unit) {
    val name = date(d.day).format(DateTimeFormatter.ofPattern("EEEE", Locale.GERMANY))
    val text = "$name: ${fmt(d.kcal)} kcal" + (if (d.planned > 0) ", ${fmt(d.planned)} geplant" else "") + if (d.sport) ", Sport" else ""
    val now = d.day == today()
    Column(
        modifier.clip(Corner).background(if (now) C.LabelTint else Color.Transparent).clickable(onClick = onClick).clearAndSetSemantics { contentDescription = text }.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val unit = 1.dp.toPx()
            val stripes = listOf(3f, 1.5f, 5f, 2f, 3.5f)
            val gap = 2f
            val width = (stripes.sum() + gap * (stripes.size - 1)) * unit
            fun y(v: Double) = size.height * (1 - (v / scale).toFloat())
            var x = (size.width - width) / 2
            stripes.forEach { w ->
                fun part(from: Double, to: Double, c: Color) { if (to > from) drawRect(c, Offset(x, y(to)), Size(w * unit, y(from) - y(to))) }
                part(d.kcal + d.planned, d.target ?: 0.0, if (now) C.LabelLine else C.LabelEmpty)
                part(d.kcal, d.kcal + d.planned, C.Planned)
                part(0.0, d.kcal, C.Ink)
                x += (w + gap) * unit
            }
        }
        Txt(name.take(2), if (now) T.strong.copy(fontSize = T.small.fontSize) else T.small, C.Ink)
        Box(Modifier.size(16.dp)) { if (d.sport) Icon(I.Run, null, tint = C.Ink, modifier = Modifier.size(16.dp)) }
    }
}

@Composable
private fun Numbers(main: Color, soft: Color, vararg items: Pair<String, String>) = Row(Modifier.fillMaxWidth()) {
    items.forEach { (v, l) -> Column(Modifier.weight(1f).padding(end = 6.dp)) { Txt(v, T.mid, main, maxLines = 1, fit = true); Txt(l, T.small, soft, maxLines = 1, fit = true) } }
}

@Composable
private fun MonthView(range: LongRange, diary: List<DiaryEntry>, body: BodyState, openDay: (Long) -> Unit, go: (String) -> Unit) {
    val days = rememberDays(range, diary, body)
    val o = remember(days) { Overview(days, today()) }
    val past = days.count { it.day <= today() }
    MonthGrid(range.first) { d, number, modifier ->
        val s = days[(d - range.first).toInt()]
        val now = d == today()
        val ratio = s.target?.let { ((s.kcal + s.planned) / it).toFloat() } ?: if (s.logged || s.planned > 0) 1f else 0f
        val text = "$number., " + when { s.logged -> "${fmt(s.kcal)} kcal"; s.planned > 0 -> "geplant"; else -> "nichts eingetragen" } + if (s.sport) ", Sport" else ""
        Box(
            modifier.aspectRatio(1f).clip(Corner).background(if (s.logged) C.Active else C.Surface).then(if (now) Modifier.border(2.dp, C.Text, Corner) else Modifier)
                .clickable(enabled = d <= today() + PLAN_DAYS) { openDay(d) }.clearAndSetSemantics { contentDescription = text },
            contentAlignment = Alignment.Center,
        ) {
            Txt("$number", if (now) T.strong else T.body, if (s.logged || now) C.Text else C.Soft)
            if (s.sport) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(7.dp).clip(CircleShape).background(C.Leaf))
            if (ratio > 0) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(ratio.coerceIn(.08f, 1f)).height(4.dp).background(if (s.logged) C.Teal else C.Outline))
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf("Gegessen" to C.Teal, "Geplant" to C.Outline, "Sport" to C.Leaf).forEach { (l, c) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Dot(c); Txt(l, T.small, C.Soft) }
        }
    }
    if (past > 0) LabelCard {
        Numbers(C.Ink, C.InkSoft, "${o.loggedDays} von $past" to "Tage notiert", fmt(o.sportDays.toDouble()) to if (o.sportDays == 1) "Sporttag" else "Sporttage", fmt(o.sportMinutes.toDouble()) to "Minuten")
        if (o.averageDays > 0) {
            Gap(12.dp)
            Rule(C.LabelLine)
            Ends(Modifier.padding(vertical = 7.dp)) { Txt("Kalorien am Tag", T.body, C.Ink, Modifier.padding(end = 12.dp)); Txt(fmt(o.kcal!!) + (o.target?.let { " von ${fmt(it)}" } ?: ""), T.strong, C.Ink) }
            Rule(C.LabelLine)
        }
        Gap(8.dp)
        Txt(averageText(o), T.small, C.InkSoft)
    }
    if (o.averageDays > 0) NutrientGrid(remember(range, diary, body) { nutrientState(range, diary, body) }) { go("nutrients") }
}

/** Die tägliche Frage nach dem Sport: Ja, Nein, Später. */
/** Verspricht nur eine Erinnerung, die auch kommen kann. */
@Composable
private fun laterText(today: Boolean): String {
    if (!today) return "Noch offen."
    val context = LocalContext.current
    // Nach der Frage von Android, ob die App benachrichtigen darf, wird neu gelesen.
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val allowed = remember(state) { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    return "Du wolltest es später eintragen." + when {
        !allowed -> " Eine Erinnerung kommt nicht, weil Benachrichtigungen für Tealspoon aus sind."
        LocalTime.now() < SportTime.EVENING -> " Du bekommst heute Abend eine Erinnerung."
        else -> ""
    }
}

@Composable
fun SportCard(vm: MainVm, body: BodyState, day: Long, onSaved: () -> Unit = {}) {
    val answer = body.sportDays[day]
    val list = body.sportEntries[day].orEmpty()
    var sheet by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<SportEntry?>(null) }
    val ask = rememberNotificationPermission()

    Panel {
        val now = day == today()
        if (answer == null || answer == SportAnswer.LATER || (answer == SportAnswer.YES && list.isEmpty())) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(I.Run, null, tint = C.Teal, modifier = Modifier.size(24.dp))
                Heading(if (now) "Hast du heute Sport gemacht?" else "Hast du an dem Tag Sport gemacht?", modifier = Modifier.weight(1f))
            }
            if (answer == SportAnswer.LATER) { Gap(4.dp); Txt(laterText(now), T.small, C.Soft) }
            Gap(12.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MainButton("Ja", { edit = null; sheet = true }, Modifier.weight(1f))
                LineButton("Nein", { vm.answerSport(day, SportAnswer.NO); onSaved() }, Modifier.weight(1f), color = C.Outline)
                if (now && answer != SportAnswer.LATER) LineButton("Später", { ask(); vm.answerSport(day, SportAnswer.LATER) }, Modifier.weight(1f), color = C.Outline)
            }
        } else if (answer == SportAnswer.NO) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(I.Run, null, tint = C.Soft, modifier = Modifier.size(24.dp))
                Txt("Kein Sport", T.strong, C.Body, Modifier.weight(1f))
                Txt("Eintragen", T.button, C.Teal, Modifier.clip(Corner).clickable { edit = null; sheet = true }.padding(12.dp))
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(I.Run, null, tint = C.Teal, modifier = Modifier.size(24.dp))
                Heading("Sport", modifier = Modifier.weight(1f))
                Txt("${fmt(list.sumOf { it.kcal })} kcal", T.num)
            }
            list.forEach { e ->
                Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Sport ändern") { edit = e; sheet = true }.padding(vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Txt(e.name, T.body, modifier = Modifier.weight(1f))
                    Txt("${e.minutes} min", T.body, C.Soft)
                }
            }
            Txt("Weiteren Sport eintragen", T.button, C.Teal, Modifier.clip(Corner).clickable { edit = null; sheet = true }.padding(vertical = 10.dp))
        }
    }
    if (sheet) SportSheet(day, body.weightOn(day), edit, { sheet = false }, { edit?.let { vm.delete(it) }; sheet = false }) { vm.saveSport(it); sheet = false; onSaved() }
}

/** Die Sportfrage als Blatt, geöffnet aus der Benachrichtigung. */
@Composable
fun SportQuestion(vm: MainVm, direct: Boolean, onClose: () -> Unit) {
    val body by vm.body.collectAsStateWithLifecycle()
    var yes by remember { mutableStateOf(direct) }
    if (!body.loaded) return
    val day = today()
    if (yes) SportSheet(day, body.weightOn(day), null, onClose, onClose) { vm.saveSport(it); onClose() }
    else Sheet(onClose) {
        Heading("Hast du heute Sport gemacht?", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
        Gap(16.dp)
        MainButton("Ja, eintragen", { yes = true }, Modifier.fillMaxWidth())
        Gap(10.dp)
        LineButton("Nein, heute nicht", { vm.answerSport(day, SportAnswer.NO); onClose() }, Modifier.fillMaxWidth(), color = C.Outline)
    }
}

@Composable
fun Dot(color: Color) = androidx.compose.foundation.layout.Box(Modifier.size(10.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color))
