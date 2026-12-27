package app.tealspoon

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import app.tealspoon.core.Goal
import app.tealspoon.core.Nutrition
import app.tealspoon.core.Pal
import app.tealspoon.core.Sex
import app.tealspoon.data.*
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Beispieldaten für den automatischen Durchlauf. Rührt vorhandene Daten nicht an. */
class DemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val repo = (application as TealspoonApp).repo
            withContext(Dispatchers.Default) {
                if (repo.dao.allProducts().isEmpty() && repo.dao.profileNow() == null) fill(repo)
                if (intent.getBooleanExtra("roundtrip", false)) Log.i("Tealspoon", "ROUNDTRIP " + roundtrip(repo))
            }
            startActivity(Intent(this@DemoActivity, MainActivity::class.java))
            finish()
        }
    }

    /** Speichert ein Backup, spielt es wieder ein und vergleicht alle Daten samt Bild. */
    private suspend fun roundtrip(repo: Repo): String {
        val dao = repo.dao
        val product = dao.allProducts().first()
        repo.setImage(product.id, Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888))
        suspend fun all() = listOf(dao.profileNow(), dao.allProducts(), dao.allRecipes(), dao.allItems(), dao.allDiary(), dao.allWeights(), dao.allSportDays(), dao.allSportEntries())
        val before = all()
        val file = File(cacheDir, "roundtrip.zip")
        Backup(repo).write(file.outputStream())
        dao.upsert(Profile(heightCm = 150.0))
        dao.allDiary().forEach { dao.delete(it) }
        repo.imageDir.listFiles()?.forEach { it.delete() }
        if (Backup(repo).read("kein Backup".byteInputStream())) return "fehler: fremde Datei angenommen"
        if (dao.allProducts().isEmpty()) return "fehler: fremde Datei hat Daten gelöscht"
        if (!Backup(repo).read(file.inputStream())) return "fehler: Backup nicht gelesen"
        if (all() != before) return "fehler: Daten weichen ab"
        val image = dao.product(product.id)?.imageFile ?: return "fehler: Bildname fehlt"
        return if (File(repo.imageDir, image).length() > 0) "ok" else "fehler: Bild fehlt"
    }

    private suspend fun fill(repo: Repo) {
        val dao = repo.dao
        val t = today()
        val now = System.currentTimeMillis()
        dao.upsert(Profile(sex = Sex.MALE, birthDay = LocalDate.now().minusYears(34).minusDays(40).toEpochDay(), heightCm = 178.0, bodyFat = 20.0, pal = Pal.MIXED, goal = Goal.LOSE_SLOW, targetKg = 78.0))
        listOf(84.6, 84.3, 84.4, 83.9, 83.6, 83.7, 83.2, 82.9, 83.0, 82.6, 82.3, 82.0).forEachIndexed { i, kg -> dao.upsert(WeightEntry(t - (11 - i) * 7L, kg)) }

        suspend fun own(name: String, brand: String, n: Nutrition, pending: Nutrition? = null) = dao.insert(
            Product(source = Source.OFF, name = name, brand = brand, nutrition = n, checkedAt = now, createdAt = now, baseline = Json.encodeToString(n), pending = pending?.let { Json.encodeToString(it) }),
        )
        suspend fun bls(q: String) = repo.productFromBls(repo.bls.search(q).first())
        val pasta = Nutrition(350.0, 13.0, 2.5, 0.5, 64.0, 3.0, 8.0, 0.02)
        val spaghetti = own("Vollkornspaghetti", "Casa Verde", pasta, pasta.copy(kcal = 354.0, protein = 12.0, carbs = 66.0))
        val tomato = own("Passierte Tomaten", "Casa Verde", Nutrition(32.0, 1.5, 0.2, 0.0, 5.1, 4.2, 1.6, 0.05))
        val lentils = own("Rote Linsen", "Feldgut", Nutrition(338.0, 23.4, 1.6, 0.2, 52.0, 2.0, 11.0, 0.01))
        val cheese = own("Hartkäse gerieben", "Hofgut Birke", Nutrition(402.0, 33.0, 30.0, 19.0, 0.0, 0.0, 0.0, 1.6))
        val bar = own("Proteinriegel Haselnuss", "Hofgut Birke", Nutrition(355.0, 33.0, 12.0, 5.0, 30.0, 4.0, 7.0, 0.4))
        val onion = bls("Speisezwiebel roh")
        val oil = bls("Olivenöl")
        val banana = bls("Banane roh")
        val oats = bls("Haferflocken")
        val skyr = bls("Skyr")
        val recipe = dao.insert(Recipe(name = "Linsen-Bolognese", portions = 4, cookedWeight = 2350.0, createdAt = now))
        listOf(lentils to 250.0, tomato to 500.0, spaghetti to 400.0, onion to 150.0, oil to 20.0, cheese to 60.0).forEach { (p, g) -> dao.insert(RecipeItem(recipeId = recipe, productId = p, amount = g)) }

        suspend fun eat(day: Long, meal: Int, id: Long, g: Double) {
            val p = dao.product(id)!!
            val n = p.nutrition
            dao.insert(DiaryEntry(day = day, meal = meal, productId = id, name = p.name, amount = g, unit = "g", kcal = g / 100 * n.kcal, protein = g / 100 * n.protein, fat = g / 100 * (n.fat ?: 0.0), carbs = g / 100 * (n.carbs ?: 0.0), createdAt = now))
        }
        for (d in 0L..8L) {
            eat(t - d, 0, oats, 60.0)
            eat(t - d, 0, skyr, 200.0)
            eat(t - d, 0, banana, 120.0)
            dao.insert(DiaryEntry(day = t - d, meal = 1, recipeId = recipe, name = "Linsen-Bolognese", amount = 1.0, unit = "Portion", kcal = 713.0, protein = 34.9, fat = 14.0, carbs = 100.0, createdAt = now))
            if (d != 0L) eat(t - d, 3, bar, 45.0)
        }
        listOf(1L to "NO", 2L to "YES", 3L to "NO", 4L to "YES", 5L to "LATER", 6L to "YES", 9L to "YES", 11L to "NO", 13L to "YES", 16L to "YES").forEach { (d, a) ->
            dao.upsert(SportDay(t - d, a))
            if (a == "YES") dao.insert(SportEntry(day = t - d, code = "12020", name = "Joggen, eigenes Tempo", minutes = 35, kcal = 311.0, estimated = true))
        }
    }
}
