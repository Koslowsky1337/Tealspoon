package app.tealspoon.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tealspoon.MEALS
import app.tealspoon.MainVm
import app.tealspoon.core.FoodIcons
import app.tealspoon.core.Habits
import app.tealspoon.core.Nutrition
import app.tealspoon.core.Portion
import app.tealspoon.core.RecipeMath
import app.tealspoon.core.Science
import app.tealspoon.core.Totals
import app.tealspoon.data.BlsFood
import app.tealspoon.data.BlsGroup
import app.tealspoon.data.DiaryEntry
import app.tealspoon.data.FoodGroup
import app.tealspoon.data.Product
import app.tealspoon.data.RecipeItem
import app.tealspoon.data.RecipeWithItems
import app.tealspoon.data.Source
import app.tealspoon.data.searchKey
import app.tealspoon.today
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun matches(p: Product, q: String): Boolean {
    val key = searchKey(p.name + p.brand)
    return q.trim().split(" ").all { searchKey(it) in key }
}

fun totals(p: Product, amount: Double): Totals = RecipeMath.total(listOf(Portion(amount, p.nutrition)))

fun quickAmounts(p: Product): List<Pair<String, Double>> = buildList {
    p.servingSize?.let { add("1 Portion, ${fmtAmount(it)} ${p.unit}" to it) }
    listOf(50.0, 100.0, 150.0, 200.0, 250.0).forEach { if (it != p.servingSize) add("${fmtAmount(it)} ${p.unit}" to it) }
}

@Composable
private fun FoodRow(name: String, sub: String, n: Nutrition, warn: Boolean = false, picture: @Composable () -> Unit, mark: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (mark) Box(Modifier.size(44.dp).clip(Corner).background(C.Teal), contentAlignment = Alignment.Center) { Icon(I.Check, "Im Rezept", tint = C.Ink, modifier = Modifier.size(26.dp)) } else picture()
            Column(Modifier.weight(1f)) {
                Txt(name, T.medium, maxLines = 2)
                if (sub.isNotEmpty()) Txt(sub, T.small, if (warn) C.Warn else C.Soft, maxLines = 2)
            }
            Txt(fmt(n.kcal), T.num, modifier = Modifier.width(col(44.dp)), align = TextAlign.End, maxLines = 1, fit = true)
            Txt(fmt(n.protein, 1), T.num, C.Leaf, Modifier.width(col(44.dp)), TextAlign.End, 1, true)
        }
        Rule()
    }
}

@Composable
internal fun ListHead(text: String = "Pro 100 g oder ml") = Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Txt(text, T.small, C.Soft, Modifier.weight(1f))
    Txt("kcal", T.small, C.Soft, Modifier.width(col(44.dp)), TextAlign.End, 1, true)
    Txt("Eiweiß", T.small, C.Soft, Modifier.width(col(44.dp)), TextAlign.End, 1, true)
}

@Composable
internal fun ProductRow(p: Product, vm: MainVm, mark: Boolean = false, onClick: () -> Unit) = FoodRow(
    p.name, if (p.pending != null) "Werte haben sich geändert" else p.brand.ifEmpty { if (p.source == Source.BLS) FoodGroup.of(p.blsCode)?.label.orEmpty() else "" },
    p.nutrition, p.pending != null, { Thumb(p, vm.repo.imageDir) }, mark, onClick,
)

@Composable
internal fun BlsRow(g: BlsGroup, mark: Boolean = false, onClick: () -> Unit) = g.first.let { f ->
    val sub = g.states.ifEmpty { listOf(FoodGroup.of(f.code)?.label.orEmpty(), f.state) }.filter { it.isNotEmpty() }.joinToString(", ")
    FoodRow(g.name, sub, f.nutrition, false, { Picture(null, FoodGroup.of(f.code), 44.dp, g.name, FoodIcons.of(g.name, f.code)) }, mark, onClick)
}

/** Was wurde in dieser Mahlzeit oft gegessen, und wie viel? Das Häufigste zuerst. */
@Composable
internal fun rememberHabits(vm: MainVm, meal: Int?): List<Habits.Habit> {
    val diary by vm.diary.collectAsStateWithLifecycle()
    return remember(diary, meal) { Habits.of(diary.filter { !it.planned }.map { Habits.Eaten(it.habitKey, it.day, it.meal, it.amount, it.unit) }, today(), meal) }
}

/** Führt zum Schnelleintrag. */
@Composable
private fun QuickRow(modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier.fillMaxWidth().clip(Corner).clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Box(Modifier.size(44.dp).clip(Corner).border(1.5.dp, C.Teal, Corner), contentAlignment = Alignment.Center) { Icon(I.Edit, null, tint = C.Teal, modifier = Modifier.size(22.dp)) }
    Column(Modifier.weight(1f)) {
        Txt("Schnelleintrag", T.medium, C.Teal)
        Txt("Nur Name und Kalorien", T.small, C.Soft)
    }
}

/** Sucht im Bundeslebensmittelschlüssel, kurz nach dem letzten Tastendruck. */
@Composable
internal fun rememberBls(vm: MainVm, query: String): List<BlsGroup> {
    val result by produceState(emptyList<BlsGroup>(), query) {
        if (query.isNotBlank()) delay(150)
        value = withContext(Dispatchers.Default) { vm.repo.bls.search(query) }
    }
    return result
}

@Composable
fun ProductsScreen(vm: MainVm, go: (String) -> Unit) {
    val products by vm.products.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val filter by vm.productFilter.collectAsStateWithLifecycle()
    val pending = products.count { it.pending != null }
    LaunchedEffect(pending) { if (pending == 0 && filter == 1 && products.isNotEmpty()) vm.productFilter.value = 0 }
    val scroll = rememberLazyListState()
    LaunchedEffect(query, filter) { scroll.scrollToItem(0) }
    val list = products.filter {
        matches(it, query) && when (filter) {
            1 -> it.pending != null
            2 -> it.barcode == null
            else -> true
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp).padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Heading("Produkte", T.h1, modifier = Modifier.weight(1f), fit = true)
            RoundButton(I.Info, "Hilfe", { go("help?topic=products") })
            GapW(6.dp)
            RoundButton(I.Plus, "Produkt ohne Barcode hinzufügen", { go("pick/store/0/0") }, Modifier.spot("store"), bg = C.Teal, fg = C.Ink)
        }
        Gap(12.dp)
        if (products.isEmpty()) {
            Empty("Noch nichts im Vorrat", "Scanne den Barcode einer Packung oder suche Obst, Gemüse und Fleisch über das Plus oben rechts.") {
                MainButton("Barcode scannen", { go("scan") }, Modifier.fillMaxWidth())
            }
            return@Column
        }
        SearchBox(query, { query = it }, "Name oder Marke")
        Gap(10.dp)
        Chips {
            Chip("Alle ${products.size}", filter == 0, { vm.productFilter.value = 0 })
            if (pending > 0) Chip("Prüfen $pending", filter == 1, { vm.productFilter.value = 1 }, fg = C.Warn)
            Chip("Ohne Barcode", filter == 2, { vm.productFilter.value = 2 })
        }
        Gap(8.dp)
        ListHead()
        LazyColumn(Modifier.fillMaxSize(), scroll) {
            items(list, key = { it.id }) { p -> ProductRow(p, vm) { go(if (p.pending != null) "review/${p.id}" else "product/${p.id}") } }
            if (list.isEmpty()) item { Empty("Nichts gefunden", if (query.isBlank()) "In dieser Auswahl ist gerade kein Produkt." else "Prüfe die Schreibweise oder lege das Produkt über das Plus an.") }
        }
    }
}

/**
 * Lebensmittel auswählen. target: "diary" (a = Tag, b = Mahlzeit) oder "store" (nur in den Vorrat). Zutaten für Rezepte: CollectScreen.
 */
@Composable
fun PickScreen(vm: MainVm, target: String, a: Long, b: Int, back: () -> Unit, go: (String) -> Unit) {
    val products by vm.products.collectAsStateWithLifecycle()
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var product by remember { mutableStateOf<Product?>(null) }
    var bls by remember { mutableStateOf<BlsGroup?>(null) }
    // "Reis gekocht" gesucht: dann ist gekocht schon gewählt.
    var form by remember(bls) { mutableIntStateOf(bls?.states?.indexOfFirst { searchKey(it) in searchKey(query) }?.coerceAtLeast(0) ?: 0) }
    var recipe by remember { mutableStateOf<RecipeWithItems?>(null) }
    var quick by remember { mutableStateOf(false) }
    var like by remember { mutableStateOf<DiaryEntry?>(null) }
    val scope = rememberCoroutineScope()
    val found = rememberBls(vm, query)
    val diary by vm.diary.collectAsStateWithLifecycle()
    val habits = rememberHabits(vm, b)
    val habit = remember(habits) { habits.associateBy { it.key } }
    // Beim Suchen steht vorn, was oft gegessen wird. Sonst bleibt es beim Alphabet.
    fun <X> order(l: List<X>, key: (X) -> String) = if (query.isBlank()) l else l.sortedByDescending { habit[key(it)]?.score ?: 0.0 }
    val known = remember(products) { products.mapNotNull { it.blsCode }.toSet() }
    // Neue Treffer kommen oben dazu. Ohne das bliebe die Liste an ihrer alten Stelle stehen.
    val scroll = rememberLazyListState()
    LaunchedEffect(query, found) { scroll.scrollToItem(0) }
    fun store(f: BlsFood) { scope.launch { val id = vm.addBls(f); back(); go("product/$id") } }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopLine(when (target) { "diary" -> MEALS[b] + if (a > today()) " planen" else ""; else -> "Ohne Barcode" }, back) {
            if (target != "store") RoundButton(I.Code, "Barcode scannen", { go("scan") })
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            SearchBox(query, { query = it }, "Apfel, Reis, Skyr …", Modifier.spot("search"))
            Gap(4.dp)
            LazyColumn(Modifier.fillMaxSize(), scroll) {
                if (target == "diary") {
                    if (query.isBlank()) {
                        item(key = "quick") { QuickRow(Modifier.padding(top = 6.dp).spot("quick")) { like = null; quick = true } }
                        val often = Habits.often(habits.filter { h -> h.key[0] == 'q' || products.any { h.key == "p${it.id}" } || recipes.any { h.key == "r${it.recipe.id}" && it.items.isNotEmpty() } })
                        if (often.isNotEmpty()) item(key = "ho") { Heading("Oft gegessen", modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)); ListHead("Mit der letzten Menge") }
                        items(often, key = { "o${it.key}" }) { h ->
                            val p = products.firstOrNull { h.key == "p${it.id}" }
                            val x = recipes.firstOrNull { h.key == "r${it.recipe.id}" }
                            val e = if (h.key[0] == 'q') diary.lastOrNull { it.habitKey == h.key && !it.planned } else null
                            when {
                                p != null -> totals(p, h.amount).let { t -> FoodRow(p.name, amountText(h.amount, h.unit), Nutrition(t.kcal, t.protein), false, { Thumb(p, vm.repo.imageDir) }) { product = p } }
                                x != null -> recipeTotals(vm, x, h.amount, h.unit).let { t ->
                                    FoodRow(x.recipe.name, amountText(h.amount, h.unit), Nutrition(t.kcal, t.protein), false, { Picture(null, FoodGroup.DISH_VEG, 44.dp, x.recipe.name, FoodIcons.of(x.recipe.name, "X") ?: "pot-of-food") }) { recipe = x }
                                }
                                e != null -> FoodRow(e.name, "Schnelleintrag", Nutrition(e.kcal, e.protein), false, { Picture(null, null, 44.dp, e.name, FoodIcons.of(e.name, null) ?: "pot-of-food") }) { like = e; quick = true }
                            }
                        }
                    }
                    val r = order(recipes.filter { it.items.isNotEmpty() && searchKey(query) in searchKey(it.recipe.name) }) { "r${it.recipe.id}" }
                    if (r.isNotEmpty()) item(key = "hr") { Heading("Rezepte", modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) }
                    items(r, key = { "r${it.recipe.id}" }) { x ->
                        val t = RecipeMath.per100(vm.portions(x), x.recipe.cookedWeight)
                        FoodRow(x.recipe.name, "${x.recipe.portions} Portionen", Nutrition(t.kcal, t.protein), false, { Picture(null, FoodGroup.DISH_VEG, 44.dp, x.recipe.name, FoodIcons.of(x.recipe.name, "X") ?: "pot-of-food") }) { recipe = x }
                    }
                }
                if (target != "store") {
                    val mine = order(products.filter { matches(it, query) }) { "p${it.id}" }
                    if (mine.isNotEmpty()) item(key = "hp") { Heading("Mein Vorrat", modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)); ListHead() }
                    items(mine, key = { "p${it.id}" }) { p -> ProductRow(p, vm) { product = p } }
                }
                val rest = found.filter { target == "store" || it.foods.any { f -> f.code !in known } }
                if (rest.isNotEmpty()) item(key = "hb") { Heading("Allgemeine Lebensmittel", modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)); ListHead() }
                items(rest, key = { "b${it.name}" }) { g ->
                    BlsRow(g) { if (target == "store" && g.foods.size == 1) store(g.first) else bls = g }
                }
                item(key = "own") {
                    Column(Modifier.padding(vertical = 18.dp)) {
                        if (query.isBlank()) { Hint("Tippe einen Namen ein. Durchsucht werden auch rund 3.000 Zutaten und fertige Produkte aus der Datenbank."); Gap(16.dp) }
                        else if (target == "diary") { QuickRow { like = null; quick = true }; Gap(12.dp) }
                        LineButton("Selbst anlegen", { vm.draft = null; go("edit/0?name=${Uri.encode(query.trim())}") }, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }

    val confirm = if (a > today()) "Einplanen" else "Eintragen"
    fun take(p: Product, amount: Double, meal: Int) { vm.eat(p, amount, meal, a) }
    val meal = if (target == "diary") b else null
    product?.let { p ->
        AmountSheet(p.name, p.unit, habit["p${p.id}"].startFor(p), meal, quickAmounts(p), { totals(p, it) }, confirm, { product = null }) { x, m -> take(p, x, m); product = null; back() }
    }
    if (target == "store") bls?.let { g -> StateSheet(g, { bls = null }) { bls = null; store(it) } }
    else bls?.let { g ->
        val f = g.foods[form.coerceAtMost(g.foods.lastIndex)]
        val quick = listOf(50.0, 100.0, 150.0, 200.0, 250.0).map { "${fmtAmount(it)} g" to it }
        AmountSheet(g.name, "g", 100.0, meal, quick, { RecipeMath.total(listOf(Portion(it, f.nutrition))) }, confirm, { bls = null }, states = g.states, state = form, onState = { form = it }) { x, m ->
            scope.launch { val p = vm.repo.dao.product(vm.addBls(f)); bls = null; if (p != null) take(p, x, m); back() }
        }
    }
    if (quick) QuickSheet(query.trim(), b, confirm, { quick = false }, like = like) { name, kcal, protein, m -> vm.eatQuick(name, kcal, protein, m, a); quick = false; back() }
    recipe?.let { r -> RecipeAmount(vm, r, b, confirm, { recipe = null }, last = habit["r${r.recipe.id}"]) { x, inPortions, m -> vm.eat(r, x, inPortions, m, a); recipe = null; back() } }
}

/** Vorschlag für die Menge: die letzte, sonst eine Portion laut Packung. */
private fun Habits.Habit?.startFor(p: Product): Double = this?.takeIf { it.unit == p.unit && it.amount > 0 }?.amount ?: p.servingSize ?: 100.0

private fun recipeTotals(vm: MainVm, r: RecipeWithItems, amount: Double, unit: String): Totals {
    val items = vm.portions(r)
    return if (unit == "Portion") RecipeMath.perPortion(items, r.recipe.portions) * amount else RecipeMath.per100(items, r.recipe.cookedWeight) * (amount / 100.0)
}

/** last: So viel war es beim letzten Mal. */
@Composable
fun RecipeAmount(
    vm: MainVm, r: RecipeWithItems, meal: Int, confirm: String, onClose: () -> Unit, day: Long? = null, onDay: (Long) -> Unit = {}, last: Habits.Habit? = null,
    onConfirm: (Double, Boolean, Int) -> Unit,
) {
    val grams = last?.unit == "g"
    var mode by remember { mutableIntStateOf(if (grams) 1 else 0) }
    val items = vm.portions(r)
    val portion = RecipeMath.perPortion(items, r.recipe.portions)
    val per100 = RecipeMath.per100(items, r.recipe.cookedWeight)
    AmountSheet(
        r.recipe.name, if (mode == 0) "Portionen" else "g", if (mode == 0) last?.amount?.takeIf { !grams } ?: 1.0 else last?.amount?.takeIf { grams } ?: 300.0, meal,
        if (mode == 0) listOf(0.5, 1.0, 1.5, 2.0).map { amountText(it, "Portion") to it } else listOf(200.0, 300.0, 400.0).map { "${fmt(it)} g" to it },
        { if (mode == 0) portion * it else per100 * (it / 100.0) }, confirm, onClose,
        modes = listOf("Portionen", "Gramm"), mode = mode, onMode = { mode = it }, day = day, onDay = onDay,
    ) { a, m -> onConfirm(a, mode == 0, m) }
}

private val dateFormat = DateTimeFormatter.ofPattern("d.M.yyyy", Locale.GERMANY)
fun dateText(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(dateFormat)

@Composable
fun ProductScreen(vm: MainVm, id: Long, back: () -> Unit, go: (String) -> Unit) {
    val products by vm.allProducts.collectAsStateWithLifecycle()
    val p = products.firstOrNull { it.id == id } ?: return
    var eating by remember { mutableStateOf(false) }
    var offers by rememberSaveable { mutableStateOf(false) }
    var photo by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.setImage(id, uri) }
    val camera = rememberCameraLauncher { vm.setImage(id, it) }

    Column(Modifier.fillMaxSize()) {
        TopLine("", back) {
            RoundButton(I.Photo, "Bild ändern", { photo = true })
            RoundButton(I.Edit, "Werte bearbeiten", { vm.draft = null; go("edit/$id") })
            RoundButton(I.Trash, "Produkt löschen", { deleting = true })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Thumb(p, vm.repo.imageDir, 112.dp)
                Column(Modifier.weight(1f)) {
                    Heading(p.name, T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
                    val sub = listOf(p.brand, p.packaging).filter { it.isNotEmpty() }.joinToString(", ")
                    if (sub.isNotEmpty()) Txt(sub, T.body, C.Soft)
                }
            }
            if (p.pending != null) {
                Panel {
                    Hint("In der Datenbank stehen inzwischen andere Werte.", warn = true)
                    Gap(12.dp)
                    MainButton("Änderung prüfen", { go("review/$id") }, Modifier.fillMaxWidth(), bg = C.Warn)
                }
            }
            LabelCard { NutritionTable(p.nutrition, p.unit) }
            if (Science.nutritionLooksWrong(p.nutrition)) {
                Hint("Brennwert und Nährstoffe passen rechnerisch nicht zusammen. Vergleiche die Werte mit der Packung und korrigiere sie über den Stift.", warn = true)
            }
            Txt(sourceText(p), T.small, C.Soft)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LineButton("Angebote", { offers = true }, Modifier.weight(1f))
            MainButton("Eintragen", { eating = true }, Modifier.weight(1.4f))
        }
    }
    if (offers) OffersSheet(p.name, p, { x, term -> vm.rememberOffer(x, term) }, { offers = false })

    var eatDay by remember { mutableLongStateOf(maxOf(vm.day.value, today())) }
    val habits = rememberHabits(vm, mealNow())
    if (eating) AmountSheet(
        p.name, p.unit, habits.firstOrNull { it.key == "p$id" }.startFor(p), mealNow(), quickAmounts(p), { totals(p, it) }, if (eatDay > today()) "Einplanen" else "Heute eintragen", { eating = false },
        day = eatDay, onDay = { eatDay = it },
    ) { a, m -> vm.eat(p, a, m, eatDay); vm.showToday(); vm.day.value = eatDay; eating = false; go("today") }
    if (photo) Sheet({ photo = false }) {
        Heading("Bild ändern", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
        Gap(16.dp)
        MainButton("Foto aufnehmen", { photo = false; camera() }, Modifier.fillMaxWidth())
        Gap(10.dp)
        LineButton("Aus der Galerie wählen", { photo = false; gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth())
    }
    if (deleting) AskSheet("Produkt löschen?", "„${p.name}“ verschwindet aus deinem Vorrat. Tagebuch und Rezepte behalten ihre Werte.", "Löschen", { deleting = false }) { deleting = false; back(); vm.deleteProduct(p) }
}

private fun sourceText(p: Product): String {
    val s = when (p.source) {
        Source.OFF -> "Daten und Bild: Open Food Facts" + if (p.checkedAt > 0) ", zuletzt geprüft am ${dateText(p.checkedAt)}." else "."
        Source.BLS -> "Daten: Bundeslebensmittelschlüssel 4.0, Max Rubner-Institut."
        else -> "Selbst angelegt."
    }
    return s + (if (p.edited && p.source != Source.OWN) " Von dir angepasst." else "") + (p.barcode?.let { " Barcode $it." } ?: "")
}

@Composable
/** recipe: Rezept, in das ein neues Produkt gleich mit hineinkommt, sonst 0. */
fun EditProductScreen(vm: MainVm, id: Long, barcode: String?, startName: String, recipe: Long, back: () -> Unit, go: (String) -> Unit) {
    val products by vm.allProducts.collectAsStateWithLifecycle()
    val old = if (id == 0L) null else products.firstOrNull { it.id == id } ?: return
    val draft = remember { vm.draft }
    var name by rememberSaveable { mutableStateOf(old?.name ?: draft?.name ?: startName) }
    var brand by rememberSaveable { mutableStateOf(old?.brand ?: draft?.brand ?: "") }
    var liquid by rememberSaveable { mutableStateOf((old?.unit ?: draft?.unit) == "ml") }
    val n = old?.nutrition
    var kcal by rememberSaveable { mutableStateOf(plain(n?.kcal ?: draft?.kcal)) }
    var protein by rememberSaveable { mutableStateOf(plain(n?.protein ?: draft?.protein)) }
    var fat by rememberSaveable { mutableStateOf(plain(n?.fat ?: draft?.fat)) }
    var sat by rememberSaveable { mutableStateOf(plain(n?.satFat ?: draft?.satFat)) }
    var carbs by rememberSaveable { mutableStateOf(plain(n?.carbs ?: draft?.carbs)) }
    var sugar by rememberSaveable { mutableStateOf(plain(n?.sugar ?: draft?.sugar)) }
    var fiber by rememberSaveable { mutableStateOf(plain(n?.fiber ?: draft?.fiber)) }
    var salt by rememberSaveable { mutableStateOf(plain(n?.salt ?: draft?.salt)) }

    val k = parseNumber(kcal)
    val e = parseNumber(protein)
    val result = if (k != null && e != null) Nutrition(k, e, parseNumber(fat), parseNumber(sat), parseNumber(carbs), parseNumber(sugar), parseNumber(fiber), parseNumber(salt)) else null
    var saving by remember { mutableStateOf(false) }
    val tooMuch = listOf(protein, fat, carbs, fiber, salt).any { (parseNumber(it) ?: 0.0) > 100 } || (k ?: 0.0) > 905

    Column(Modifier.fillMaxSize().imePadding()) {
        TopLine(if (old == null) "Neues Produkt" else "Bearbeiten", back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (draft != null) Hint("In der Datenbank fehlen Angaben. Bitte ergänze sie von der Packung.", warn = true)
            else if (barcode != null) Hint("Der Barcode $barcode ist noch nicht in der Datenbank. Trag die Werte von der Packung ein, dann erkennt die App ihn beim nächsten Scan.")
            Field("Name", name, { name = it.take(120) }, Modifier.fillMaxWidth())
            Field("Marke (freiwillig)", brand, { brand = it.take(60) }, Modifier.fillMaxWidth())
            Segments(listOf("Werte pro 100 g", "Werte pro 100 ml"), if (liquid) 1 else 0, { liquid = it == 1 })
            FieldPair({ Field("Brennwert", kcal, { kcal = it }, it, number = true, suffix = "kcal") }, { Field("Eiweiß", protein, { protein = it }, it, number = true, suffix = "g") })
            FieldPair({ Field("Fett", fat, { fat = it }, it, number = true, suffix = "g") }, { Field("gesättigt", sat, { sat = it }, it, number = true, suffix = "g") })
            FieldPair({ Field("Kohlenhydrate", carbs, { carbs = it }, it, number = true, suffix = "g") }, { Field("davon Zucker", sugar, { sugar = it }, it, number = true, suffix = "g") })
            FieldPair({ Field("Ballaststoffe", fiber, { fiber = it }, it, number = true, suffix = "g") }, { Field("Salz", salt, { salt = it }, it, number = true, suffix = "g", last = true) })
            if (tooMuch) Hint("Mehr als 100 g Nährstoff oder 905 kcal pro 100 g sind nicht möglich.", warn = true)
            else if (result != null && Science.nutritionLooksWrong(result)) Hint("Brennwert und Nährstoffe passen rechnerisch nicht zusammen. Hast du kJ statt kcal eingetragen?", warn = true)
            Gap(4.dp)
        }
        MainButton("Speichern", {
            saving = true
            val base = old ?: Product(source = Source.OWN, barcode = barcode ?: draft?.barcode, name = "", nutrition = result!!)
            vm.saveProduct(base.copy(name = name.trim(), brand = brand.trim(), unit = if (liquid) "ml" else "g", nutrition = result!!, packaging = old?.packaging ?: draft?.packaging ?: ""), draft) { newId ->
                back()
                if (recipe != 0L) vm.collectNew(recipe, newId) else if (old == null) go("product/$newId")
            }
        }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), enabled = name.isNotBlank() && result != null && !tooMuch && !saving)
    }
}

/** Neue Werte aus der Quartalsprüfung übernehmen oder verwerfen. */
@Composable
fun ReviewScreen(vm: MainVm, id: Long, back: () -> Unit) {
    val products by vm.allProducts.collectAsStateWithLifecycle()
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    val p = products.firstOrNull { it.id == id } ?: return
    val new = remember(p.pending) { vm.repo.pendingOf(p) }
    LaunchedEffect(new) { if (new == null) back() }
    if (new == null) return
    val used = recipes.filter { r -> r.items.any { it.productId == id } }

    Column(Modifier.fillMaxSize()) {
        TopLine("", back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Thumb(p, vm.repo.imageDir, 72.dp)
                Heading(p.name, T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight), modifier = Modifier.weight(1f))
            }
            Txt("Bei der Prüfung am ${dateText(p.checkedAt)} standen andere Werte in der Datenbank. Vergleiche sie am besten mit der Packung.", T.body, C.Body)
            Column(Modifier.fillMaxWidth().clip(Corner).background(C.Label)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) {
                    Txt("Pro 100 ${p.unit}", T.strong, C.Ink, Modifier.weight(1.5f)); Txt("Bisher", T.strong, C.Ink, Modifier.weight(1f), TextAlign.End); Txt("Neu", T.strong, C.Ink, Modifier.weight(1f), TextAlign.End)
                }
                Nutrition.rows(p.nutrition).zip(Nutrition.rows(new)).filter { (a, b) -> a.value != null || b.value != null }.forEach { (a, b) ->
                    val c = a.changed(b)
                    val st = if (c) T.strong else T.body
                    fun v(x: Double?) = if (x == null) "–" else "${fmt(x, a.digits)} ${a.unit}"
                    Rule(C.LabelLine)
                    Row(Modifier.fillMaxWidth().background(if (c) C.WarnTint else C.Label).padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Txt(a.label, st, C.Ink, Modifier.weight(1.5f), fit = true); Txt(v(a.value), st, C.Ink, Modifier.weight(1f), TextAlign.End); Txt(v(b.value), st, C.Ink, Modifier.weight(1f), TextAlign.End)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Heading("Wenn du die neuen Werte nimmst")
                used.take(3).forEach { r ->
                    val now = RecipeMath.perPortion(vm.portions(r), r.recipe.portions)
                    val extra = RecipeMath.total(r.items.filter { it.productId == id }.map { Portion(it.amount, new) }) / r.recipe.portions.toDouble()
                    val minus = RecipeMath.total(r.items.filter { it.productId == id }.map { Portion(it.amount, p.nutrition) }) / r.recipe.portions.toDouble()
                    Txt("Eine Portion ${r.recipe.name} hat dann ${fmt(now.kcal - minus.kcal + extra.kcal)} statt ${fmt(now.kcal)} kcal und ${fmt(now.protein - minus.protein + extra.protein, 1)} statt ${fmt(now.protein, 1)} g Eiweiß.", T.body, C.Body)
                }
                Txt("Dein Tagebuch bleibt, wie es ist.", T.body, C.Body)
                if (p.edited) Txt("Deine eigenen Anpassungen an diesem Produkt werden dabei ersetzt.", T.body, C.Warn)
            }
            Gap(4.dp)
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MainButton("Neue Werte übernehmen", { vm.resolve(p, true) }, Modifier.fillMaxWidth())
            LineButton("Bisherige Werte behalten", { vm.resolve(p, false) }, Modifier.fillMaxWidth(), color = C.Outline)
        }
    }
}

// ---------- Rezepte ----------

@Composable
fun RecipesScreen(vm: MainVm, go: (String) -> Unit) {
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    val products by vm.allProducts.collectAsStateWithLifecycle()
    var naming by remember { mutableStateOf(false) }
    val load = rememberRecipeLoader(vm)
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp).padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Heading("Rezepte", T.h1, modifier = Modifier.weight(1f), fit = true)
            RoundButton(I.Info, "Hilfe", { go("help?topic=recipes") })
            GapW(6.dp)
            RoundButton(I.Plus, "Neues Rezept", { naming = true }, Modifier.spot("recipes"), bg = C.Teal, fg = C.Ink)
        }
        Gap(12.dp)
        if (recipes.isEmpty()) {
            Empty("Noch kein Rezept", "Sammle die Zutaten aus deinen Produkten, aus der Datenbank oder scanne sie nacheinander. Die Mengen kommen danach.") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MainButton("Erstes Rezept anlegen", { naming = true }, Modifier.fillMaxWidth())
                    LineButton("Rezept aus Datei übernehmen", load, Modifier.fillMaxWidth(), color = C.Outline)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Txt("Pro Portion", T.small, C.Soft, Modifier.weight(1f)); Txt("kcal", T.small, C.Soft, Modifier.width(col(50.dp)), TextAlign.End, 1, true); Txt("Eiweiß", T.small, C.Soft, Modifier.width(col(50.dp)), TextAlign.End, 1, true)
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(recipes, key = { it.recipe.id }) { r ->
                    val t = remember(r, products) { RecipeMath.perPortion(vm.portions(r), r.recipe.portions) }
                    Column(Modifier.fillMaxWidth().clickable { go("recipe/${r.recipe.id}") }) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Txt(r.recipe.name, T.medium, maxLines = 2)
                                Txt("${r.items.size} Zutaten, ${amountText(r.recipe.portions.toDouble(), "Portion")}", T.small, C.Soft)
                            }
                            Txt(fmt(t.kcal), T.num, modifier = Modifier.width(col(50.dp)), align = TextAlign.End, maxLines = 1, fit = true)
                            Txt(fmt(t.protein, 1), T.num, C.Leaf, Modifier.width(col(50.dp)), TextAlign.End, 1, true)
                        }
                        Rule()
                    }
                }
                item(key = "load") { LineButton("Rezept aus Datei übernehmen", load, Modifier.fillMaxWidth().padding(vertical = 18.dp), color = C.Outline) }
            }
        }
    }
    if (naming) NameSheet("Neues Rezept", "Name", "", "Anlegen", { naming = false }) { n -> naming = false; vm.newRecipe(n) { go("recipe/$it"); go("collect/$it") } }
}

@Composable
fun RecipeScreen(vm: MainVm, id: Long, back: () -> Unit, go: (String) -> Unit) {
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    val products by vm.allProducts.collectAsStateWithLifecycle()
    val r = recipes.firstOrNull { it.recipe.id == id } ?: return
    var view by rememberSaveable { mutableIntStateOf(0) }
    var naming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var eating by remember { mutableStateOf(false) }
    var weighing by remember { mutableStateOf(false) }
    var item by remember { mutableStateOf<RecipeItem?>(null) }
    var cooking by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    val missing = r.items.count { it.amount == 0.0 }
    val portions = remember(r, products) { vm.portions(r) }
    val t = when (view) {
        0 -> RecipeMath.perPortion(portions, r.recipe.portions)
        1 -> RecipeMath.per100(portions, r.recipe.cookedWeight)
        else -> RecipeMath.total(portions)
    }

    Column(Modifier.fillMaxSize()) {
        TopLine("", back) {
            if (r.items.isNotEmpty()) RoundButton(I.Share, "Rezept teilen", { sharing = true })
            RoundButton(I.Edit, "Umbenennen", { naming = true })
            RoundButton(I.Trash, "Rezept löschen", { deleting = true })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Heading(r.recipe.name, T.h1)
            if (missing > 0) Panel {
                Hint(if (missing == 1) "Bei einer Zutat fehlt die Menge. Bis dahin sind die Werte zu niedrig." else "Bei $missing Zutaten fehlt die Menge. Bis dahin sind die Werte zu niedrig.", warn = true)
                Gap(12.dp)
                MainButton("Mengen eintragen", { go("amounts/$id") }, Modifier.fillMaxWidth())
            }
            LabelCard(padding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)) {
                Segments(listOf("1 Portion", "100 g fertig", "Gesamt"), view, { view = it }, light = true)
                Gap(12.dp)
                Ends {
                    Row(Modifier.padding(end = 14.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Txt(fmt(t.kcal), T.big, C.Ink); Txt("kcal", T.strong, C.Ink, Modifier.padding(bottom = 5.dp)) }
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Txt(fmt(t.protein, 1), T.big, C.Ink); Txt("g Eiweiß", T.strong, C.Ink, Modifier.padding(bottom = 5.dp)) }
                }
                Gap(4.dp)
                Txt("${fmt(t.fat, 1)} g Fett, ${fmt(t.carbs, 1)} g Kohlenhydrate", T.small, C.InkSoft)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt("Portionen", T.strong, modifier = Modifier.weight(1f))
                Stepper("${r.recipe.portions}", { if (r.recipe.portions > 1) vm.update(r.recipe.copy(portions = r.recipe.portions - 1)) }, { if (r.recipe.portions < 50) vm.update(r.recipe.copy(portions = r.recipe.portions + 1)) }, "Eine Portion weniger", "Eine Portion mehr")
            }
            Row(Modifier.fillMaxWidth().clip(Corner).clickable { weighing = true }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt("Gewicht nach dem Kochen", T.strong)
                    Txt(if (r.recipe.cookedWeight == null) "Ohne Angabe zählt die Summe der Zutaten." else "Bestimmt die Werte pro 100 g.", T.small, C.Soft)
                }
                Txt(r.recipe.cookedWeight?.let { "${fmt(it)} g" } ?: "Eintragen", if (r.recipe.cookedWeight == null) T.button else T.num, if (r.recipe.cookedWeight == null) C.Teal else C.Text)
            }
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Heading("Zutaten", modifier = Modifier.weight(1f))
                    if (r.items.isNotEmpty()) Txt("Mengen ändern", T.button, C.Teal, Modifier.clip(Corner).clickable { go("amounts/$id") }.padding(horizontal = 8.dp, vertical = 10.dp))
                }
                Gap(6.dp)
                Rule(C.LineStrong)
                val map = products.associateBy { it.id }
                r.items.forEach { i ->
                    val p = map[i.productId]
                    Row(Modifier.fillMaxWidth().clickable(enabled = p != null) { item = i }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Txt(p?.name ?: "Gelöschtes Produkt", T.medium, maxLines = 2)
                            if (i.amount == 0.0) Txt("Menge fehlt", T.small, C.Warn) else Txt("${fmtAmount(i.amount)} ${p?.unit ?: "g"}", T.small, C.Soft)
                        }
                        val x = p?.let { totals(it, i.amount) } ?: Totals()
                        Txt(fmt(x.kcal), T.num, modifier = Modifier.width(col(50.dp)), align = TextAlign.End, maxLines = 1, fit = true)
                        Txt(fmt(x.protein, 1), T.num, C.Leaf, Modifier.width(col(50.dp)), TextAlign.End, 1, true)
                    }
                    Rule()
                }
                Row(Modifier.fillMaxWidth().clickable { go("collect/$id") }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(I.Plus, null, tint = C.Teal, modifier = Modifier.size(22.dp)); Txt("Zutaten hinzufügen", T.button, C.Teal)
                }
            }
            Column(Modifier.padding(bottom = 16.dp)) {
                val steps = r.recipe.stepList
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Heading("Zubereitung", modifier = Modifier.weight(1f))
                    if (steps.isNotEmpty()) Txt("Bearbeiten", T.button, C.Teal, Modifier.clip(Corner).clickable { cooking = true }.padding(horizontal = 8.dp, vertical = 10.dp))
                }
                Gap(6.dp)
                Rule(C.LineStrong)
                if (steps.isEmpty()) Row(Modifier.fillMaxWidth().clickable { cooking = true }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(I.Plus, null, tint = C.Teal, modifier = Modifier.size(22.dp)); Txt("Schritte aufschreiben (freiwillig)", T.button, C.Teal)
                }
                steps.forEachIndexed { n, s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Txt("${n + 1}", T.num, C.Teal, Modifier.width(22.dp))
                        Txt(s, T.body, C.Text, Modifier.weight(1f))
                    }
                    Rule()
                }
            }
        }
        MainButton("Eintragen", { eating = true }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), enabled = r.items.any { it.amount > 0 })
    }

    if (sharing) ShareSheet(vm, r) { sharing = false }
    if (cooking) StepsSheet(r.recipe.steps, { cooking = false }) { vm.update(r.recipe.copy(steps = it)); cooking = false }
    if (naming) NameSheet("Rezept umbenennen", "Name", r.recipe.name, "Speichern", { naming = false }) { vm.update(r.recipe.copy(name = it)); naming = false }
    if (deleting) AskSheet("Rezept löschen?", "„${r.recipe.name}“ wird entfernt. Einträge im Tagebuch bleiben erhalten.", "Löschen", { deleting = false }) { deleting = false; back(); vm.deleteRecipe(r.recipe) }
    var eatDay by remember { mutableLongStateOf(maxOf(vm.day.value, today())) }
    val habits = rememberHabits(vm, mealNow())
    if (eating) RecipeAmount(vm, r, mealNow(), if (eatDay > today()) "Einplanen" else "Heute eintragen", { eating = false }, eatDay, { eatDay = it }, habits.firstOrNull { it.key == "r$id" }) { a, inPortions, m ->
        vm.eat(r, a, inPortions, m, eatDay); vm.showToday(); vm.day.value = eatDay; eating = false; go("today")
    }
    if (weighing) Sheet({ weighing = false }) {
        var w by remember { mutableStateOf(plain(r.recipe.cookedWeight)) }
        Heading("Gewicht nach dem Kochen", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
        Gap(6.dp)
        Txt("Wiege das fertige Gericht ohne Topf. So stimmen die Werte pro 100 g, auch wenn beim Kochen Wasser verdampft oder dazukommt.", T.body, C.Body)
        Gap(12.dp)
        Field("Gewicht", w, { w = it }, rememberAutoFocus().fillMaxWidth(), number = true, suffix = "g", last = true)
        Gap(14.dp)
        MainButton("Speichern", { vm.update(r.recipe.copy(cookedWeight = parseNumber(w)?.takeIf { it > 0 })); weighing = false }, Modifier.fillMaxWidth())
    }
    item?.let { i ->
        val p = products.firstOrNull { it.id == i.productId }
        if (p != null) AmountSheet(p.name, p.unit, i.amount, null, emptyList(), { totals(p, it) }, "Speichern", { item = null }, onDelete = { vm.delete(i); item = null }, deleteText = "Aus dem Rezept entfernen") { a, _ -> vm.update(i.copy(amount = a)); item = null }
    }
}
