package app.tealspoon.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tealspoon.BodyState
import app.tealspoon.MEALS
import app.tealspoon.MainVm
import app.tealspoon.core.Achievements
import app.tealspoon.core.Totals
import app.tealspoon.data.DiaryEntry
import app.tealspoon.data.SportAnswer
import app.tealspoon.data.SportEntry
import app.tealspoon.today
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayLong = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)
val dayShort: DateTimeFormatter = DateTimeFormatter.ofPattern("d. MMMM", Locale.GERMANY)

fun dayTitle(day: Long): String = when (day - today()) {
    0L -> "Heute"
    -1L -> "Gestern"
    1L -> "Morgen"
    else -> LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEEE", Locale.GERMANY))
}

@Composable
fun TodayScreen(vm: MainVm, go: (String) -> Unit) {
    val day by vm.day.collectAsStateWithLifecycle()
    val diary by vm.diary.collectAsStateWithLifecycle()
    val body by vm.body.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val entries = remember(diary, day) { diary.filter { it.day == day } }
    val plan = remember(body, day) { body.planFor(day) }
    var picking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<DiaryEntry?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f).clip(Corner).clickable(onClickLabel = "Datum wählen") { picking = true }) {
                Heading(dayTitle(day), T.h1)
                Txt(LocalDate.ofEpochDay(day).format(dayLong), T.body, C.Soft)
            }
            RoundButton(I.Trophy, "Erfolge", { go("achievements") })
            RoundButton(I.Back, "Vorheriger Tag", { vm.day.value = day - 1 })
            RoundButton(I.Next, "Nächster Tag", { vm.day.value = day + 1 }, enabled = day < today() + 7)
        }

        val kcal = entries.sumOf { it.kcal }
        if (plan == null || !plan.adult) {
            LabelCard {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Txt(fmt(kcal), T.big, C.Ink); Txt("kcal gegessen", T.strong, C.Ink, Modifier.padding(bottom = 5.dp))
                }
                Txt("${fmt(entries.sumOf { it.protein }, 1)} g Eiweiß", T.strong, C.Ink)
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
            DayLabel(entries, plan.target, plan.sport)
            val protein = entries.sumOf { it.protein }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Txt("Eiweiß", T.strong)
                    Row { Txt("${fmt(protein)} g", T.strong); Txt(" von ${fmt(plan.protein)} g", T.body, C.Soft) }
                }
                Bar((protein / plan.protein).toFloat(), C.Leaf)
            }
        }

        if (day <= today()) SportCard(vm, body, day)

        MEALS.forEachIndexed { i, name ->
            val list = entries.filter { it.meal == i }
            Column {
                Row(Modifier.fillMaxWidth().clickable(onClickLabel = "$name eintragen") { go("pick/diary/$day/$i") }, verticalAlignment = Alignment.CenterVertically) {
                    Heading(name, modifier = Modifier.weight(1f))
                    if (list.isNotEmpty()) Txt("${fmt(list.sumOf { it.kcal })} kcal, ${fmt(list.sumOf { it.protein })} g", T.body, C.Soft)
                    Icon(I.Plus, null, tint = C.Teal, modifier = Modifier.padding(start = 10.dp, top = 11.dp, bottom = 11.dp).size(24.dp))
                }
                Rule(C.LineStrong)
                list.forEach { e ->
                    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Eintrag ändern") { editing = e }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Txt(e.name, T.body, maxLines = 2)
                            Txt(amountText(e.amount, e.unit), T.small, C.Soft)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Txt(fmt(e.kcal), T.num)
                            Txt("${fmt(e.protein, 1)} g", T.num.copy(fontSize = T.small.fontSize), C.Leaf)
                        }
                    }
                }
            }
        }

        val streak = Achievements.currentStreak(stats.diaryDays, today())
        if (day == today() && streak >= 2) Hint("$streak Tage in Folge eingetragen.", icon = I.Flame)
    }

    if (picking) DateDialog(day, today() + 7, { picking = false }) { vm.day.value = it; picking = false }
    editing?.let { e ->
        val per = if (e.amount > 0) 1.0 / e.amount else 0.0
        AmountSheet(
            title = e.name, unit = if (e.unit == "Portion") "Portionen" else e.unit, start = e.amount, meal = e.meal, quick = emptyList(),
            totals = { a -> Totals(e.kcal * per * a, e.protein * per * a) }, confirm = "Änderung speichern", onClose = { editing = null },
            onDelete = { vm.delete(e); editing = null },
        ) { a, m -> vm.changeAmount(e, a, m); editing = null }
    }
}

/** Der Tag als Barcode: jeder Block ist ein Eintrag, seine Breite entspricht den Kalorien. */
@Composable
private fun DayLabel(entries: List<DiaryEntry>, target: Double, sport: Double) {
    val eaten = entries.sumOf { it.kcal }
    val left = target - eaten
    LabelCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Txt(fmt(kotlin.math.abs(left)), T.big, C.Ink)
                Txt(if (left >= 0) "kcal übrig" else "kcal darüber", T.strong, C.Ink, Modifier.padding(bottom = 5.dp))
            }
            Txt("Ziel ${fmt(target)}", T.medium, C.InkSoft, Modifier.padding(bottom = 5.dp))
        }
        Gap(12.dp)
        DayBarcode(entries.map { it.kcal }, target, Modifier.fillMaxWidth().height(80.dp).semantics { contentDescription = "Tagesbarcode: ${fmt(eaten)} von ${fmt(target)} Kilokalorien" })
        Gap(8.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Txt("${fmt(eaten)} gegessen", T.small, C.Ink)
            if (sport > 0) Txt("${fmt(sport)} durch Sport im Ziel", T.small, C.InkSoft)
        }
    }
}

@Composable
fun DayBarcode(kcal: List<Double>, target: Double, modifier: Modifier) {
    Canvas(modifier) {
        val unit = 1.dp.toPx()
        val widths = floatArrayOf(3f, 1.5f, 4.5f, 2f, 1.5f, 5f, 2.5f, 1.5f, 3.5f, 2f)
        val total = maxOf(target, kcal.sum(), 1.0)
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
        for (v in kcal) {
            sum += v
            val end = (sum / total).toFloat() * size.width
            fill(end - gap / 2, C.Ink)
            x = end + gap / 2
        }
        fill(size.width, C.LabelEmpty)
    }
}

/** Die tägliche Frage nach dem Sport: Ja, Nein, Später. */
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
            if (answer == SportAnswer.LATER) { Gap(4.dp); Txt(if (now) "Du wolltest es später eintragen. Du bekommst heute Abend eine Erinnerung." else "Noch offen.", T.small, C.Soft) }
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
