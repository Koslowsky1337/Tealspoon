package app.tealspoon.ui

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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tealspoon.BodyState
import app.tealspoon.MainVm
import app.tealspoon.core.BmiClass
import app.tealspoon.core.DatePart
import app.tealspoon.core.DateTyping
import app.tealspoon.core.EnergyPlan
import app.tealspoon.core.Goal
import app.tealspoon.core.Pal
import app.tealspoon.core.Science
import app.tealspoon.core.Sex
import app.tealspoon.data.SportAnswer
import app.tealspoon.data.WeightEntry
import app.tealspoon.today
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

@Composable
fun BodyScreen(vm: MainVm, start: Int, go: (String) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(start) }
    val body by vm.body.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Heading("Körper", T.h1, modifier = Modifier.weight(1f), fit = true)
            RoundButton(I.Info, "Hilfe", { go(if (tab == 2) "help?topic=sport" else "help?topic=body") })
            GapW(6.dp)
            RoundButton(I.Settings, "Einstellungen und Backup", { go("settings") })
        }
        Segments(listOf("Bedarf", "Gewicht", "Sport"), tab, { tab = it }, Modifier.spot("body"))
        if (body.loaded) when (tab) {
            0 -> NeedTab(vm, body, go)
            1 -> WeightTab(vm, body)
            else -> SportTab(vm, body)
        }
    }
}

@Composable
private fun ValueRow(label: String, value: String?, onClick: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Txt(label, T.body, modifier = Modifier.weight(1f))
            Txt(value ?: "Eintragen", if (value == null) T.button else T.strong, if (value == null) C.Teal else C.Text, align = TextAlign.End)
        }
        Rule()
    }
}

@Composable
private fun NeedTab(vm: MainVm, body: BodyState, go: (String) -> Unit) {
    val p = body.profile
    val plan = body.planFor(today())
    val age = body.ageOn(today())
    var sheet by remember { mutableStateOf("") }

    if (plan != null) PlanLabel(plan, p.waistCm?.let { w -> p.heightCm?.let { h -> Science.waistToHeight(w, h) } })
    MeasuredPanel(vm, body)
    if (plan != null && plan.adult && plan.goal.delta < 0 && p.proteinFactor == null) Panel {
        Heading("Mehr Eiweiß beim Abnehmen")
        Gap(4.dp)
        Txt("Ab 1,3 g pro kg behältst du beim Abnehmen eher deine Muskeln. Das wären für dich ${fmt(Science.PROTEIN_WHEN_LOSING * minOf(body.currentKg ?: 0.0, Science.weightAtBmi(30.0, p.heightCm ?: 0.0)))} g am Tag statt ${fmt(plan.protein)} g.", T.body, C.Body)
        Gap(12.dp)
        LineButton("Eiweißziel erhöhen", { vm.saveProfile { it.copy(proteinFactor = Science.PROTEIN_WHEN_LOSING) } }, Modifier.fillMaxWidth())
    }
    if (plan != null && !plan.adult) Hint("Die Formeln und Grenzwerte gelten für Erwachsene. Unter 18 Jahren zeigt die App deshalb kein Tagesziel. Eine Kinderärztin oder ein Kinderarzt kann den Bedarf einschätzen.", warn = true)
    if (plan == null) Hint("Trag Geschlecht, Geburtsdatum, Größe und Gewicht ein, dann berechnet die App deinen Bedarf.")

    Column {
        FlowRow(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Txt("Geschlecht", T.body, modifier = Modifier.padding(end = 12.dp, top = 6.dp, bottom = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Weiblich", p.sex == Sex.FEMALE, { vm.saveProfile { it.copy(sex = Sex.FEMALE) } })
                Chip("Männlich", p.sex == Sex.MALE, { vm.saveProfile { it.copy(sex = Sex.MALE) } })
            }
        }
        Rule()
        ValueRow("Geburtsdatum", p.birthDay?.let { "${LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("d.M.yyyy"))}, $age Jahre" }) { sheet = "birth" }
        ValueRow("Größe", p.heightCm?.let { "${fmtAmount(it)} cm" }) { sheet = "height" }
        ValueRow("Gewicht", body.currentKg?.let { "${fmt(it, 1)} kg" }) { sheet = "weight" }
        ValueRow("Taille (freiwillig)", p.waistCm?.let { "${fmtAmount(it)} cm" }) { sheet = "waist" }
        ValueRow("Körperfett (freiwillig)", p.bodyFat?.let { "${fmt(it, 1)} %" }) { sheet = "fat" }
        ValueRow("Alltag ohne Sport", p.pal.title) { sheet = "pal" }
        ValueRow("Eiweiß", plan?.let { "${fmt(it.proteinFactor, 1)} g pro kg" } ?: "automatisch") { sheet = "protein" }
    }

    if (plan != null && plan.adult) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("Dein Ziel")
        val allowed = Science.allowedGoals(plan.bmi)
        Chips { Goal.entries.forEach { g -> Chip(g.title, plan.goal == g, { vm.saveProfile { it.copy(goal = g) } }, enabled = g in allowed) } }
        Txt(goalText(plan), T.body, C.Body)
        if (Goal.LOSE_SLOW !in allowed) Hint("Bei Untergewicht bietet die App kein Abnehmen an. Sprich mit einer Ärztin oder einem Arzt, wenn du ungewollt abnimmst.", warn = true)
        else if (Goal.LOSE !in allowed) Txt("Bei Normalgewicht gibt es nur das kleine Defizit.", T.small, C.Soft)
    }

    Row(
        Modifier.fillMaxWidth().clip(Corner).toggleable(p.addSport, role = Role.Switch) { on -> vm.saveProfile { it.copy(addSport = on) } }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Txt("Sport zum Tagesziel zählen", T.strong)
            Txt("Verbrannte kcal erhöhen das Ziel an dem Tag.", T.small, C.Soft)
        }
        Switch(p.addSport, null)
    }
    LineButton("So wird gerechnet", { go("science") }, Modifier.fillMaxWidth())

    when (sheet) {
        "birth" -> BirthSheet(p.birthDay, { sheet = "" }) { d -> vm.saveProfile { it.copy(birthDay = d) }; sheet = "" }
        "height" -> NumberSheet("Größe", "cm", p.heightCm, 120.0..230.0, "Gib die Größe in Zentimetern an, zum Beispiel 178.", { sheet = "" }) { v -> vm.saveProfile { it.copy(heightCm = v) }; sheet = "" }
        "weight" -> NumberSheet("Gewicht", "kg", body.currentKg, 30.0..350.0, "Am besten morgens und ohne Kleidung wiegen.", { sheet = "" }) { v -> vm.saveWeight(today(), v); sheet = "" }
        "waist" -> NumberSheet("Taille", "cm", p.waistCm, 40.0..200.0, "Mitte zwischen unterster Rippe und Beckenknochen, knapp über dem Nabel. Normal ausatmen, dann messen.", { sheet = "" }) { v -> vm.saveProfile { it.copy(waistCm = v) }; sheet = "" }
        "fat" -> FatSheet(body, { sheet = "" }) { v -> vm.saveProfile { it.copy(bodyFat = v) }; sheet = "" }
        "pal" -> Sheet({ sheet = "" }) {
            Heading("Dein Alltag", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
            Gap(4.dp)
            Txt("Ohne Sport, den trägst du täglich ein.", T.body, C.Body)
            Gap(8.dp)
            Pal.entries.forEach { x -> Choice(x.title, "${x.hint} (PAL ${fmt(x.factor, 1)})", x == p.pal) { vm.saveProfile { it.copy(pal = x) }; sheet = "" } }
        }
        "protein" -> Sheet({ sheet = "" }) {
            Heading("Eiweiß pro kg Körpergewicht", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
            Gap(8.dp)
            Choice("Empfehlung der DGE", if ((age ?: 0) >= 65) "1,0 g pro kg ab 65 Jahren" else "0,8 g pro kg, reicht auch bei Freizeitsport", p.proteinFactor == null) { vm.saveProfile { it.copy(proteinFactor = null) }; sheet = "" }
            Choice("1,3 g pro kg beim Abnehmen", "Hilft, Muskeln zu erhalten. Gerechnet mit deinem tatsächlichen Gewicht.", p.proteinFactor == Science.PROTEIN_WHEN_LOSING) { vm.saveProfile { it.copy(proteinFactor = Science.PROTEIN_WHEN_LOSING) }; sheet = "" }
            listOf(1.2 to "Ab 5 Stunden Training pro Woche, unterer Bereich", 1.6 to "Ab 5 Stunden Training pro Woche, mittlerer Bereich", 2.0 to "Ab 5 Stunden Training pro Woche, oberer Bereich").forEach { (f, t) ->
                Choice("${fmt(f, 1)} g pro kg", t, p.proteinFactor == f) { vm.saveProfile { it.copy(proteinFactor = f) }; sheet = "" }
            }
            Gap(10.dp)
            Hint("Bei einer Nierenerkrankung bitte ärztlich klären, wie viel Eiweiß gut für dich ist.")
        }
    }
}

/** Was sagen die eigenen Einträge? Erscheint erst, wenn genug Daten da sind. */
@Composable
private fun MeasuredPanel(vm: MainVm, body: BodyState) {
    val diary by vm.diary.collectAsStateWithLifecycle()
    val m = remember(diary, body.weights) {
        Science.measuredNeed(diary.filter { !it.planned }.groupBy { it.day }.mapValues { (_, l) -> l.sumOf { it.kcal } }, body.weights.map { it.day to it.kg }, today())
    } ?: return
    if (body.planFor(today())?.adult != true) return
    Panel {
        Heading("Aus deinen Einträgen: etwa ${fmt(kotlin.math.round(m.need / 50) * 50)} kcal")
        Gap(4.dp)
        val change = if (kotlin.math.abs(m.kgPerWeek) < 0.05) "dein Gewicht gehalten" else "${fmt(kotlin.math.abs(m.kgPerWeek), 1)} kg pro Woche ${if (m.kgPerWeek < 0) "abgenommen" else "zugenommen"}"
        Txt("In den letzten vier Wochen hast du im Schnitt ${fmt(m.eaten)} kcal gegessen und $change. Daraus ergibt sich dein Verbrauch samt Sport. Fehlende Einträge machen den Wert zu niedrig.", T.body, C.Body)
    }
}

fun goalText(plan: EnergyPlan): String = when {
    plan.raisedToResting -> "Das Defizit würde dich unter deinen Grundumsatz bringen. Das Tagesziel bleibt deshalb beim Grundumsatz."
    plan.goal == Goal.LOSE -> "500 kcal weniger als dein Bedarf, wie es die ärztliche Leitlinie zum Abnehmen empfiehlt."
    plan.goal == Goal.LOSE_SLOW -> "300 kcal weniger als dein Bedarf."
    plan.goal == Goal.GAIN -> "300 kcal mehr als dein Bedarf. Wie viel für Muskelaufbau ideal ist, ist wissenschaftlich noch offen, das ist ein vorsichtiger Wert."
    else -> "So viel, wie du voraussichtlich verbrauchst."
}

@Composable
fun PlanLabel(plan: EnergyPlan, waistRatio: Double? = null) = LabelCard {
    if (plan.adult) {
        Ends {
            Txt("Tagesziel", T.h2, C.Ink, Modifier.padding(bottom = 5.dp, end = 12.dp))
            Txt("${fmt(plan.target)} kcal", T.big.copy(fontSize = T.h1.fontSize * 1.25f), C.Ink)
        }
        Gap(4.dp)
        LabelRow("Eiweiß", "${fmt(plan.protein)} g")
        LabelRow("Grundumsatz", "${fmt(plan.resting)} kcal")
        LabelRow("Bedarf im Alltag", "${fmt(plan.everyday)} kcal")
        if (plan.sport > 0) LabelRow("Sport heute", "+ ${fmt(plan.sport)} kcal")
        if (plan.goal != Goal.KEEP) LabelRow(plan.goal.title, "${if (plan.goal.delta > 0) "+" else "−"} ${fmt(kotlin.math.abs(plan.goal.delta))} kcal")
    }
    val waist = waistRatio?.takeIf { plan.adult }?.let { Science.waistClass(it, plan.bmi) }
    LabelRow("BMI", if (plan.adult) "${fmt(plan.bmi, 1)}, ${plan.bmiClass.label}" else fmt(plan.bmi, 1))
    if (waist != null) LabelRow("Taille zu Größe", "${fmt(waistRatio, 2)}, ${waist.label}")
    if (plan.adult) {
        Rule(C.LabelLine)
        Gap(8.dp)
        val method = if (plan.usedBodyFat) "Mit deinem Körperfettanteil gerechnet." else "Aus Alter, Größe und Gewicht geschätzt. Genauer wird es mit dem Körperfettanteil."
        Txt("$method Bei einzelnen Menschen kann er um mehr als 10 % abweichen.", T.small, C.InkSoft)
        if (waist != null) Txt("Faustregel: Die Taille sollte weniger als die Hälfte der Größe messen.", T.small, C.InkSoft)
        else if (plan.bmiClass != BmiClass.NORMAL) Txt("Der BMI unterscheidet nicht zwischen Muskeln und Fett. Mit deiner Taille wird das Bild vollständiger.", T.small, C.InkSoft)
    }
}

@Composable
private fun LabelRow(l: String, v: String) {
    Rule(C.LabelLine)
    Ends(Modifier.padding(vertical = 6.dp)) { Txt(l, T.body, C.Ink, Modifier.padding(end = 12.dp)); Txt(v, T.strong, C.Ink) }
}

@Composable
fun Choice(title: String, text: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(Corner).clickable(role = Role.RadioButton, onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) { Txt(title, T.strong, if (on) C.Teal else C.Text); Txt(text, T.small, C.Soft) }
        if (on) Icon(I.Check, "Ausgewählt", tint = C.Teal, modifier = Modifier.size(24.dp))
    }
    Rule()
}

@Composable
fun NumberSheet(title: String, unit: String, start: Double?, range: ClosedFloatingPointRange<Double>, hint: String, onClose: () -> Unit, onSave: (Double) -> Unit) = Sheet(onClose) {
    var text by remember { mutableStateOf(plain(start)) }
    val v = parseNumber(text)
    Heading(title, T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
    Gap(12.dp)
    val save = if (v != null && v in range) ({ onSave(v) }) else null
    Field(title, text, { text = it }, rememberAutoFocus().fillMaxWidth(), number = true, suffix = unit, last = true, hint = hint, onDone = save,
        error = if (v != null && text.length >= 3 && v !in range) "Möglich sind ${fmt(range.start)} bis ${fmt(range.endInclusive)} $unit" else null)
    Gap(14.dp)
    MainButton("Speichern", { save?.invoke() }, Modifier.fillMaxWidth(), enabled = save != null)
}

@Composable
private fun BirthSheet(start: Long?, onClose: () -> Unit, onSave: (Long) -> Unit) = Sheet(onClose) {
    Heading("Geburtsdatum", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
    Gap(12.dp)
    BirthForm(start, "Speichern", onSave)
}

/** Tag, Monat, Jahr. Ist ein Feld fertig getippt, springt der Cursor weiter. Beim Verlassen wird aus „5“ „05“. */
@Composable
fun BirthForm(start: Long?, confirm: String, onSave: (Long) -> Unit) = Column {
    val old = start?.let { LocalDate.ofEpochDay(it) }
    fun two(v: String) = if (v.length == 1 && v != "0") "0$v" else v
    var d by remember { mutableStateOf(two(old?.dayOfMonth?.toString() ?: "")) }
    var m by remember { mutableStateOf(two(old?.monthValue?.toString() ?: "")) }
    var y by remember { mutableStateOf(old?.year?.toString() ?: "") }
    fun digits(v: String, max: Int) = v.filter { it.isDigit() }.take(max)
    val date = runCatching { LocalDate.of(y.toInt(), m.toInt(), d.toInt()) }.getOrNull()
        ?.takeIf { it.year >= 1905 && it.toEpochDay() <= today() }
    val save = if (date != null) ({ onSave(date.toEpochDay()) }) else null
    val month = remember { FocusRequester() }
    val year = remember { FocusRequester() }
    // Erst springen, wenn die Ziffer übernommen ist. Sonst schreibt das verlassene Feld seinen alten Wert zurück.
    var jump by remember { mutableStateOf<FocusRequester?>(null) }
    // Steht im Monat oder Jahr schon etwas Weitergereichtes, wird es beim Sprung nicht markiert, sondern fortgesetzt.
    var monthBegun by remember { mutableStateOf(false) }
    var yearBegun by remember { mutableStateOf(false) }
    val seen = remember { DateTyping() }
    LaunchedEffect(jump) { jump?.let { it.requestFocus(); jump = null; monthBegun = false; yearBegun = false; seen.jumped() } }
    // Was vor dem Sprung noch ins alte Feld getippt wurde, gehört schon ins nächste.
    fun setMonth(p: DatePart) {
        m = p.value
        if (!p.done) return
        if (p.rest.any { it.isDigit() } && (y.isEmpty() || jump != null)) { y = seen.forYear(p.rest); yearBegun = true }
        jump = year
    }
    fun typeDay(v: String) {
        val p = seen.day(v)
        d = p.value
        if (!p.done) return
        if (p.rest.isNotEmpty() && (m.isEmpty() || jump != null)) { monthBegun = true; setMonth(seen.forMonth(p.rest)) }
        if (jump != year) jump = month
    }
    fun wrong(v: String, max: Int) = if (v.length == 2 && v.toInt() !in 1..max) "1 bis $max" else null
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Field("Tag", d, ::typeDay,
            rememberAutoFocus().weight(1f).onFocusChanged { if (!it.isFocused) d = two(d) }, number = true, error = wrong(d, 31))
        Field("Monat", m, { setMonth(seen.month(it)) },
            Modifier.weight(1.25f).focusRequester(month).onFocusChanged { if (!it.isFocused) m = two(m) }, number = true, select = !monthBegun, target = jump == month, error = wrong(m, 12))
        Field("Jahr", y, { y = digits(it, 4) }, Modifier.weight(1.35f).focusRequester(year), number = true, select = !yearBegun, target = jump == year, last = true, onDone = save)
    }
    if (date == null && y.length == 4 && d.isNotEmpty() && m.isNotEmpty()) { Gap(10.dp); Hint("Dieses Datum gibt es nicht. Prüfe Tag, Monat und Jahr.", warn = true) }
    Gap(14.dp)
    MainButton(confirm, { save?.invoke() }, Modifier.fillMaxWidth(), enabled = save != null)
}

@Composable
private fun FatSheet(body: BodyState, onClose: () -> Unit, onSave: (Double?) -> Unit) = Sheet(onClose) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Heading("Körperfettanteil", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
        FatForm(body, "Speichern", onSave)
        if (body.profile.bodyFat != null) LineButton("Angabe entfernen", { onSave(null) }, Modifier.fillMaxWidth(), color = C.Outline)
    }
}

/** Körperfett direkt eingeben oder aus Umfängen schätzen. */
@Composable
fun FatForm(body: BodyState, confirm: String, onSave: (Double?) -> Unit) {
    val p = body.profile
    var mode by remember { mutableIntStateOf(0) }
    var direct by remember { mutableStateOf(plain(p.bodyFat)) }
    var neck by remember { mutableStateOf("") }
    var waist by remember { mutableStateOf("") }
    var hip by remember { mutableStateOf("") }
    val sex = p.sex
    val h = p.heightCm
    val value = if (mode == 0) parseNumber(direct)?.takeIf { Science.plausibleBodyFat(it) } else {
        val n = parseNumber(neck)
        val w = parseNumber(waist)
        if (sex == null || h == null || n == null || w == null) null else Science.bodyFatFromCircumference(sex, h, n, w, parseNumber(hip))
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Segments(listOf("Ich kenne ihn", "Mit Maßband"), mode, { mode = it })
        if (mode == 0) {
            Field("Körperfett", direct, { direct = it }, Modifier.fillMaxWidth(), number = true, suffix = "%", last = true, hint = "Zum Beispiel aus einer Messung beim Arzt oder im Studio. Körperfettwaagen sind ungenau.")
        } else if (sex == null || h == null) {
            Hint("Trag zuerst Geschlecht und Größe ein.")
        } else {
            Txt(if (sex == Sex.MALE) "Hals unter dem Kehlkopf, Bauch auf Höhe des Nabels. Entspannt ausatmen, Maßband anliegen lassen." else "Hals unter dem Kehlkopf, Taille an der schmalsten Stelle, Hüfte an der breitesten. Entspannt ausatmen, Maßband anliegen lassen.", T.body, C.Body)
            Field("Hals", neck, { neck = it }, Modifier.fillMaxWidth(), number = true, suffix = "cm")
            Field(if (sex == Sex.MALE) "Bauch" else "Taille", waist, { waist = it }, Modifier.fillMaxWidth(), number = true, suffix = "cm", last = sex == Sex.MALE)
            if (sex == Sex.FEMALE) Field("Hüfte", hip, { hip = it }, Modifier.fillMaxWidth(), number = true, suffix = "cm", last = true)
            LabelCard {
                Txt(value?.let { "${fmt(it, 1)} % Körperfett" } ?: "Alle Maße eintragen", T.mid, C.Ink)
                Txt("Schätzung nach Hodgdon und Beckett, typische Abweichung 3 bis 4 Prozentpunkte.", T.small, C.InkSoft)
            }
        }
        MainButton(confirm, { onSave(value) }, Modifier.fillMaxWidth(), enabled = value != null)
    }
}

// ---------- Gewicht ----------

@Composable
private fun WeightTab(vm: MainVm, body: BodyState) {
    var adding by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<WeightEntry?>(null) }
    val list = body.weights
    val p = body.profile
    if (list.isEmpty()) {
        Empty("Noch kein Gewicht notiert", "Einmal pro Woche reicht. Tägliche Schwankungen von ein bis zwei Kilo sind normal.") { MainButton("Gewicht eintragen", { adding = true }, Modifier.fillMaxWidth()) }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Txt("Aktuell", T.small, C.Soft); Txt("${fmt(list.last().kg, 1)} kg", T.big) }
            Column(Modifier.clip(Corner).clickable(onClickLabel = "Zielgewicht ändern") { target = true }.padding(6.dp), horizontalAlignment = Alignment.End) {
                Txt("Zielgewicht", T.small, C.Soft)
                Txt(p.targetKg?.let { "${fmt(it, 1)} kg" } ?: "Festlegen", T.mid, C.Teal)
            }
        }
        if (list.size >= 2) WeightChart(list.filter { it.day >= list.last().day - 182 }, p.targetKg)
        val trend = Science.trendKgPerWeek(list.map { it.day to it.kg })
        val weeks = p.targetKg?.let { Science.weeksToTarget(list.last().kg, it, trend) }
        val text = when {
            trend == null -> "Ab drei Messungen über zwei Wochen zeigt die App hier deine Entwicklung."
            kotlin.math.abs(trend) < 0.05 -> "Dein Gewicht ist in den letzten Wochen stabil."
            else -> "Im Schnitt ${fmt(kotlin.math.abs(trend), 1).let { if (it == "0,0") "0,1" else it }} kg pro Woche ${if (trend < 0) "weniger" else "mehr"}, gemessen über die letzten sechs Wochen." +
                (weeks?.let { " In diesem Tempo erreichst du dein Ziel ungefähr im ${LocalDate.now().plusDays((it * 7).toLong()).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMANY))}." } ?: "")
        }
        Txt(text, T.body, C.Body)
        if (trend != null && trend < -1.0) Hint("Mehr als 1 kg pro Woche ist schnell. Prüfe, ob du genug isst, und hol dir bei Beschwerden ärztlichen Rat.", warn = true)
        MainButton("Gewicht eintragen", { adding = true }, Modifier.fillMaxWidth())
        Column {
            list.asReversed().take(12).forEachIndexed { i, w ->
                val before = list.getOrNull(list.size - 2 - i)
                Row(Modifier.fillMaxWidth().clickable { edit = w }.padding(vertical = 11.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Txt(if (w.day == today()) "Heute" else LocalDate.ofEpochDay(w.day).format(dayShort), T.body, modifier = Modifier.weight(1f))
                    if (before != null) Txt((w.kg - before.kg).let { (if (it > 0.04) "+" else "") + fmt(it, 1) }, T.body, C.Soft)
                    Txt("${fmt(w.kg, 1)} kg", T.num)
                }
                Rule()
            }
        }
    }
    if (adding) NumberSheet("Gewicht heute", "kg", body.currentKg, 30.0..350.0, "Am besten morgens und ohne Kleidung wiegen.", { adding = false }) { vm.saveWeight(today(), it); adding = false }
    if (target) Sheet({ target = false }) {
        var t by remember { mutableStateOf(plain(p.targetKg)) }
        val v = parseNumber(t)
        val low = p.heightCm?.let { Science.weightAtBmi(18.5, it) }
        val bad = v != null && t.length >= 2 && low != null && v < low
        Heading("Zielgewicht", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
        Gap(12.dp)
        val save = if (v != null && !bad && v in 30.0..350.0) ({ vm.saveProfile { it.copy(targetKg = v) }; target = false }) else null
        Field("Zielgewicht", t, { t = it }, rememberAutoFocus().fillMaxWidth(), number = true, suffix = "kg", last = true, onDone = save,
            hint = p.heightCm?.let { "Normalgewicht bei deiner Größe: ${fmt(Science.weightAtBmi(18.5, it))} bis ${fmt(Science.weightAtBmi(24.9, it))} kg" },
            error = if (bad) "Das wäre Untergewicht. Möglich ab ${fmt(ceil(low!!))} kg." else null)
        Gap(14.dp)
        MainButton("Speichern", { save?.invoke() }, Modifier.fillMaxWidth(), enabled = save != null)
        if (p.targetKg != null) { Gap(10.dp); LineButton("Kein Zielgewicht", { vm.saveProfile { it.copy(targetKg = null) }; target = false }, Modifier.fillMaxWidth(), color = C.Outline) }
    }
    edit?.let { w ->
        Sheet({ edit = null }) {
            var t by remember { mutableStateOf(plain(w.kg)) }
            val v = parseNumber(t)
            Heading(LocalDate.ofEpochDay(w.day).format(dayShort), T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
            Gap(12.dp)
            Field("Gewicht", t, { t = it }, Modifier.fillMaxWidth(), number = true, suffix = "kg", last = true)
            Gap(14.dp)
            MainButton("Speichern", { vm.saveWeight(w.day, v!!); edit = null }, Modifier.fillMaxWidth(), enabled = v != null && v in 30.0..350.0)
            Gap(10.dp)
            LineButton("Messung löschen", { vm.delete(w); edit = null }, Modifier.fillMaxWidth(), color = C.Warn)
        }
    }
}

@Composable
private fun WeightChart(points: List<WeightEntry>, target: Double?) {
    val measure = rememberTextMeasurer()
    val style = T.small.copy(color = C.Soft)
    val first = points.first()
    val last = points.last()
    val near = target?.takeIf { t -> t > points.minOf { it.kg } - 6 && t < points.maxOf { it.kg } + 6 }
    val lo = floor(minOf(points.minOf { it.kg }, near ?: 999.0) - .3)
    val hi = ceil(maxOf(points.maxOf { it.kg }, near ?: 0.0) + .3)
    val step = ceil((hi - lo) / 5).coerceAtLeast(1.0)
    Canvas(
        Modifier.fillMaxWidth().height(210.dp).semantics {
            contentDescription = "Gewichtsverlauf von ${fmt(first.kg, 1)} kg am ${LocalDate.ofEpochDay(first.day).format(dayShort)} auf ${fmt(last.kg, 1)} kg am ${LocalDate.ofEpochDay(last.day).format(dayShort)}"
        },
    ) {
        val left = 34.dp.toPx()
        val right = size.width - 8.dp.toPx()
        val top = 10.dp.toPx()
        val bottom = size.height - 28.dp.toPx()
        val days = (last.day - first.day).coerceAtLeast(1).toFloat()
        fun x(d: Long) = left + (d - first.day) / days * (right - left)
        fun y(v: Double) = bottom - ((v - lo) / (hi - lo)).toFloat() * (bottom - top)
        var v = lo
        while (v <= hi + .01) {
            drawLine(C.Line, Offset(left, y(v)), Offset(right, y(v)), 1.dp.toPx())
            val t = measure.measure(fmt(v), style)
            drawText(t, topLeft = Offset(left - 10.dp.toPx() - t.size.width, y(v) - t.size.height / 2))
            v += step
        }
        if (near != null) drawLine(C.Leaf, Offset(left, y(near)), Offset(right, y(near)), 1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
        val path = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(x(p.day), y(p.kg)) else lineTo(x(p.day), y(p.kg)) } }
        drawPath(path, C.Teal, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (points.size <= 16) points.forEach { drawCircle(C.Teal, 3.5.dp.toPx(), Offset(x(it.day), y(it.kg))) }
        drawCircle(C.Ground, 8.dp.toPx(), Offset(x(last.day), y(last.kg)))
        drawCircle(C.Teal, 6.dp.toPx(), Offset(x(last.day), y(last.kg)))
        val f = DateTimeFormatter.ofPattern("d. MMM", Locale.GERMANY)
        val a = measure.measure(LocalDate.ofEpochDay(first.day).format(f), style)
        val b = measure.measure(LocalDate.ofEpochDay(last.day).format(f), style)
        drawText(a, topLeft = Offset(left, size.height - a.size.height))
        if (right - left > a.size.width + b.size.width + 20) drawText(b, topLeft = Offset(right - b.size.width, size.height - b.size.height))
    }
}

// ---------- Sport ----------

@Composable
private fun SportTab(vm: MainVm, body: BodyState) {
    var day by rememberSaveable { mutableLongStateOf(today()) }
    var monthStart by rememberSaveable { mutableLongStateOf(LocalDate.now().withDayOfMonth(1).toEpochDay()) }
    val first = LocalDate.ofEpochDay(monthStart)
    val month = YearMonth.from(first)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Heading(first.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMANY)), modifier = Modifier.weight(1f))
        RoundButton(I.Back, "Vorheriger Monat", { monthStart = first.minusMonths(1).toEpochDay() })
        GapW(6.dp)
        RoundButton(I.Next, "Nächster Monat", { monthStart = first.plusMonths(1).toEpochDay() }, enabled = month < YearMonth.now())
    }
    MonthGrid(monthStart) { d, number, modifier -> DayCell(number, d, body, d == day, modifier) { day = it } }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf("Sport" to C.Teal, "Kein Sport" to C.Outline, "Später" to C.Warn).forEach { (l, c) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Dot(c); Txt(l, T.small, C.Soft) }
        }
    }
    val range = monthStart until monthStart + month.lengthOfMonth()
    val entries = body.sportEntries.filterKeys { it in range }.values.flatten()
    val days = body.sportDays.count { it.key in range && it.value == SportAnswer.YES }
    LabelCard {
        Row(Modifier.fillMaxWidth()) {
            listOf(fmt(days.toDouble()) to if (days == 1) "Sporttag" else "Sporttage", fmt(entries.sumOf { it.minutes }.toDouble()) to "Minuten", fmt(entries.sumOf { it.kcal }) to "kcal").forEach { (v, l) ->
                Column(Modifier.weight(1f).padding(end = 6.dp)) { Txt(v, T.mid, C.Ink, maxLines = 1, fit = true); Txt(l, T.small, C.InkSoft, maxLines = 1, fit = true) }
            }
        }
    }
    if (day <= today()) {
        Heading(if (day == today()) "Heute" else LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)))
        SportCard(vm, body, day)
    }
}

@Composable
private fun DayCell(number: Int, day: Long, body: BodyState, selected: Boolean, modifier: Modifier, onClick: (Long) -> Unit) {
    val answer = body.sportDays[day]
    val yes = answer == SportAnswer.YES
    val future = day > today()
    val label = when (answer) { SportAnswer.YES -> "Sport"; SportAnswer.NO -> "kein Sport"; SportAnswer.LATER -> "später"; else -> "offen" }
    Box(
        modifier.aspectRatio(1f).clip(Corner).background(if (yes) C.Teal else C.Surface)
            .then(if (selected) Modifier.border(2.dp, C.Text, Corner) else Modifier)
            .clickable(enabled = !future) { onClick(day) }.semantics { contentDescription = "$number., $label" },
        contentAlignment = Alignment.Center,
    ) {
        Txt("$number", if (day == today()) T.strong else T.body, if (yes) C.Ink else if (future) C.Soft.copy(alpha = .45f) else C.Text, Modifier.clearAndSetSemantics {})
        if (answer == SportAnswer.NO || answer == SportAnswer.LATER)
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(6.dp).clip(CircleShape).background(if (answer == SportAnswer.NO) C.Outline else C.Warn))
    }
}
