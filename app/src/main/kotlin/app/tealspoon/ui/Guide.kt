package app.tealspoon.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tealspoon.MainVm
import app.tealspoon.today
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Welche Stelle der Rundgang gerade zeigt, und wo sie auf dem Bildschirm liegt. */
class Spots {
    var active by mutableStateOf<String?>(null)
    var at by mutableStateOf<Pair<String, Rect>?>(null)
    /** Höhe der Erklärung. So viel Platz soll unter der Stelle frei bleiben. */
    var card by mutableIntStateOf(0)
}

val LocalSpots = staticCompositionLocalOf { Spots() }

/** Diese Stelle kann der Rundgang hervorheben. Liegt sie außerhalb des Bildes, blättert die Seite dorthin. */
@Composable
fun Modifier.spot(key: String): Modifier {
    val spots = LocalSpots.current
    if (spots.active != key) return this
    val view = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(spots.card, size) {
        delay(80)
        if (size != IntSize.Zero) view.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + spots.card * 1.1f))
    }
    DisposableEffect(Unit) { onDispose { if (spots.at?.first == key) spots.at = null } }
    return bringIntoViewRequester(view).onGloballyPositioned { size = it.size; spots.at = key to it.boundsInRoot() }
}

/** Ein Halt im Rundgang. [route] ist die Seite, [spot] die hervorgehobene Stelle darauf. */
class GuideStep(val route: String, val spot: String?, val title: String, val text: String)

object Guide {
    /** Namen für den Selbsttest: der Rahmen um die erklärte Stelle und die Erklärung. */
    const val FRAME = "guide-frame"
    const val CARD = "guide-card"

    /** goal: Es gibt schon ein Tagesziel. Ohne Angaben zum Körper fehlen Nährstoffe und die Zahl der übrigen Kalorien. */
    fun steps(goal: Boolean): List<GuideStep> = listOfNotNull(
        GuideStep("today", null, "Kleiner Rundgang", "In etwa zwei Minuten siehst du, was Tealspoon kann und wofür die Knöpfe sind. Du kannst jederzeit aufhören."),
        if (goal) GuideStep("today", "label", "Dein Tag", "Die große Zahl zeigt, wie viele Kalorien heute noch übrig sind. Jeder dunkle Block darunter ist etwas, das du gegessen hast.")
        else GuideStep("today", "label", "Dein Tag", "Hier steht, was du heute gegessen hast. Trägst du unter „Körper“ Größe, Gewicht und Alter ein, kommt dein Tagesziel dazu."),
        if (goal) GuideStep("today", "nutrients", "Nährstoffe", "Eiweiß, Ballaststoffe, Salz und mehr auf einen Blick. Ein Tipp darauf erklärt, wofür sie gut sind und woraus sie heute kamen.") else null,
        GuideStep("today", "sport", "Sport", "Bei „Ja“ trägst du ein, was du gemacht hast, und die App schätzt die Kalorien. Bei „Später“ erinnert sie dich am Abend."),
        GuideStep("today", "meal", "Essen eintragen", "Tippe auf eine Mahlzeit und such aus, was du gegessen hast. Zum Ändern oder Löschen tippst du danach auf den Eintrag."),
        GuideStep("pick", "search", "Suchen", "Durchsucht werden dein Vorrat, deine Rezepte und rund 3.000 Lebensmittel aus der Datenbank. Was du oft isst, steht oben, mit der letzten Menge."),
        GuideStep("pick", "quick", "Schnelleintrag", "Für Restaurant und Kantine: Name und ungefähre Kalorien reichen."),
        GuideStep("products", "scan", "Scannen", "Der Knopf in der Mitte liest den Barcode einer Packung. Name, Bild und Nährwerte kommen aus dem Internet und landen in deinem Vorrat."),
        GuideStep("products", "store", "Dein Vorrat", "Hier liegt alles, was du gescannt hast. Das Plus fügt etwas ohne Barcode hinzu, zum Beispiel Obst. In jedem Produkt gibt es einen Knopf, der Angebote sucht."),
        GuideStep("recipes", "recipes", "Rezepte", "Leg ein Gericht einmal an, dann trägst du es immer als Ganzes ein. Fertige Rezepte kannst du an Familie und Freunde schicken."),
        GuideStep("body/0", "body", "Körper", "Hier findest du deinen Bedarf und BMI, deinen Gewichtsverlauf und den Sportkalender. Auch dein Ziel änderst du hier."),
        GuideStep("today", "range", "Tag, Woche, Monat", "Links wechselst du den Überblick, rechts blätterst du. Tippst du auf das Datum darüber, kannst du direkt zu einem Tag springen."),
        GuideStep("today", "next", "Planen und einkaufen", "Der Pfeil führt zu morgen. Was du dort einträgst, ist geplant und zählt erst, wenn du es abhakst. Daraus macht die App eine Einkaufsliste."),
        GuideStep("today", "trophy", "Erfolge", "Sie schalten sich beim Benutzen von selbst frei."),
        GuideStep("settings", "backup", "Backup", "Deine Daten liegen nur auf diesem Handy. Richte am besten gleich das automatische Backup ein, zum Beispiel in Google Drive."),
        GuideStep("today", "help", "Hilfe", "Das i erklärt jeden Bereich noch einmal in Ruhe. Dort kannst du auch diesen Rundgang neu starten."),
    )
}

/** Dunkelt die App ab, lässt die erklärte Stelle frei und zeigt die Erklärung dort, wo mehr Platz ist. */
@Composable
fun GuideOverlay(vm: MainVm, spots: Spots, at: Int, route: String, go: (String) -> Unit) {
    val body by vm.body.collectAsStateWithLifecycle()
    // Einmal festgelegt: Die Liste soll sich unterwegs nicht verschieben.
    val steps = remember { Guide.steps(body.planFor(today())?.adult == true) }
    val n = at.coerceIn(steps.indices)
    val step = steps[n]
    val last = n == steps.lastIndex
    fun end() { spots.active = null; vm.endGuide(); go("today") }
    fun next() { if (last) end() else vm.guide.value = n + 1 }
    LaunchedEffect(n) {
        spots.active = step.spot
        if (step.route.substringBefore('/') != route) go(if (step.route == "pick") "pick/diary/${today()}/${mealNow()}" else step.route)
    }
    DisposableEffect(Unit) { onDispose { spots.active = null } }
    BackHandler { if (n > 0) vm.guide.value = n - 1 else end() }

    val hole = spots.at?.takeIf { it.first == step.spot && it.second.height > 0 }?.second
    val frame = hole?.inflate(with(LocalDensity.current) { 6.dp.toPx() })
    BoxWithConstraints(
        // Solange der Rundgang läuft, gehen Berührungen nicht an die Seite dahinter.
        Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val shade = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(0f, 0f, size.width, size.height)) }
            if (frame != null) shade.addRoundRect(RoundRect(frame, CornerRadius(8.dp.toPx())))
            drawPath(shade, C.Shade)
        }
        if (frame != null) with(LocalDensity.current) {
            Box(Modifier.offset { IntOffset(frame.left.roundToInt(), frame.top.roundToInt()) }.size(frame.width.toDp(), frame.height.toDp()).border(2.dp, C.Teal, RoundedCornerShape(8.dp)).testTag(Guide.FRAME))
        }
        val top = hole != null && hole.top > constraints.maxHeight - hole.bottom
        val room = maxHeight
        LabelCard(
            Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp).widthIn(max = 480.dp).heightIn(max = room * .7f).testTag(Guide.CARD).onSizeChanged { spots.card = it.height },
        ) {
            key(n) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Heading(step.title, T.mid, C.Ink)
                    Txt(step.text, T.body, C.Ink)
                }
            }
            Gap(14.dp)
            if (n > 0) {
                Bar(n / steps.lastIndex.toFloat(), C.Ink, Modifier.semantics { contentDescription = "Schritt $n von ${steps.lastIndex}" }, track = C.LabelEmpty, height = 5.dp)
                Gap(12.dp)
            }
            val label = when { n == 0 -> "Rundgang starten"; last -> "Fertig"; else -> "Weiter" }
            if (n == 0 || !roomy()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MainButton(label, ::next, Modifier.fillMaxWidth(), bg = C.Ink, fg = C.Label)
                if (!last) Skip(::end, Modifier.align(Alignment.CenterHorizontally))
            } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundButton(I.Back, "Zurück", { vm.guide.value = n - 1 }, bg = C.LabelTint, fg = C.Ink)
                if (!last) Skip(::end)
                MainButton(label, ::next, Modifier.weight(1f), bg = C.Ink, fg = C.Label)
            }
        }
    }
}

@Composable
private fun Skip(onClick: () -> Unit, modifier: Modifier = Modifier) =
    Txt("Überspringen", T.button, C.InkSoft, modifier.clip(Corner).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 13.dp), maxLines = 1)
