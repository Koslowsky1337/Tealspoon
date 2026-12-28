package app.tealspoon.data

import androidx.room.withTransaction
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupData(
    val format: Int = 1,
    val profile: Profile? = null,
    val products: List<Product> = emptyList(),
    val recipes: List<Recipe> = emptyList(),
    val recipeItems: List<RecipeItem> = emptyList(),
    val diary: List<DiaryEntry> = emptyList(),
    val weights: List<WeightEntry> = emptyList(),
    val sportDays: List<SportDay> = emptyList(),
    val sportEntries: List<SportEntry> = emptyList(),
    val unlocked: List<Unlocked> = emptyList(),
    val counters: List<Counter> = emptyList(),
)

/** Backup als Zip: data.json plus die Produktbilder. */
class Backup(private val repo: Repo) {
    private val json = Json { ignoreUnknownKeys = true }
    private val dao = repo.dao

    /** Schreibt alles und liefert eine Prüfsumme des Inhalts. Gleiche Summe heißt: Seitdem hat sich nichts geändert. */
    suspend fun write(out: OutputStream): String = withContext(Dispatchers.IO) {
        val data = BackupData(
            profile = dao.profileNow(), products = dao.allProducts(), recipes = dao.allRecipes(), recipeItems = dao.allItems(),
            diary = dao.allDiary(), weights = dao.allWeights(), sportDays = dao.allSportDays(), sportEntries = dao.allSportEntries(),
            unlocked = dao.allUnlocked(), counters = dao.allCounters(),
        )
        val text = json.encodeToString(data).toByteArray()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("data.json"))
            zip.write(text)
            zip.closeEntry()
            data.products.mapNotNull { it.imageFile }.forEach { name ->
                val f = File(repo.imageDir, name)
                if (f.exists()) {
                    zip.putNextEntry(ZipEntry("images/$name"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        MessageDigest.getInstance("SHA-256").digest(text).joinToString("") { "%02x".format(it) }
    }

    /**
     * Ersetzt alle Daten. Erst wird die Datei vollständig gelesen, dann läuft Löschen und Einfügen in einem Schritt.
     * Geht dabei etwas schief, bleibt alles, wie es war. Und nichts anderes kann dazwischen schreiben, zum Beispiel ein neuer Erfolg.
     */
    suspend fun read(input: InputStream): Boolean = withContext(Dispatchers.IO) {
        var data: BackupData? = null
        val images = mutableMapOf<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val image = IMAGE.matchEntire(e.name)
                when {
                    e.name == "data.json" -> data = runCatching { json.decodeFromString<BackupData>(zip.readBytes().decodeToString()) }.getOrNull()
                    image != null -> images[image.groupValues[1]] = zip.readBytes()
                }
            }
        }
        val d = data ?: return@withContext false
        if (d.format != 1) return@withContext false
        repo.db.withTransaction {
            dao.clearProducts()
            dao.clearRecipes()
            dao.clearItems()
            dao.clearDiary()
            dao.clearWeights()
            dao.clearSportDays()
            dao.clearSportEntries()
            dao.clearProfile()
            dao.clearUnlocked()
            dao.clearCounters()
            d.profile?.let { dao.upsert(it) }
            dao.insertProducts(d.products)
            dao.insertRecipes(d.recipes)
            dao.insertItems(d.recipeItems)
            dao.insertDiary(d.diary)
            dao.insertWeights(d.weights)
            dao.insertSportDays(d.sportDays)
            dao.insertSportEntries(d.sportEntries)
            dao.insertUnlocked(d.unlocked)
            dao.insertCounters(d.counters)
        }
        images.forEach { (name, bytes) -> File(repo.imageDir, name).writeBytes(bytes) }
        repo.imageDir.listFiles()?.forEach { if (it.name !in images) it.delete() }
        true
    }

    /** Tagebuch als CSV für Excel: Semikolon, Komma als Dezimalzeichen, UTF-8 mit BOM. */
    suspend fun writeCsv(out: OutputStream, meals: List<String>) = withContext(Dispatchers.IO) {
        out.bufferedWriter().use { w ->
            w.write("\uFEFFDatum;Mahlzeit;Name;Menge;Einheit;kcal;Eiweiß (g);Fett (g);Kohlenhydrate (g);Status\r\n")
            dao.allDiary().forEach { e ->
                fun n(v: Double) = String.format(Locale.GERMANY, "%.1f", v)
                val name = csvText(e.name)
                w.write("${LocalDate.ofEpochDay(e.day)};${meals.getOrElse(e.meal) { "" }};$name;${n(e.amount)};${e.unit};${n(e.kcal)};${n(e.protein)};${n(e.fat)};${n(e.carbs)};${if (e.planned) "geplant" else "gegessen"}\r\n")
            }
        }
    }

    companion object {
        private val IMAGE = Regex("images/(p[0-9_]+\\.jpg)")

        /** Anführungszeichen schützen, und Namen wie "=1+1" nicht als Formel ausführen lassen. */
        fun csvText(s: String): String {
            val safe = if (s.firstOrNull() in listOf('=', '+', '-', '@')) "'$s" else s
            return "\"" + safe.replace("\"", "\"\"") + "\""
        }
    }
}
