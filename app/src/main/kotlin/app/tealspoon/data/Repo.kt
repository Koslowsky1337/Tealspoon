package app.tealspoon.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.room.withTransaction
import app.tealspoon.core.Aisle
import app.tealspoon.core.Nutrition
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

const val DAY_MS = 86_400_000L
const val CHECK_EVERY_MS = 90 * DAY_MS

sealed interface ScanResult {
    data class Saved(val productId: Long, val known: Boolean) : ScanResult
    /** Gefunden, aber kcal oder Eiweiß fehlen. */
    data class Incomplete(val draft: OffProduct) : ScanResult
    data class NotFound(val barcode: String) : ScanResult
    data class Failed(val barcode: String, val offline: Boolean) : ScanResult
}

/** Ein übernommenes Rezept und die dabei neu angelegten Produkte, denen noch ihr Bild fehlt. */
data class Imported(val recipeId: Long, val newProducts: List<Long>)

class Repo(
    private val context: Context, val db: AppDb, private val off: OpenFoodFacts, imageFolder: String = "images",
    val prefs: Prefs = Prefs(context, if (imageFolder == "images") Prefs.DEVICE else imageFolder), val updates: Updates = Updates(context),
) {
    val dao = db.dao()
    val bls = Bls(context)
    private val json = Json { ignoreUnknownKeys = true }
    val imageDir = File(context.filesDir, imageFolder).apply { mkdirs() }

    // ---------- Scannen ----------

    suspend fun scan(barcode: String): ScanResult {
        dao.productByBarcode(barcode)?.let { p ->
            if (p.archived) dao.update(p.copy(archived = false))
            return ScanResult.Saved(p.id, known = true)
        }
        return when (val r = off.product(barcode)) {
            is OffResult.Found -> {
                val n = r.product.nutrition
                if (n == null || r.product.name.isEmpty()) ScanResult.Incomplete(r.product)
                else ScanResult.Saved(saveFromOff(r.product, n), known = false)
            }
            OffResult.NotFound -> ScanResult.NotFound(barcode)
            OffResult.Offline -> ScanResult.Failed(barcode, offline = true)
            OffResult.Busy -> ScanResult.Failed(barcode, offline = false)
        }
    }

    private suspend fun saveFromOff(p: OffProduct, n: Nutrition): Long {
        val now = System.currentTimeMillis()
        val id = dao.insert(
            Product(
                source = Source.OFF, barcode = p.barcode, name = p.name, brand = p.brand, packaging = p.packaging,
                unit = p.unit, nutrition = n, servingSize = p.servingSize, imageUrl = p.imageUrl,
                baseline = json.encodeToString(n), checkedAt = now, createdAt = now, aisle = (p.aisle ?: Aisle.OTHER).name, hints = p.hints.joinToString("|"),
            ),
        )
        return id
    }

    /** Holt das Produktbild nach dem Speichern, damit der Scan nicht darauf wartet. */
    suspend fun fetchImage(productId: Long) {
        val p = dao.product(productId) ?: return
        val url = p.imageUrl ?: return
        if (p.imageFile != null && File(imageDir, p.imageFile).exists()) return
        val bytes = off.image(url) ?: return
        val bmp = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) } ?: return
        setImage(productId, bmp)
    }

    suspend fun setImage(productId: Long, source: Bitmap) = withContext(Dispatchers.IO) {
        val scale = 600f / max(source.width, source.height)
        val bmp = if (scale < 1f) Bitmap.createScaledBitmap(source, (source.width * scale).toInt().coerceAtLeast(1), (source.height * scale).toInt().coerceAtLeast(1), true) else source
        val name = "p${productId}_${System.currentTimeMillis()}.jpg"
        File(imageDir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        val p = dao.product(productId) ?: return@withContext
        p.imageFile?.let { File(imageDir, it).delete() }
        dao.update(p.copy(imageFile = name))
    }

    suspend fun setImage(productId: Long, uri: Uri) = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 1200) sample *= 2
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return@withContext
        // Handys speichern Hochkant-Fotos liegend und merken sich die Drehung nur als Vermerk.
        val turn = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        }.getOrNull() ?: 0f
        setImage(productId, if (turn == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(turn) }, true))
    }

    // ---------- Produkte ----------

    suspend fun productFromBls(food: BlsFood): Long {
        dao.productByBls(food.code)?.let { p ->
            if (p.archived) dao.update(p.copy(archived = false))
            return p.id
        }
        return dao.insert(
            Product(
                source = Source.BLS, blsCode = food.code, name = food.name, nutrition = food.nutrition,
                unit = "g", createdAt = System.currentTimeMillis(), // der BLS rechnet immer pro 100 g, auch bei Getränken
            ),
        )
    }

    suspend fun saveEdited(p: Product, draft: OffProduct?): Long {
        if (p.id != 0L) {
            dao.update(p.copy(edited = true))
            return p.id
        }
        val now = System.currentTimeMillis()
        return dao.insert(
            p.copy(
                edited = true, createdAt = now,
                source = if (draft != null) Source.OFF else Source.OWN,
                imageUrl = draft?.imageUrl, servingSize = draft?.servingSize, aisle = (draft?.aisle ?: Aisle.OTHER).name, hints = draft?.hints.orEmpty().joinToString("|"),
                checkedAt = if (draft != null) now else 0,
            ),
        )
    }

    suspend fun remove(p: Product) {
        if (dao.usesInRecipes(p.id) > 0) {
            dao.update(p.copy(archived = true, pending = null))
        } else {
            p.imageFile?.let { File(imageDir, it).delete() }
            dao.delete(p)
        }
    }

    // ---------- Geteilte Rezepte ----------

    /** Übernimmt ein geprüftes Rezept. Was schon im Vorrat liegt, wird benutzt, der Rest kommt dazu. */
    suspend fun importRecipe(r: SharedRecipe): Imported {
        val fresh = mutableListOf<Long>()
        val id = db.withTransaction {
            val names = dao.allRecipes().map { it.name.lowercase() }.toSet()
            val name = generateSequence(1) { it + 1 }.map { if (it == 1) r.name else "${r.name} $it" }.first { it.lowercase() !in names }
            val recipe = dao.insert(Recipe(name = name, portions = r.portions, cookedWeight = r.cookedWeight, steps = r.steps, createdAt = System.currentTimeMillis()))
            r.items.map { productFor(it, fresh) to it.amount }.groupBy({ it.first }, { it.second })
                .forEach { (product, amounts) -> dao.insert(RecipeItem(recipeId = recipe, productId = product, amount = amounts.sum())) }
            recipe
        }
        return Imported(id, fresh)
    }

    private suspend fun productFor(i: SharedItem, fresh: MutableList<Long>): Long {
        i.barcode?.let { dao.productByBarcode(it) }?.let { p ->
            if (p.archived) dao.update(p.copy(archived = false))
            return p.id
        }
        // Bei Grundzutaten zählen die Werte aus der eigenen Datenbank, nicht die aus der Datei.
        i.blsCode?.let { bls.byCode(it) }?.let { return productFromBls(it) }
        dao.allProducts().firstOrNull { it.source == Source.OWN && it.name == i.name && it.brand == i.brand && it.unit == i.unit && !it.nutrition.differsFrom(i.nutrition) }?.let { p ->
            if (p.archived) dao.update(p.copy(archived = false))
            return p.id
        }
        val off = i.barcode != null
        val id = dao.insert(
            Product(
                source = if (off) Source.OFF else Source.OWN, barcode = i.barcode, name = i.name, brand = i.brand, packaging = i.packaging, unit = i.unit,
                nutrition = i.nutrition, servingSize = i.servingSize, imageUrl = if (off) i.imageUrl else null, createdAt = System.currentTimeMillis(),
                // Noch nie geprüft: Beim nächsten Vergleich mit der Datenbank fallen falsche Werte auf.
                baseline = if (off) json.encodeToString(i.nutrition) else null, checkedAt = 0,
                aisle = Aisle.entries.firstOrNull { it.name == i.aisle }?.name ?: Aisle.OTHER.name, hints = i.hints.orEmpty(),
            ),
        )
        if (off) fresh += id
        return id
    }

    // ---------- Quartalsprüfung ----------

    /** Prüft fällige Produkte und gibt zurück, wie viele geändert sind. Alte Werte bleiben, bis der Nutzer entscheidet. */
    suspend fun checkProducts(all: Boolean = false, limit: Int = 90, pause: suspend () -> Unit, onProgress: (Int, Int) -> Unit = { _, _ -> }): CheckSummary {
        val before = if (all) Long.MAX_VALUE else System.currentTimeMillis() - CHECK_EVERY_MS
        val due = dao.dueForCheck(before, limit)
        var changed = 0
        var failed = 0
        due.forEachIndexed { i, old ->
            if (i > 0) pause()
            onProgress(i, due.size)
            when (val r = off.product(old.barcode!!)) {
                is OffResult.Found -> {
                    val p = dao.product(old.id) ?: return@forEachIndexed
                    val now = r.product.nutrition
                    val base = p.baseline?.let { runCatching { json.decodeFromString<Nutrition>(it) }.getOrNull() }
                    val differs = now != null && base != null && now.differsFrom(base)
                    if (differs) changed++
                    dao.update(
                        p.copy(
                            checkedAt = System.currentTimeMillis(),
                            pending = if (differs) json.encodeToString(now!!) else p.pending,
                            baseline = p.baseline ?: now?.let { json.encodeToString(it) },
                            imageUrl = p.imageUrl ?: r.product.imageUrl,
                            aisle = r.product.aisle?.name ?: p.aisle ?: Aisle.OTHER.name,
                            hints = r.product.hints.joinToString("|").ifEmpty { p.hints.orEmpty() },
                        ),
                    )
                }
                OffResult.NotFound -> dao.product(old.id)?.let { dao.update(it.copy(checkedAt = System.currentTimeMillis(), aisle = it.aisle ?: Aisle.OTHER.name, hints = it.hints.orEmpty())) }
                OffResult.Offline, OffResult.Busy -> failed++
            }
        }
        return CheckSummary(due.size, changed, failed)
    }

    fun pendingOf(p: Product): Nutrition? = p.pending?.let { runCatching { json.decodeFromString<Nutrition>(it) }.getOrNull() }

    suspend fun resolvePending(p: Product, take: Boolean) {
        val new = pendingOf(p) ?: return
        dao.update(
            p.copy(
                nutrition = if (take) new else p.nutrition,
                edited = if (take) false else p.edited,
                baseline = p.pending, pending = null,
            ),
        )
        count(Counter.REVIEWED)
    }

    suspend fun count(name: String, by: Int = 1) = dao.upsert(Counter(name, (dao.counter(name) ?: 0) + by))

    // ---------- Rezepte ----------

    suspend fun removeRecipe(r: Recipe) = db.withTransaction {
        dao.deleteItemsOf(r.id)
        dao.delete(r)
    }
}

data class CheckSummary(val checked: Int, val changed: Int, val failed: Int)
