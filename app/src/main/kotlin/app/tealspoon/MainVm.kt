package app.tealspoon

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.tealspoon.core.Achievement
import app.tealspoon.core.Achievements
import app.tealspoon.core.Aisle
import app.tealspoon.core.DaySum
import app.tealspoon.core.EnergyPlan
import app.tealspoon.core.PlanInput
import app.tealspoon.core.Portion
import app.tealspoon.core.RecipeMath
import app.tealspoon.core.Science
import app.tealspoon.core.Sports
import app.tealspoon.core.Stats
import app.tealspoon.core.Totals
import app.tealspoon.data.Backup
import app.tealspoon.data.BlsFood
import app.tealspoon.data.CheckWorker
import app.tealspoon.data.Counter
import app.tealspoon.data.DiaryEntry
import app.tealspoon.data.OffProduct
import app.tealspoon.data.Product
import app.tealspoon.data.Profile
import app.tealspoon.data.Recipe
import app.tealspoon.data.RecipeItem
import app.tealspoon.data.RecipeWithItems
import app.tealspoon.data.Repo
import app.tealspoon.data.ScanResult
import app.tealspoon.data.Source
import app.tealspoon.data.SportAnswer
import app.tealspoon.data.SportDay
import app.tealspoon.data.SportEntry
import app.tealspoon.data.SportReminder
import app.tealspoon.data.Unlocked
import app.tealspoon.data.WeightEntry
import java.time.LocalDate
import java.time.Period
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun today(): Long = LocalDate.now().toEpochDay()

/** So weit im Voraus lässt sich Essen planen. */
const val PLAN_DAYS = 28L

val MEALS = listOf("Frühstück", "Mittagessen", "Abendessen", "Snacks")

/** Alles, was Körper und Tagesziel betrifft, in einem Stand. */
data class BodyState(
    val loaded: Boolean = false,
    val profile: Profile = Profile(),
    val weights: List<WeightEntry> = emptyList(),
    val sportDays: Map<Long, String> = emptyMap(),
    val sportEntries: Map<Long, List<SportEntry>> = emptyMap(),
) {
    val currentKg: Double? get() = weights.lastOrNull()?.kg

    fun weightOn(day: Long): Double? = (weights.lastOrNull { it.day <= day } ?: weights.firstOrNull())?.kg

    fun ageOn(day: Long): Int? = profile.birthDay?.let { Period.between(LocalDate.ofEpochDay(it), LocalDate.ofEpochDay(day)).years }

    fun sportKcal(day: Long): Double = sportEntries[day].orEmpty().sumOf { it.kcal }

    /** Reicht das für Grundumsatz und Tagesziel? */
    val complete: Boolean get() = profile.sex != null && profile.birthDay != null && profile.heightCm != null && weights.isNotEmpty()

    /** Ist es Zeit, die Angaben wieder zu bestätigen? Vor der ersten Bestätigung zählt die letzte Messung. */
    fun checkDue(day: Long): Boolean {
        val since = profile.confirmedAt.takeIf { it > 0 } ?: weights.lastOrNull()?.day ?: return false
        return complete && day - since >= profile.checkWeeks * 7
    }

    fun planFor(day: Long): EnergyPlan? = Science.plan(
        PlanInput(
            sex = profile.sex, ageYears = ageOn(day), heightCm = profile.heightCm, weightKg = weightOn(day),
            bodyFatPercent = profile.bodyFat, pal = profile.pal, goal = profile.goal,
            proteinFactor = profile.proteinFactor, addSport = profile.addSport, sportKcal = sportKcal(day),
        ),
    )
}

/** Ein Tag für die Wochen- und Monatsansicht. */
fun daySum(day: Long, entries: List<DiaryEntry>, body: BodyState): DaySum {
    val (planned, eaten) = entries.partition { it.planned }
    val plan = body.planFor(day)?.takeIf { it.adult }
    val sport = body.sportEntries[day].orEmpty()
    return DaySum(
        day = day, kcal = eaten.sumOf { it.kcal }, protein = eaten.sumOf { it.protein }, planned = planned.sumOf { it.kcal },
        target = plan?.target, proteinGoal = plan?.protein, logged = eaten.isNotEmpty(),
        sport = body.sportDays[day] == SportAnswer.YES, sportMinutes = sport.sumOf { it.minutes }, sportKcal = sport.sumOf { it.kcal },
        activeMinutes = sport.sumOf { Sports.activeMinutes(it.code, it.minutes) },
    )
}

data class ScanUi(val busy: Boolean = false, val result: ScanResult? = null)

/** Was beim Nacheinander-Scannen aus einem Barcode wurde. */
enum class SeriesState { ADDED, KNOWN, MISSING, INCOMPLETE, FAILED }

data class SeriesItem(val barcode: String, val name: String, val state: SeriesState, val draft: OffProduct? = null)

data class SeriesUi(val busy: Boolean = false, val items: List<SeriesItem> = emptyList())

data class CheckUi(val running: Boolean = false, val done: Int = 0, val total: Int = 0, val message: String? = null)

@OptIn(kotlinx.coroutines.FlowPreview::class)
class MainVm(app: Application, other: Repo?) : AndroidViewModel(app) {
    constructor(app: Application) : this(app, null)

    private val tealspoon = app as TealspoonApp
    /** Der Selbsttest der Test-App übergibt hier eine eigene Datenbank. */
    val repo = other ?: tealspoon.repo
    private val dao = repo.dao

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    val day = MutableStateFlow(today())
    /** Ansicht auf der Startseite: 0 Tag, 1 Woche, 2 Monat. */
    val view = MutableStateFlow(0)

    fun showToday() {
        day.value = today()
        view.value = 0
    }

    /** Die Einrichtung läuft. Bleibt an, auch wenn unterwegs schon alles Nötige eingetragen ist. */
    val setup = MutableStateFlow(false)

    val allProducts: StateFlow<List<Product>> = dao.products().state(emptyList())
    val products: StateFlow<List<Product>> = dao.products().map { l -> l.filter { !it.archived } }.state(emptyList())
    val recipes: StateFlow<List<RecipeWithItems>> = dao.recipes().state(emptyList())
    val diary: StateFlow<List<DiaryEntry>> = dao.diary().state(emptyList())
    val unlocked: StateFlow<List<Unlocked>> = dao.unlocked().state(emptyList())

    val body: StateFlow<BodyState> = combine(dao.profile(), dao.weights(), dao.sportDays(), dao.sportEntries()) { p, w, d, e ->
        BodyState(true, p ?: Profile(), w, d.associate { it.day to it.answer }, e.groupBy { it.day })
    }.state(BodyState())

    val stats: StateFlow<Stats> = combine(
        combine(products, recipes, ::Pair), diary, body, dao.counters(),
    ) { (products, recipes), diary, body, counters -> buildStats(products, recipes, diary, body, counters) }
        .flowOn(Dispatchers.Default).state(Stats())

    private val news = Channel<List<Achievement>>(Channel.BUFFERED)
    /** Neu erreichte Erfolge. Mehrere auf einmal kommen zusammen, damit es nur einen Hinweis gibt. */
    val newAchievements: Flow<List<Achievement>> = news.receiveAsFlow()

    /** Ziel aus einer angetippten Benachrichtigung, siehe [app.tealspoon.data.Open]. */
    val open = MutableStateFlow<String?>(null)
    /** Auswahl in der Produktliste: 0 alle, 1 zu prüfen, 2 ohne Barcode. */
    val productFilter = MutableStateFlow(0)

    val scan = MutableStateFlow(ScanUi())
    val check = MutableStateFlow(CheckUi())

    /** Unvollständige Daten aus einem Scan, die im Formular ergänzt werden. */
    var draft: OffProduct? = null

    init {
        viewModelScope.launch {
            var first = true
            body.filter { it.loaded }.collect { b ->
                val p = b.profile
                val blank = p.sex == null && p.birthDay == null && p.heightCm == null && b.weights.isEmpty()
                if (!p.setupDone && (blank || first && !b.complete)) setup.value = true
                first = false
            }
        }
        viewModelScope.launch {
            stats.debounce(400).collect { s ->
                val fresh = Achievements.all.filter { it.progress(s) >= it.goal && dao.insert(Unlocked(it.id, System.currentTimeMillis())) != -1L }
                if (fresh.isNotEmpty()) news.send(fresh)
            }
        }
    }

    private fun buildStats(products: List<Product>, recipes: List<RecipeWithItems>, all: List<DiaryEntry>, body: BodyState, counters: List<Counter>): Stats {
        val diary = all.filter { !it.planned }
        val byDay = diary.groupBy { it.day }
        val green = products.filter { it.shelf == Aisle.PRODUCE || it.blsCode?.firstOrNull() in listOf('F', 'G') }.map { it.id }.toSet()
        val greenRecipes = recipes.filter { r -> r.items.any { it.productId in green } }.map { it.recipe.id }.toSet()
        val sport = body.sportEntries.values.flatten()
        val foods = byDay.mapValues { (_, l) -> l.map { it.productId?.let { p -> "p$p" } ?: it.recipeId?.let { r -> "r$r" } ?: it.name }.toSet() }
        fun counter(n: String) = counters.firstOrNull { it.name == n }?.value ?: 0
        return Stats(
            products = products.size,
            scanned = products.count { it.source == Source.OFF },
            recipes = recipes.count { it.items.isNotEmpty() },
            recipeMeals = diary.count { it.recipeId != null },
            diaryDays = byDay.keys,
            proteinDays = byDay.count { (d, l) -> body.planFor(d)?.let { plan -> l.sumOf { it.protein } >= plan.protein } ?: false },
            varietyBestWeek = foods.keys.maxOfOrNull { start -> (start until start + 7).flatMap { foods[it].orEmpty() }.toSet().size } ?: 0,
            sportDays = body.sportDays.filterValues { it == SportAnswer.YES }.keys,
            sportAnswers = body.sportDays.size,
            weightDays = body.weights.map { it.day }.toSet(),
            reviewed = counter(Counter.REVIEWED),
            backups = counter(Counter.BACKUPS),
            ownProducts = products.count { it.source == Source.OWN },
            fullDays = byDay.count { (_, l) -> l.map { it.meal }.containsAll(listOf(0, 1, 2)) },
            greenDays = byDay.count { (_, l) -> l.any { it.productId in green || it.recipeId in greenRecipes } },
            sportKinds = sport.map { it.code + if (it.code == Sports.OTHER) it.name.lowercase() else "" }.toSet().size,
            sportMinutes = sport.sumOf { it.minutes },
            planned = counter(Counter.PLANNED),
            plannedEaten = counter(Counter.PLANNED_EATEN),
            lists = counter(Counter.LISTS),
            confirmed = counter(Counter.CONFIRMED),
            setUp = body.complete,
        )
    }

    // ---------- Scannen ----------

    private var scanJob: Job? = null

    fun onBarcode(code: String) {
        if (scan.value.busy) return
        scan.value = ScanUi(busy = true)
        scanJob = viewModelScope.launch {
            val r = repo.scan(code)
            if (r is ScanResult.Saved && !r.known) viewModelScope.launch { repo.fetchImage(r.productId) }
            DebugTools.log("Scan $code: ${r.javaClass.simpleName}")
            scan.value = ScanUi(result = r)
        }
    }

    fun resetScan() {
        scanJob?.cancel()
        scan.value = ScanUi()
    }

    // ---------- Produkte ----------

    suspend fun addBls(food: BlsFood): Long = repo.productFromBls(food)

    fun saveProduct(p: Product, draft: OffProduct?, done: (Long) -> Unit) = viewModelScope.launch {
        val id = repo.saveEdited(p, draft)
        this@MainVm.draft = null
        done(id)
        if (draft != null) repo.fetchImage(id)
    }

    fun rememberOffer(p: Product, term: String) = viewModelScope.launch { repo.dao.product(p.id)?.let { repo.dao.update(it.copy(offerTerm = term)) } }

    fun deleteProduct(p: Product) = viewModelScope.launch { repo.remove(p) }
    fun setImage(id: Long, uri: Uri) = viewModelScope.launch { repo.setImage(id, uri) }
    fun setImage(id: Long, bmp: Bitmap) = viewModelScope.launch { repo.setImage(id, bmp) }
    fun resolve(p: Product, take: Boolean) = viewModelScope.launch { repo.resolvePending(p, take) }

    fun checkNow() {
        if (check.value.running) return
        viewModelScope.launch {
            check.value = CheckUi(running = true)
            val s = repo.checkProducts(all = true, limit = 500, pause = { delay(CheckWorker.PAUSE_MS) }) { i, n -> check.value = CheckUi(true, i, n) }
            val text = when {
                s.checked == 0 -> "Noch keine gescannten Produkte vorhanden."
                s.failed == s.checked -> "Open Food Facts war nicht erreichbar. Versuche es später noch einmal."
                s.changed == 0 && s.checked - s.failed == 1 -> "Ein Produkt geprüft, nichts hat sich geändert."
                s.changed == 0 -> "${s.checked - s.failed} Produkte geprüft, nichts hat sich geändert."
                s.changed == 1 -> "Ein Produkt hat neue Werte und wartet auf deine Prüfung."
                else -> "${s.changed} Produkte haben neue Werte und warten auf deine Prüfung."
            }
            DebugTools.log("Prüfung: ${s.checked} geprüft, ${s.changed} geändert, ${s.failed} ohne Antwort")
            check.value = CheckUi(message = text)
        }
    }

    // ---------- Tagebuch ----------

    /** Für kommende Tage ist ein Eintrag geplant und zählt erst, wenn er abgehakt ist. */
    private suspend fun add(e: DiaryEntry, t: Totals) {
        val planned = e.day > today()
        dao.insert(
            e.copy(
                kcal = t.kcal, protein = t.protein, fat = t.fat, carbs = t.carbs, satFat = t.satFat, sugar = t.sugar, fiber = t.fiber, salt = t.salt,
                createdAt = System.currentTimeMillis(), planned = planned,
            ),
        )
        if (planned) repo.count(Counter.PLANNED)
    }

    fun eat(product: Product, amount: Double, meal: Int, day: Long) = viewModelScope.launch {
        add(
            DiaryEntry(day = day, meal = meal, productId = product.id, name = product.name, amount = amount, unit = product.unit, kcal = 0.0, protein = 0.0),
            RecipeMath.total(listOf(Portion(amount, product.nutrition))),
        )
    }

    fun eat(recipe: RecipeWithItems, amount: Double, inPortions: Boolean, meal: Int, day: Long) = viewModelScope.launch {
        val items = portions(recipe)
        add(
            DiaryEntry(day = day, meal = meal, recipeId = recipe.recipe.id, name = recipe.recipe.name, amount = amount, unit = if (inPortions) "Portion" else "g", kcal = 0.0, protein = 0.0),
            if (inPortions) RecipeMath.perPortion(items, recipe.recipe.portions) * amount else RecipeMath.per100(items, recipe.recipe.cookedWeight) * (amount / 100.0),
        )
    }

    fun markEaten(list: List<DiaryEntry>) = viewModelScope.launch {
        list.forEach { dao.update(it.copy(planned = false)) }
        repo.count(Counter.PLANNED_EATEN, list.size)
    }

    fun markPlanned(e: DiaryEntry) = viewModelScope.launch { dao.update(e.copy(planned = true)) }

    /** Alle Einträge eines Tages auf andere Tage übernehmen, dort als Plan. */
    fun copyDay(from: Long, to: Set<Long>) = viewModelScope.launch {
        val entries = diary.value.filter { it.day == from }
        val now = System.currentTimeMillis()
        dao.insertDiary(to.flatMap { d -> entries.map { it.copy(id = 0, day = d, planned = true, createdAt = now) } })
        repo.count(Counter.PLANNED, entries.size * to.size)
    }

    fun countList() = viewModelScope.launch { repo.count(Counter.LISTS) }

    /** Menge ändern: die beim Eintragen festgehaltenen Nährwerte wachsen im gleichen Verhältnis mit. */
    fun changeAmount(e: DiaryEntry, amount: Double, meal: Int) = viewModelScope.launch {
        val f = if (e.amount > 0) amount / e.amount else 1.0
        dao.update(
            e.copy(
                amount = amount, meal = meal, kcal = e.kcal * f, protein = e.protein * f, fat = e.fat * f, carbs = e.carbs * f,
                satFat = e.satFat?.times(f), sugar = e.sugar?.times(f), fiber = e.fiber?.times(f), salt = e.salt?.times(f),
            ),
        )
    }

    fun delete(e: DiaryEntry) = viewModelScope.launch { dao.delete(e) }

    // ---------- Rezepte ----------

    fun portions(r: RecipeWithItems): List<Portion> {
        val map = allProducts.value.associateBy { it.id }
        return r.items.mapNotNull { i -> map[i.productId]?.let { Portion(i.amount, it.nutrition) } }
    }

    fun newRecipe(name: String, done: (Long) -> Unit) = viewModelScope.launch {
        done(dao.insert(Recipe(name = name.trim(), createdAt = System.currentTimeMillis())))
    }

    fun update(r: Recipe) = viewModelScope.launch { dao.update(r) }
    fun deleteRecipe(r: Recipe) = viewModelScope.launch { repo.removeRecipe(r) }
    fun setAmount(i: RecipeItem, amount: Double) = viewModelScope.launch { dao.setAmount(i.id, amount) }

    /** Legt eine Zutat ohne Menge ins Rezept. Was schon drin ist, kommt nicht doppelt dazu. */
    suspend fun collect(recipeId: Long, productId: Long): Boolean {
        if (dao.itemsOf(recipeId).any { it.productId == productId }) return false
        dao.insert(RecipeItem(recipeId = recipeId, productId = productId, amount = 0.0))
        return true
    }

    val series = MutableStateFlow(SeriesUi())

    fun startSeries() { series.value = SeriesUi() }

    /** Die Kamera meldet dieselbe Packung immer wieder. Nur neue und beim letzten Mal gescheiterte Barcodes zählen. */
    fun onSeries(code: String, recipeId: Long) {
        val now = series.value
        if (now.busy || now.items.any { it.barcode == code && it.state != SeriesState.FAILED }) return
        series.value = now.copy(busy = true)
        viewModelScope.launch {
            val item = when (val r = repo.scan(code)) {
                is ScanResult.Saved -> {
                    if (!r.known) viewModelScope.launch { repo.fetchImage(r.productId) }
                    SeriesItem(code, dao.product(r.productId)?.name ?: code, if (collect(recipeId, r.productId)) SeriesState.ADDED else SeriesState.KNOWN)
                }
                is ScanResult.Incomplete -> SeriesItem(code, r.draft.name.ifEmpty { "Barcode $code" }, SeriesState.INCOMPLETE, r.draft)
                is ScanResult.NotFound -> SeriesItem(code, "Barcode $code", SeriesState.MISSING)
                is ScanResult.Failed -> SeriesItem(code, "Barcode $code", SeriesState.FAILED)
            }
            DebugTools.log("Zutat $code: ${item.state}")
            series.value = SeriesUi(items = series.value.items.filter { it.barcode != code } + item)
        }
    }

    /** Ein von Hand ergänztes Produkt kommt gleich mit ins Rezept. */
    fun collectNew(recipeId: Long, productId: Long) = viewModelScope.launch {
        collect(recipeId, productId)
        val p = dao.product(productId) ?: return@launch
        series.value = series.value.let { s -> s.copy(items = s.items.map { if (it.barcode == p.barcode) it.copy(name = p.name, state = SeriesState.ADDED, draft = null) else it }) }
    }
    fun update(i: RecipeItem) = viewModelScope.launch { dao.update(i) }
    fun delete(i: RecipeItem) = viewModelScope.launch { dao.delete(i) }

    // ---------- Körper ----------

    fun saveProfile(change: (Profile) -> Profile) = viewModelScope.launch {
        dao.upsert(change(dao.profileNow() ?: Profile()))
    }

    fun finishSetup() = viewModelScope.launch {
        dao.upsert((dao.profileNow() ?: Profile()).copy(setupDone = true, confirmedAt = today()))
        showToday()
        setup.value = false
    }

    /** Die Angaben stimmen noch. Die nächste Nachfrage kommt nach dem eingestellten Abstand. */
    fun confirmProfile() = viewModelScope.launch {
        dao.upsert((dao.profileNow() ?: Profile()).copy(confirmedAt = today()))
        repo.count(Counter.CONFIRMED)
    }

    fun saveWeight(day: Long, kg: Double) = viewModelScope.launch { dao.upsert(WeightEntry(day, kg)) }
    fun delete(w: WeightEntry) = viewModelScope.launch { dao.delete(w) }

    // ---------- Sport ----------

    fun answerSport(day: Long, answer: String) = viewModelScope.launch {
        dao.upsert(SportDay(day, answer))
        if (answer != SportAnswer.YES) body.value.sportEntries[day].orEmpty().forEach { dao.delete(it) }
        if (answer == SportAnswer.LATER) SportReminder.schedule(tealspoon, day)
    }

    fun saveSport(e: SportEntry) = viewModelScope.launch {
        dao.upsert(SportDay(e.day, SportAnswer.YES))
        if (e.id == 0L) dao.insert(e) else dao.update(e)
    }

    fun delete(e: SportEntry) = viewModelScope.launch { dao.delete(e) }

    // ---------- Backup ----------

    private val backup = Backup(repo)

    fun writeBackup(uri: Uri, done: (Boolean) -> Unit) = file(done) {
        tealspoon.contentResolver.openOutputStream(uri, "wt")!!.use { backup.write(it) }
        repo.count(Counter.BACKUPS)
        true
    }

    fun readBackup(uri: Uri, done: (Boolean) -> Unit) = file(done) {
        val ok = tealspoon.contentResolver.openInputStream(uri)!!.use { backup.read(it) }
        // Mit einem vollständigen Backup ist die Einrichtung erledigt.
        if (ok && dao.profileNow()?.heightCm != null && dao.allWeights().isNotEmpty()) setup.value = false
        ok
    }

    fun writeCsv(uri: Uri, done: (Boolean) -> Unit) = file(done) {
        tealspoon.contentResolver.openOutputStream(uri, "wt")!!.use { backup.writeCsv(it, MEALS) }
        true
    }

    private fun file(done: (Boolean) -> Unit, block: suspend () -> Boolean) = viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) { runCatching { block() }.onFailure { DebugTools.log("Datei: $it") }.getOrDefault(false) }
        DebugTools.log("Datei gespeichert oder gelesen: $ok")
        done(ok)
    }

    suspend fun awaitProduct(id: Long): Product? = allProducts.map { l -> l.firstOrNull { it.id == id } }.first { it != null }
}
