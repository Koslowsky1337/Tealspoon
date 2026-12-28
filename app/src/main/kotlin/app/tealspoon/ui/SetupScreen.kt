package app.tealspoon.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tealspoon.BodyState
import app.tealspoon.MainVm
import app.tealspoon.R
import app.tealspoon.core.Goal
import app.tealspoon.core.Pal
import app.tealspoon.core.Science
import app.tealspoon.core.Sex
import app.tealspoon.today

private const val LAST = 7

/** Einrichtung beim ersten Start: eine Frage pro Seite, jede Antwort ist sofort gespeichert. */
@Composable
fun SetupScreen(vm: MainVm) {
    val body by vm.body.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }
    val adult = (body.ageOn(today()) ?: 18) >= 18
    fun next() { step = if (step == 5 && !adult) LAST else step + 1 }
    fun back() { step = if (step == LAST && !adult) 5 else step - 1 }
    BackHandler(step > 0) { back() }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (step > 0) {
                RoundButton(I.Back, "Zurück", ::back)
                Bar(step / LAST.toFloat(), C.Teal, Modifier.weight(1f), height = 8.dp)
            } else Spacer(Modifier.weight(1f))
            if (step < LAST) Txt("Überspringen", T.button, C.Soft, Modifier.clip(Corner).clickable { vm.finishSetup() }.padding(12.dp))
        }
        key(step) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (step) {
                    0 -> Welcome(vm, ::next)
                    1 -> SexStep(vm, body, ::next)
                    2 -> {
                        Question("Wann bist du geboren?", "Im Alter sinkt der Grundumsatz, vor allem weil Muskeln weniger werden.")
                        BirthForm(body.profile.birthDay, "Weiter") { d -> vm.saveProfile { it.copy(birthDay = d) }; next() }
                    }
                    3 -> SizeStep(vm, body, ::next)
                    4 -> {
                        Question("Wie sieht dein Alltag aus?", "Ohne Sport. Den trägst du jeden Tag extra ein, damit nichts doppelt zählt.")
                        Column { Pal.entries.forEach { x -> Choice(x.title, x.hint.replaceFirstChar { it.uppercase() }, body.profile.pal == x) { vm.saveProfile { it.copy(pal = x) }; next() } } }
                    }
                    5 -> {
                        Question("Kennst du deinen Körperfettanteil?", "Freiwillig. Damit wird der Grundumsatz genauer, vor allem bei viel oder wenig Muskeln.")
                        LineButton("Weiß ich nicht", ::next, Modifier.fillMaxWidth())
                        FatForm(body, "Weiter") { v -> vm.saveProfile { it.copy(bodyFat = v) }; next() }
                    }
                    6 -> GoalStep(vm, body, ::next)
                    else -> Done(vm, body)
                }
            }
        }
    }
}

@Composable
private fun Question(title: String, why: String) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Heading(title, T.h1)
    Txt(why, T.body, C.Body)
}

@Composable
private fun Welcome(vm: MainVm, next: () -> Unit) {
    var message by remember { mutableStateOf<String?>(null) }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.readBackup(uri) { ok -> message = if (ok) "Backup eingespielt. Ein paar Angaben fehlen noch." else "Diese Datei ist kein Tealspoon-Backup." }
    }
    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(200.dp).offset(x = (-56).dp).padding(top = 4.dp))
    Question("Willkommen bei Tealspoon", "Mit ein paar Angaben berechnet die App deinen Tagesbedarf. Das dauert etwa eine Minute. Alles bleibt auf deinem Gerät.")
    Gap(4.dp)
    MainButton("Einrichten", next, Modifier.fillMaxWidth())
    LineButton("Backup einspielen", { message = null; load.launch(arrayOf("application/zip", "application/octet-stream")) }, Modifier.fillMaxWidth(), color = C.Outline)
    message?.let { Hint(it) }
}

@Composable
private fun SexStep(vm: MainVm, body: BodyState, next: () -> Unit) {
    Question("Mit welcher Formel soll die App rechnen?", "Der Grundumsatz unterscheidet sich zwischen den Geschlechtern um 166 kcal am Tag, bei gleichem Alter, Gewicht und gleicher Größe.")
    Column {
        listOf(Sex.FEMALE to "Weiblich", Sex.MALE to "Männlich").forEach { (x, l) ->
            Choice(l, if (x == Sex.FEMALE) "Formel für Frauen" else "Formel für Männer", body.profile.sex == x) { vm.saveProfile { it.copy(sex = x) }; next() }
        }
    }
    Txt("Passt beides nicht zu dir? Eine eigene geprüfte Formel gibt es noch nicht. Trägst du später deinen Körperfettanteil ein, rechnet die App ohne Geschlecht.", T.small, C.Soft)
}

@Composable
private fun SizeStep(vm: MainVm, body: BodyState, next: () -> Unit) {
    var height by remember { mutableStateOf(plain(body.profile.heightCm)) }
    var weight by remember { mutableStateOf(plain(body.currentKg)) }
    val h = parseNumber(height)
    val w = parseNumber(weight)
    Question("Wie groß und wie schwer bist du?", "Am besten morgens und ohne Kleidung wiegen.")
    Field("Größe", height, { height = it }, rememberAutoFocus().fillMaxWidth(), number = true, suffix = "cm",
        error = if (h != null && height.length >= 3 && h !in 120.0..230.0) "Möglich sind 120 bis 230 cm" else null)
    val save = if (h != null && h in 120.0..230.0 && w != null && w in 30.0..350.0) ({
        vm.saveProfile { it.copy(heightCm = h) }
        if (w != body.currentKg) vm.saveWeight(today(), w)
        next()
    }) else null
    Field("Gewicht", weight, { weight = it }, Modifier.fillMaxWidth(), number = true, suffix = "kg", last = true, onDone = save,
        error = if (w != null && weight.length >= 3 && w !in 30.0..350.0) "Möglich sind 30 bis 350 kg" else null)
    MainButton("Weiter", { save?.invoke() }, Modifier.fillMaxWidth(), enabled = save != null)
}

@Composable
private fun GoalStep(vm: MainVm, body: BodyState, next: () -> Unit) {
    val plan = body.planFor(today())
    Question("Was ist dein Ziel?", "Du kannst es jederzeit unter Körper ändern.")
    if (plan == null) {
        Hint("Dafür fehlen noch Angaben. Geh einen Schritt zurück oder trag sie später unter Körper ein.")
        MainButton("Weiter", next, Modifier.fillMaxWidth())
        return
    }
    val allowed = Science.allowedGoals(plan.bmi)
    val text = mapOf(
        Goal.LOSE to "500 kcal unter deinem Bedarf", Goal.LOSE_SLOW to "300 kcal unter deinem Bedarf",
        Goal.KEEP to "So viel, wie du verbrauchst", Goal.GAIN to "300 kcal über deinem Bedarf",
    )
    Column { Goal.entries.filter { it in allowed }.forEach { g -> Choice(g.title, text.getValue(g), plan.goal == g) { vm.saveProfile { it.copy(goal = g) }; next() } } }
    if (Goal.LOSE_SLOW !in allowed) Hint("Bei Untergewicht bietet die App kein Abnehmen an. Sprich mit einer Ärztin oder einem Arzt, wenn du ungewollt abnimmst.", warn = true)
    else if (Goal.LOSE !in allowed) Txt("Bei Normalgewicht gibt es nur das kleine Defizit.", T.small, C.Soft)
}

@Composable
private fun Done(vm: MainVm, body: BodyState) {
    val plan = body.planFor(today())
    Question(if (plan == null) "Fast fertig" else "Fertig eingerichtet", "Alle ${body.profile.checkWeeks} Wochen fragt die App nach, ob deine Angaben noch stimmen.")
    if (plan == null) Hint("Es fehlen noch Angaben für dein Tagesziel. Du kannst sie jederzeit unter Körper eintragen.")
    else {
        PlanLabel(plan)
        if (!plan.adult) Hint("Die Formeln und Grenzwerte gelten für Erwachsene. Unter 18 Jahren zeigt die App deshalb kein Tagesziel.", warn = true)
    }
    Hint("Das i oben auf der Startseite erklärt dir jeden Bereich.")
    MainButton("Los geht's", { vm.finishSetup() }, Modifier.fillMaxWidth())
}
