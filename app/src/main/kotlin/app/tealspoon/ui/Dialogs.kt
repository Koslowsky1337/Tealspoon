package app.tealspoon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.tealspoon.MEALS
import app.tealspoon.core.Periods
import app.tealspoon.core.Science
import app.tealspoon.core.Sport
import app.tealspoon.core.Sports
import app.tealspoon.core.Totals
import app.tealspoon.data.DiaryEntry
import app.tealspoon.data.SportEntry
import app.tealspoon.data.searchKey
import app.tealspoon.today
import java.time.LocalDate
import java.time.LocalTime

private const val DAY = 86_400_000L

@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Ground, shape = Corner) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp), content = content)
    }
}

/** Welche Mahlzeit passt zur Uhrzeit? */
fun mealNow(): Int = when (LocalTime.now().hour) {
    in 4..10 -> 0
    in 11..14 -> 1
    in 17..22 -> 2
    else -> 3
}

/** Menge und Mahlzeit wählen, mit sofort sichtbarem Ergebnis. */
@Composable
fun AmountSheet(
    title: String, unit: String, start: Double, meal: Int?, quick: List<Pair<String, Double>>,
    totals: (Double) -> Totals, confirm: String, onClose: () -> Unit,
    modes: List<String>? = null, mode: Int = 0, onMode: (Int) -> Unit = {},
    extra: Pair<String, () -> Unit>? = null, onDelete: (() -> Unit)? = null, deleteText: String = "Eintrag löschen", day: Long? = null, onDay: (Long) -> Unit = {},
    states: List<String> = emptyList(), state: Int = 0, onState: (Int) -> Unit = {},
    onConfirm: (Double, Int) -> Unit,
) {
    var text by remember(mode) { mutableStateOf(plain(start)) }
    var m by remember { mutableIntStateOf(meal ?: 0) }
    val amount = parseNumber(text) ?: 0.0
    val t = totals(amount)
    Sheet(onClose) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Heading(title, T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
            if (modes != null) Segments(modes, mode, onMode)
            if (states.isNotEmpty()) Chips { states.forEachIndexed { i, l -> Chip(l, state == i, { onState(i) }) } }
            Field("Menge", text, { text = it }, Modifier.fillMaxWidth(), number = true, suffix = unit, last = true)
            if (quick.isNotEmpty()) Chips { quick.forEach { (l, v) -> Chip(l, amount == v, { text = plain(v) }) } }
            if (meal != null) Chips { MEALS.forEachIndexed { i, l -> Chip(l, m == i, { m = i }) } }
            if (day != null) DayChips(day, onDay)
            Ends(Modifier.clip(Corner).background(C.Label).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Txt("${fmt(t.kcal)} kcal", T.mid, C.Ink, Modifier.padding(end = 12.dp))
                Txt("${fmt(t.protein, 1)} g Eiweiß", T.mid, C.Ink)
            }
            MainButton(confirm, { onConfirm(amount, m) }, Modifier.fillMaxWidth(), enabled = amount > 0)
            if (extra != null) LineButton(extra.first, extra.second, Modifier.fillMaxWidth())
            if (onDelete != null) LineButton(deleteText, onDelete, Modifier.fillMaxWidth(), color = C.Warn)
        }
    }
}

/** Nur Name und Kalorien. entry: ein vorhandener Eintrag, sonst wird ein neuer angelegt, vielleicht nach dem Vorbild [like]. */
@Composable
fun QuickSheet(
    name: String, meal: Int, confirm: String, onClose: () -> Unit, entry: DiaryEntry? = null, like: DiaryEntry? = entry,
    extra: Pair<String, () -> Unit>? = null, onDelete: (() -> Unit)? = null, onConfirm: (String, Double, Double, Int) -> Unit,
) = Sheet(onClose) {
    var what by remember { mutableStateOf(like?.name ?: name) }
    var kcal by remember { mutableStateOf(plain(like?.kcal?.let { kotlin.math.round(it) })) }
    var protein by remember { mutableStateOf(plain(like?.protein?.takeIf { it > 0 })) }
    var m by remember { mutableIntStateOf(entry?.meal ?: meal) }
    val energy = parseNumber(kcal) ?: 0.0
    val high = energy > 10_000
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Heading(if (entry == null) "Schnelleintrag" else "Eintrag ändern", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
        if (entry == null) Txt("Wenn es keinen Barcode gibt, zum Beispiel im Restaurant. Eine Schätzung reicht.", T.body, C.Body)
        Field("Name", what, { what = it.take(80) }, (if (what.isEmpty()) rememberAutoFocus() else Modifier).fillMaxWidth())
        FieldPair(
            { Field("Kalorien", kcal, { kcal = it }, it, number = true, suffix = "kcal", error = if (high) "Zu hoch" else null) },
            { Field("Eiweiß", protein, { protein = it }, it, number = true, suffix = "g", hint = "Freiwillig", last = true) },
        )
        Chips { MEALS.forEachIndexed { i, l -> Chip(l, m == i, { m = i }) } }
        MainButton(confirm, { onConfirm(what.trim(), energy, parseNumber(protein) ?: 0.0, m) }, Modifier.fillMaxWidth(), enabled = what.isNotBlank() && energy > 0 && !high)
        if (extra != null) LineButton(extra.first, extra.second, Modifier.fillMaxWidth())
        if (onDelete != null) LineButton("Eintrag löschen", onDelete, Modifier.fillMaxWidth(), color = C.Warn)
    }
}

val WEEKDAYS = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

private fun chipDay(day: Long): String = when (day - today()) {
    0L -> "Heute"
    1L -> "Morgen"
    else -> LocalDate.ofEpochDay(day).let { "${WEEKDAYS[it.dayOfWeek.value - 1]} ${it.dayOfMonth}.${it.monthValue}." }
}

/** Heute oder einer der nächsten Tage. */
@Composable
private fun DayChips(day: Long, onDay: (Long) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val days = (today()..today() + 7).toList().let { if (day in it) it else it + day }
    days.forEach { d -> Chip(chipDay(d), d == day, { onDay(d) }) }
}

/** Einen Tag auf einen oder mehrere andere kopieren. Dort gilt alles als geplant. */
@Composable
fun CopySheet(from: Long, count: Int, onClose: () -> Unit, onCopy: (Set<Long>) -> Unit) = Sheet(onClose) {
    var picked by remember { mutableStateOf(emptySet<Long>()) }
    Heading("Diesen Tag kopieren", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
    Gap(4.dp)
    Txt(if (count == 1) "Der Eintrag wird an den gewählten Tagen eingeplant." else "Alle $count Einträge werden an den gewählten Tagen eingeplant.", T.body, C.Body)
    Gap(14.dp)
    val start = maxOf(today(), Periods.week(from).first)
    Chips { (start..start + 14).filter { it != from }.forEach { d -> Chip(chipDay(d), d in picked, { picked = if (d in picked) picked - d else picked + d }) } }
    Gap(16.dp)
    MainButton(when (picked.size) { 0 -> "Tage wählen"; 1 -> "Auf einen Tag kopieren"; else -> "Auf ${picked.size} Tage kopieren" }, { onCopy(picked) }, Modifier.fillMaxWidth(), enabled = picked.isNotEmpty())
}

/** Einfache Rückfrage. */
@Composable
fun AskSheet(title: String, text: String, confirm: String, onClose: () -> Unit, onConfirm: () -> Unit) = Sheet(onClose) {
    Heading(title, T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
    Gap(8.dp)
    Txt(text, T.body, C.Body)
    Gap(18.dp)
    MainButton(confirm, onConfirm, Modifier.fillMaxWidth())
    Gap(10.dp)
    LineButton("Abbrechen", onClose, Modifier.fillMaxWidth(), color = C.Outline)
}

@Composable
fun NameSheet(title: String, label: String, start: String, confirm: String, onClose: () -> Unit, onConfirm: (String) -> Unit) = Sheet(onClose) {
    var name by remember { mutableStateOf(start) }
    Heading(title, T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
    Gap(12.dp)
    val save = if (name.isNotBlank()) ({ onConfirm(name.trim()) }) else null
    Field(label, name, { name = it.take(80) }, rememberAutoFocus().fillMaxWidth(), last = true, onDone = save)
    Gap(14.dp)
    MainButton(confirm, { save?.invoke() }, Modifier.fillMaxWidth(), enabled = save != null)
}

@Composable
fun DateDialog(start: Long?, max: Long, onClose: () -> Unit, onPick: (Long) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = start?.times(DAY),
        yearRange = 1910..java.time.LocalDate.ofEpochDay(max).year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= max * DAY
        },
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            MainButton("Übernehmen", { state.selectedDateMillis?.let { onPick(Math.floorDiv(it, DAY)) } }, Modifier.padding(end = 12.dp, bottom = 12.dp), enabled = state.selectedDateMillis != null)
        },
        dismissButton = { LineButton("Abbrechen", onClose, Modifier.padding(bottom = 12.dp), color = C.Outline) },
    ) { DatePicker(state, showModeToggle = false) }
}

/** Sport eintragen: Sportart, Dauer, Kalorien. Geschätzt nach MET oder selbst eingetragen. */
@Composable
fun SportSheet(day: Long, kg: Double?, edit: SportEntry?, onClose: () -> Unit, onDelete: () -> Unit, onSave: (SportEntry) -> Unit) {
    var sport by remember { mutableStateOf(Sports.byCode(edit?.code)) }
    var other by remember { mutableStateOf(edit?.code == Sports.OTHER) }
    var otherName by remember { mutableStateOf(if (edit?.code == Sports.OTHER) edit.name else "") }
    var query by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf(edit?.minutes?.toString() ?: "30") }
    var own by remember { mutableStateOf(edit?.takeIf { !it.estimated }?.let { plain(it.kcal) } ?: "") }

    Sheet(onClose) {
        val s = sport
        if (s == null && !other) {
            Heading("Welche Sportart?", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
            Gap(12.dp)
            SearchBox(query, { query = it }, "Sportart suchen")
            Gap(6.dp)
            val list = Sports.all.filter { searchKey(query) in searchKey(it.name) }
            val scroll = rememberLazyListState()
            LaunchedEffect(query) { scroll.scrollToItem(0) }
            LazyColumn(Modifier.heightIn(max = 420.dp), scroll) {
                items(list, key = { it.code }) { x: Sport ->
                    Row(Modifier.fillMaxWidth().clickable { sport = x }.padding(vertical = 13.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Txt(x.name, T.medium, modifier = Modifier.weight(1f))
                        if (kg != null) Txt("${fmt(Science.sportNetKcal(x.met, kg, 30))} kcal in 30 min", T.small, C.Soft)
                    }
                    Rule()
                }
                item {
                    Row(Modifier.fillMaxWidth().clickable { other = true }.padding(vertical = 13.dp)) { Txt("Andere Sportart", T.strong, C.Teal) }
                }
            }
        } else {
            val min = minutes.toIntOrNull() ?: 0
            val estimate = if (s != null && kg != null) Science.sportNetKcal(s.met, kg, min) else null
            val typed = parseNumber(own)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Heading(s?.name ?: "Andere Sportart", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight), modifier = Modifier.weight(1f))
                    Txt("Ändern", T.button, C.Teal, Modifier.clip(Corner).clickable { sport = null; other = false }.padding(12.dp))
                }
                if (other) Field("Sportart", otherName, { otherName = it.take(40) }, Modifier.fillMaxWidth())
                Field("Dauer", minutes, { v -> if (v.length <= 3) minutes = v.filter { it.isDigit() } }, Modifier.fillMaxWidth(), number = true, suffix = "min")
                Chips { listOf(20, 30, 45, 60, 90).forEach { v -> Chip("$v min", min == v, { minutes = "$v" }) } }
                Field(
                    "Verbrannte kcal", own, { own = it }, Modifier.fillMaxWidth(), number = true, suffix = "kcal", last = true,
                    hint = (if (estimate == null) "" else "Nur falls gemessen. ") + "Von Uhr oder Gerät: die aktiven Kalorien, nicht die gesamten.",
                )
                LabelCard {
                    val value = typed ?: estimate
                    Txt(if (value == null) "Trage die Kalorien ein" else "${fmt(value)} kcal", T.mid, C.Ink)
                    Txt(
                        when {
                            typed != null -> "Dein eigener Wert."
                            estimate != null -> "Geschätzt aus Sportart, Dauer und ${fmtAmount(kg!!)} kg. Dein Ruheverbrauch ist schon abgezogen."
                            s != null -> "Mit deinem Gewicht im Bereich Körper schätzt die App den Wert für dich."
                            else -> "Für eigene Sportarten gibt es keine Schätzung."
                        },
                        T.small, C.InkSoft,
                    )
                }
                val value = typed ?: estimate
                MainButton("Sport speichern", {
                    onSave(
                        SportEntry(
                            id = edit?.id ?: 0, day = day, code = s?.code ?: Sports.OTHER, name = s?.name ?: otherName.trim().ifEmpty { "Sport" },
                            minutes = min, kcal = value ?: 0.0, estimated = typed == null,
                        ),
                    )
                }, Modifier.fillMaxWidth(), enabled = min > 0 && value != null)
                if (edit != null) LineButton("Eintrag löschen", onDelete, Modifier.fillMaxWidth(), color = C.Warn)
            }
        }
    }
}
