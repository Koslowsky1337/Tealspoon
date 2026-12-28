package app.tealspoon.ui

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tealspoon.MainVm
import app.tealspoon.SeriesState
import app.tealspoon.core.Barcode
import app.tealspoon.core.Shopping
import app.tealspoon.data.BlsFood
import app.tealspoon.data.BlsGroup
import kotlinx.coroutines.launch

/** Zutaten für ein Rezept zusammensuchen: eigene Produkte, Datenbank oder nacheinander scannen. Die Mengen kommen danach. */
@Composable
fun CollectScreen(vm: MainVm, id: Long, back: () -> Unit, go: (String) -> Unit) {
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    val products by vm.products.collectAsStateWithLifecycle()
    val r = recipes.firstOrNull { it.recipe.id == id } ?: return
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var choose by remember { mutableStateOf<BlsGroup?>(null) }
    val found = rememberBls(vm, query)
    val inside = r.items.associateBy { it.productId }
    val codes = products.filter { it.id in inside }.mapNotNull { it.blsCode }.toSet()
    val scroll = rememberLazyListState()
    LaunchedEffect(query, found) { scroll.scrollToItem(0) }
    fun add(f: BlsFood) { scope.launch { vm.collect(id, vm.addBls(f)) } }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopLine("Zutaten sammeln", back)
        Column(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(Corner).background(C.Surface).clickable { vm.startSeries(); go("series/$id") }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(I.Code, null, tint = C.Teal, modifier = Modifier.size(28.dp))
                Column(Modifier.weight(1f)) {
                    Txt("Nacheinander scannen", T.strong)
                    Txt("Packung für Packung, die Mengen kommen danach.", T.small, C.Soft)
                }
                Icon(I.Next, null, tint = C.Soft, modifier = Modifier.size(20.dp))
            }
            Gap(12.dp)
            SearchBox(query, { query = it }, "Mehl, Milch, Tomate …")
            LazyColumn(Modifier.fillMaxSize(), scroll) {
                val mine = products.filter { matches(it, query) }
                if (mine.isNotEmpty()) item(key = "hp") { Heading("Meine Produkte", modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)); ListHead() }
                items(mine, key = { "p${it.id}" }) { p ->
                    val item = inside[p.id]
                    // Mit Menge bleibt die Zutat drin. Entfernen geht dann auf der Seite mit den Mengen.
                    ProductRow(p, vm, mark = item != null) { if (item == null) scope.launch { vm.collect(id, p.id) } else if (item.amount == 0.0) vm.delete(item) }
                }
                if (found.isNotEmpty()) item(key = "hb") { Heading("Datenbank", modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)); ListHead() }
                items(found, key = { "b${it.name}" }) { g -> BlsRow(g, mark = g.foods.any { it.code in codes }) { if (g.foods.size > 1) choose = g else add(g.first) } }
                item(key = "own") {
                    Column(Modifier.padding(vertical = 18.dp)) {
                        if (query.isBlank()) { Hint("Tippe einen Namen ein, um auch rund 3.000 Lebensmittel aus der Datenbank zu durchsuchen."); Gap(16.dp) }
                        LineButton("Selbst anlegen", { vm.draft = null; go("edit/0?name=${Uri.encode(query.trim())}&recipe=$id") }, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        MainButton(
            when (r.items.size) { 0 -> "Noch keine Zutat"; 1 -> "Weiter mit einer Zutat"; else -> "Weiter mit ${r.items.size} Zutaten" },
            { go("amounts/$id") }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), enabled = r.items.isNotEmpty(),
        )
    }
    choose?.let { g -> StateSheet(g, { choose = null }, recipe = true) { choose = null; add(it) } }
}

/** Dasselbe Lebensmittel wiegt gekocht anders als roh. Hier wählt man, wie gewogen wird. */
@Composable
fun StateSheet(g: BlsGroup, onClose: () -> Unit, recipe: Boolean = false, onPick: (BlsFood) -> Unit) = Sheet(onClose) {
    Column {
        Heading(g.name, T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
        Gap(4.dp)
        Txt("Wie wiegst du es?" + if (recipe) " Im Rezept passt meistens „${g.first.state}“." else "", T.body, C.Body)
        Gap(12.dp)
        Rule(C.LineStrong)
        g.foods.forEach { f ->
            Row(Modifier.fillMaxWidth().clickable { onPick(f) }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(f.state, T.medium, modifier = Modifier.weight(1f))
                Txt("${fmt(f.nutrition.kcal)} kcal pro 100 g", T.small, C.Soft)
            }
            Rule()
        }
    }
}

/** Eine Packung nach der anderen scannen. Die Kamera bleibt offen, jede Zutat landet sofort im Rezept. */
@Composable
fun SeriesScreen(vm: MainVm, id: Long, back: () -> Unit, go: (String) -> Unit, done: () -> Unit) {
    val state by vm.series.collectAsStateWithLifecycle()
    var allowed by remember { mutableStateOf(false) }
    val granted = hasPermission(Manifest.permission.CAMERA)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    var typed by remember { mutableStateOf("") }
    var torch by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) { allowed = granted; if (!granted) ask.launch(Manifest.permission.CAMERA) }
    // Kurzes Rütteln bei jeder neuen Zutat, damit man nicht aufs Display schauen muss.
    LaunchedEffect(state.items.size) { if (state.items.isNotEmpty()) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    val added = state.items.count { it.state == SeriesState.ADDED || it.state == SeriesState.KNOWN }

    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().background(Color(0xFF041C1D)), contentAlignment = Alignment.Center) {
            if (allowed) { CameraView(torch, active = !state.busy, onCode = { vm.onSeries(it, id) }); Frame() }
            Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                RoundButton(I.Close, "Scanner schließen", back)
                if (allowed) RoundButton(I.Light, if (torch) "Licht aus" else "Licht an", { torch = !torch }, bg = if (torch) C.Teal else C.Surface, fg = if (torch) C.Ink else C.Text)
            }
            if (state.busy) CircularProgressIndicator(color = C.Teal)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!allowed) {
                Txt("Die Kamera ist nicht freigegeben. Erlaube den Zugriff oder tippe die Zahl unter dem Barcode ein.", T.body, C.Body)
                LineButton("Kamera erlauben", { ask.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth())
            } else if (state.items.isEmpty()) Txt("Halte die erste Packung in den Rahmen, dann die nächste.", T.body, C.Body)
            if (state.items.isNotEmpty()) Column(Modifier.heightIn(max = 210.dp).verticalScroll(rememberScrollState())) {
                state.items.asReversed().forEach { x ->
                    val ok = x.state == SeriesState.ADDED || x.state == SeriesState.KNOWN
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(if (ok) I.Check else I.Warn, null, tint = if (ok) C.Teal else C.Warn, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(x.name, T.medium, maxLines = 1)
                            when (x.state) {
                                SeriesState.ADDED -> {}
                                SeriesState.KNOWN -> Txt("war schon im Rezept", T.small, C.Soft)
                                SeriesState.MISSING -> Txt("noch nicht in der Datenbank", T.small, C.Warn)
                                SeriesState.INCOMPLETE -> Txt("Angaben fehlen", T.small, C.Warn)
                                SeriesState.FAILED -> Txt("keine Verbindung", T.small, C.Warn)
                            }
                        }
                        when (x.state) {
                            SeriesState.MISSING -> LineButton("Ergänzen", { vm.draft = null; go("edit/0?barcode=${x.barcode}&recipe=$id") })
                            SeriesState.INCOMPLETE -> LineButton("Ergänzen", { vm.draft = x.draft; go("edit/0?recipe=$id") })
                            SeriesState.FAILED -> LineButton("Noch einmal", { vm.onSeries(x.barcode, id) })
                            else -> {}
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                val complete = typed.length in setOf(8, 12, 13, 14)
                BarcodeField(typed, { typed = it }, if (complete && !Barcode.isValid(typed)) "Zahl stimmt nicht, bitte prüfen" else null, Modifier.weight(1f))
                LineButton("Dazu", { vm.onSeries(Barcode.normalize(typed), id); typed = "" }, Modifier.padding(top = 3.dp), enabled = Barcode.isValid(typed) && !state.busy)
            }
            MainButton(when (added) { 0 -> "Fertig"; 1 -> "Fertig, eine Zutat"; else -> "Fertig, $added Zutaten" }, done, Modifier.fillMaxWidth())
        }
    }
}

/** Alle Mengen eines Rezepts auf einer Seite. Jede Eingabe ist sofort gespeichert. */
@Composable
fun AmountsScreen(vm: MainVm, id: Long, back: () -> Unit, done: () -> Unit) {
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    val products by vm.allProducts.collectAsStateWithLifecycle()
    val r = recipes.firstOrNull { it.recipe.id == id } ?: return
    val texts = remember { mutableStateMapOf<Long, String>() }
    val map = products.associateBy { it.id }
    val missing = r.items.count { it.amount == 0.0 }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopLine("Mengen", back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Txt("Wie viel kommt ins ganze Rezept?", T.body, C.Body)
            r.items.forEachIndexed { n, i ->
                val p = map[i.productId]
                val unit = p?.unit ?: "g"
                fun set(text: String) { texts[i.id] = text; vm.setAmount(i, parseNumber(text) ?: 0.0) }
                Column {
                    Txt(p?.name ?: "Gelöschtes Produkt", T.medium, maxLines = 2)
                    Gap(6.dp)
                    val pack = p?.let { Shopping.packSize(it.packaging, unit) }
                    val packChip = @Composable { pack?.let { Chip("Packung, ${fmtAmount(it)} $unit", i.amount == it, { set(plain(it)) }) }; Unit }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Menge", texts[i.id] ?: if (i.amount > 0) plain(i.amount) else "", ::set, Modifier.weight(1f), number = true, suffix = unit, last = n == r.items.lastIndex)
                        if (roomy()) packChip()
                        RoundButton(I.Trash, "${p?.name ?: "Zutat"} entfernen", { vm.delete(i) })
                    }
                    if (!roomy() && pack != null) { Gap(8.dp); packChip() }
                }
            }
        }
        MainButton(when (missing) { 0 -> "Fertig"; 1 -> "Fertig, eine Menge fehlt noch"; else -> "Fertig, $missing Mengen fehlen noch" }, done, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp))
    }
}

/** Zubereitung in einem Feld. Jede Zeile wird ein Schritt, so lässt sich auch ein ganzer Text einfügen. */
@Composable
fun StepsSheet(start: String, onClose: () -> Unit, onSave: (String) -> Unit) = Sheet(onClose) {
    var text by rememberSaveable { mutableStateOf(start) }
    Heading("Zubereitung", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
    Gap(4.dp)
    Txt("Jede Zeile wird ein Schritt.", T.body, C.Body)
    Gap(12.dp)
    TextField(
        text, { text = it.take(4000) }, rememberAutoFocus().fillMaxWidth().heightIn(min = 150.dp, max = 320.dp), shape = Corner, textStyle = T.body,
        label = { Text("Schritte") }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = C.Surface, unfocusedContainerColor = C.Surface, focusedIndicatorColor = C.Teal, unfocusedIndicatorColor = Color.Transparent,
            focusedLabelColor = C.Teal, unfocusedLabelColor = C.Soft, focusedTextColor = C.Text, unfocusedTextColor = C.Text, cursorColor = C.Teal,
        ),
    )
    Gap(14.dp)
    MainButton("Speichern", { onSave(text.trim()) }, Modifier.fillMaxWidth())
}
