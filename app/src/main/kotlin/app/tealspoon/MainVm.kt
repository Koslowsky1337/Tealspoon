package app.tealspoon

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.tealspoon.core.Achievement
import app.tealspoon.core.Achievements
import app.tealspoon.core.EnergyPlan
import app.tealspoon.core.PlanInput
import app.tealspoon.core.Portion
import app.tealspoon.core.RecipeMath
import app.tealspoon.core.Science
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun today(): Long = LocalDate.now().toEpochDay()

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

    fun planFor(day: Long): EnergyPlan? = Science.plan(
        PlanInput(
            sex = profile.sex, ageYears = ageOn(day), heightCm = profile.heightCm, weightKg = weightOn(day),
            bodyFatPercent = profile.bodyFat, pal = profile.pal, goal = profile.goal,
            proteinFactor = profile.proteinFactor, addSport = profile.addSport, sportKcal = sportKcal(day),
        ),
    )
}

data class ScanUi(val busy: Boolean = false, val result: ScanResult? = null)

data class CheckUi(val running: Boolean = false, val done: Int = 0, val total: Int = 0, val message: String? = null)

@OptIn(kotlinx.coroutines.FlowPreview::class)
class MainVm(app: Application) : AndroidViewModel(app) {
    private val tealspoon = app as TealspoonApp
    val repo = tealspoon.repo
    private val dao = repo.dao

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    val day = MutableStateFlow(today())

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
            stats.debounce(400).collect { s ->
                val fresh = Achievements.all.filter { it.progress(s) >= it.goal && dao.insert(Unlocked(it.id, System.currentTimeMillis())) != -1L }
                if (fresh.isNotEmpty()) news.send(fresh)
            }
        }
    }

    private fun buildStats(products: List<Product>, recipes: List<RecipeWithItems>, diary: List<DiaryEntry>, body: BodyState, counters: List<Counter>): Stats {
        val byDay = diary.groupBy { it.day }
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
                s.changed == 0 -> "${s.checked - s.failed} Produkte geprüft, nichts hat sich geändert."
                s.changed == 1 -> "Ein Produkt hat neue Werte und wartet auf deine Prüfung."
                else -> "${s.changed} Produkte haben neue Werte und warten auf deine Prüfung."
            }
            DebugTools.log("Prüfung: ${s.checked} geprüft, ${s.changed} geändert, ${s.failed} ohne Antwort")
            check.value = CheckUi(message = text)
        }
    }

    // ---------- Tagebuch ----------

    fun eat(product: Product, amount: Double, meal: Int, day: Long) = viewModelScope.launch {
        val p = Portion(amount, product.nutrition)
        dao.insert(
            DiaryEntry(
                day = day, meal = meal, productId = product.id, name = product.name, amount = amount, unit = product.unit,
                kcal = p.kcal, protein = p.protein, fat = p.fat, carbs = p.carbs, createdAt = System.currentTimeMillis(),
            ),
        )
    }

    fun eat(recipe: RecipeWithItems, amount: Double, inPortions: Boolean, meal: Int, day: Long) = viewModelScope.launch {
        val items = portions(recipe)
        val t: Totals = if (inPortions) RecipeMath.perPortion(items, recipe.recipe.portions) * amount
        else RecipeMath.per100(items, recipe.recipe.cookedWeight) * (amount / 100.0)
        dao.insert(
            DiaryEntry(
                day = day, meal = meal, recipeId = recipe.recipe.id, name = recipe.recipe.name, amount = amount,
                unit = if (inPortions) "Portion" else "g", kcal = t.kcal, protein = t.protein, fat = t.fat, carbs = t.carbs,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    /** Menge ändern: die beim Eintragen festgehaltenen Nährwerte wachsen im gleichen Verhältnis mit. */
    fun changeAmount(e: DiaryEntry, amount: Double, meal: Int) = viewModelScope.launch {
        val f = if (e.amount > 0) amount / e.amount else 1.0
        dao.update(e.copy(amount = amount, meal = meal, kcal = e.kcal * f, protein = e.protein * f, fat = e.fat * f, carbs = e.carbs * f))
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
    fun addIngredient(recipeId: Long, productId: Long, amount: Double) = viewModelScope.launch {
        dao.insert(RecipeItem(recipeId = recipeId, productId = productId, amount = amount))
    }
    fun update(i: RecipeItem) = viewModelScope.launch { dao.update(i) }
    fun delete(i: RecipeItem) = viewModelScope.launch { dao.delete(i) }

    // ---------- Körper ----------

    fun saveProfile(change: (Profile) -> Profile) = viewModelScope.launch {
        dao.upsert(change(dao.profileNow() ?: Profile()))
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
        tealspoon.contentResolver.openInputStream(uri)!!.use { backup.read(it) }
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
