package app.tealspoon

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import androidx.room.Room
import app.tealspoon.core.Aisle
import app.tealspoon.core.Goal
import app.tealspoon.core.Nutrition
import app.tealspoon.core.Pal
import app.tealspoon.core.Portion
import app.tealspoon.core.RecipeMath
import app.tealspoon.core.Sex
import app.tealspoon.core.Shopping
import app.tealspoon.data.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Beispieldaten und Backup-Vergleich, nur in der Test-App enthalten. */
object Demo {
    /** Eigene Datenbank im Arbeitsspeicher. Die echten Daten bleiben unberührt. */
    suspend fun sandbox(context: Context, test: suspend (Repo) -> String): String {
        val db = Room.inMemoryDatabaseBuilder(context, AppDb::class.java).build()
        try {
            return test(Repo(context, db, OpenFoodFacts("Tealspoon/${BuildConfig.VERSION_NAME} (https://github.com/Koslowsky1337/Tealspoon)"), "images-test"))
        } finally {
            db.close()
            File(context.filesDir, "images-test").deleteRecursively()
        }
    }

    /** Speichert ein Backup, spielt es wieder ein und vergleicht alle Daten samt Bild. */
    suspend fun roundtrip(context: Context): String = sandbox(context) { repo ->
        fill(repo)
        compare(repo, File(context.cacheDir, "roundtrip.zip"))
    }

    /** Schreibt das Tagebuch als Tabelle und prüft Kopfzeile, Umlaute, Dezimalkomma und Zeilenzahl. */
    suspend fun csv(context: Context): String = sandbox(context) { repo ->
        fill(repo)
        val out = ByteArrayOutputStream()
        Backup(repo).writeCsv(out, MEALS)
        val lines = out.toByteArray().decodeToString().trimEnd().split("\r\n")
        when {
            !lines.first().startsWith("\uFEFFDatum;Mahlzeit;Name") -> "Kopfzeile falsch"
            lines.size != repo.dao.allDiary().size + 1 -> "${lines.size} Zeilen statt ${repo.dao.allDiary().size + 1}"
            lines.none { ";Frühstück;" in it && Regex(";\\d+,\\d;").containsMatchIn(it) } -> "Umlaute oder Dezimalkomma falsch"
            lines.drop(1).any { it.count { c -> c == ';' } != 9 } -> "Spalten verrutscht"
            else -> "ok"
        }
    }

    /**
     * Der ganze Ablauf der Quartalsprüfung mit einem echten Produkt aus dem Internet:
     * veraltete Werte vor 91 Tagen, Änderung erkennen, alte Werte behalten, übernehmen, danach Ruhe.
     */
    suspend fun quarter(context: Context): String = sandbox(context) { repo ->
        val saved = repo.scan("4000540000108") as? ScanResult.Saved ?: return@sandbox "Produkt nicht geladen"
        suspend fun now() = repo.dao.product(saved.productId)!!
        val fresh = now()
        val past = System.currentTimeMillis() - 91 * DAY_MS
        val old = fresh.nutrition.copy(kcal = fresh.nutrition.kcal - 20, protein = fresh.nutrition.protein - 2)
        repo.dao.update(fresh.copy(nutrition = old, baseline = Json.encodeToString(old), checkedAt = past))

        val first = repo.checkProducts(pause = {})
        if (first.checked != 1) return@sandbox "fälliges Produkt nicht gefunden"
        if (first.failed > 0) return@sandbox "keine Antwort aus dem Internet"
        if (first.changed != 1 || now().pending == null) return@sandbox "Änderung nicht erkannt"
        if (now().nutrition != old) return@sandbox "alte Werte ohne Rückfrage ersetzt"
        repo.resolvePending(now(), take = true)
        if (now().nutrition != fresh.nutrition || now().pending != null) return@sandbox "neue Werte nicht übernommen"
        if (repo.checkProducts(pause = {}).checked != 0) return@sandbox "zu früh erneut geprüft"
        repo.dao.update(now().copy(checkedAt = past))
        if (repo.checkProducts(pause = {}).changed != 0) return@sandbox "unveränderte Werte gemeldet"
        "ok"
    }

    /** Zerlegt den Plan in Zutaten, zählt zusammen und sortiert nach Abteilung. */
    suspend fun shopping(context: Context): String = sandbox(context) { repo ->
        fill(repo)
        val planned = repo.dao.allDiary().filter { it.planned }
        val text = Shopping.text("Einkaufsliste", Shopping.build(ShoppingPlan.needs(planned, repo.dao.allProducts(), repo.dao.recipes().first())))
        when {
            planned.isEmpty() -> "kein Plan"
            "Banane, 360 g" !in text -> "Mengen falsch: ${text.take(120)}"
            "Vollkornspaghetti, 300 g (1 Packung)" !in text -> "Rezept nicht zerlegt"
            text.indexOf("Obst und Gemüse") > text.indexOf("Vorratsregal") -> "Reihenfolge falsch"
            else -> "ok"
        }
    }

    /** Legt eine Datenbank im Stand von Version 0.1 an und öffnet sie mit der heutigen App. */
    suspend fun update(context: Context): String {
        val name = "update-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            VERSION_1.forEach(old::execSQL)
            old.execSQL("INSERT INTO product (id, source, barcode, name, brand, packaging, unit, edited, checkedAt, createdAt, archived, kcal, protein) VALUES (1, 'OFF', '4000540000108', 'Haferflocken', 'Kölln', '500 g', 'g', 0, 5, 5, 0, 372, 13.5)")
            old.execSQL("INSERT INTO diary (id, day, meal, productId, name, amount, unit, kcal, protein, fat, carbs, createdAt) VALUES (1, 20000, 0, 1, 'Haferflocken', 60, 'g', 223.2, 8.1, 4, 35, 5)")
            old.execSQL("INSERT INTO profile (id, sex, birthDay, heightCm, pal, goal, addSport) VALUES (1, 'MALE', 8000, 178, 'MIXED', 'LOSE_SLOW', 1)")
            old.execSQL("INSERT INTO weight (day, kg) VALUES (20000, 82.5)")
            old.version = 1
        }
        val db = AppDb.open(context, name)
        return try {
            val dao = db.dao()
            val p = dao.profileNow()
            when {
                dao.allDiary().singleOrNull()?.let { it.name == "Haferflocken" && !it.planned && it.kcal == 223.2 } != true -> "Tagebuch fehlt"
                dao.allProducts().singleOrNull()?.barcode != "4000540000108" -> "Produkt fehlt"
                p?.heightCm != 178.0 || p.checkWeeks != 3 -> "Angaben fehlen"
                dao.allWeights().singleOrNull()?.kg != 82.5 -> "Gewicht fehlt"
                else -> "ok"
            }
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    private val VERSION_1 = listOf(
        "CREATE TABLE `product` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `source` TEXT NOT NULL, `barcode` TEXT, `blsCode` TEXT, `name` TEXT NOT NULL, `brand` TEXT NOT NULL, `packaging` TEXT NOT NULL, `unit` TEXT NOT NULL, `servingSize` REAL, `imageUrl` TEXT, `imageFile` TEXT, `edited` INTEGER NOT NULL, `baseline` TEXT, `pending` TEXT, `checkedAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `archived` INTEGER NOT NULL, `kcal` REAL NOT NULL, `protein` REAL NOT NULL, `fat` REAL, `satFat` REAL, `carbs` REAL, `sugar` REAL, `fiber` REAL, `salt` REAL)",
        "CREATE UNIQUE INDEX `index_product_barcode` ON `product` (`barcode`)",
        "CREATE TABLE `recipe` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `portions` INTEGER NOT NULL, `cookedWeight` REAL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE `recipe_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `recipeId` INTEGER NOT NULL, `productId` INTEGER NOT NULL, `amount` REAL NOT NULL)",
        "CREATE INDEX `index_recipe_item_recipeId` ON `recipe_item` (`recipeId`)",
        "CREATE INDEX `index_recipe_item_productId` ON `recipe_item` (`productId`)",
        "CREATE TABLE `diary` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `day` INTEGER NOT NULL, `meal` INTEGER NOT NULL, `productId` INTEGER, `recipeId` INTEGER, `name` TEXT NOT NULL, `amount` REAL NOT NULL, `unit` TEXT NOT NULL, `kcal` REAL NOT NULL, `protein` REAL NOT NULL, `fat` REAL NOT NULL, `carbs` REAL NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE INDEX `index_diary_day` ON `diary` (`day`)",
        "CREATE TABLE `weight` (`day` INTEGER NOT NULL, `kg` REAL NOT NULL, PRIMARY KEY(`day`))",
        "CREATE TABLE `sport_day` (`day` INTEGER NOT NULL, `answer` TEXT NOT NULL, PRIMARY KEY(`day`))",
        "CREATE TABLE `sport_entry` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `day` INTEGER NOT NULL, `code` TEXT NOT NULL, `name` TEXT NOT NULL, `minutes` INTEGER NOT NULL, `kcal` REAL NOT NULL, `estimated` INTEGER NOT NULL)",
        "CREATE INDEX `index_sport_entry_day` ON `sport_entry` (`day`)",
        "CREATE TABLE `profile` (`id` INTEGER NOT NULL, `sex` TEXT, `birthDay` INTEGER, `heightCm` REAL, `bodyFat` REAL, `pal` TEXT NOT NULL, `goal` TEXT NOT NULL, `targetKg` REAL, `proteinFactor` REAL, `addSport` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE `unlocked` (`id` TEXT NOT NULL, `at` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE `counter` (`name` TEXT NOT NULL, `value` INTEGER NOT NULL, PRIMARY KEY(`name`))",
    )

    private suspend fun compare(repo: Repo, file: File): String {
        val dao = repo.dao
        val product = dao.allProducts().first()
        repo.setImage(product.id, Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888))
        suspend fun all() = listOf(dao.profileNow(), dao.allProducts(), dao.allRecipes(), dao.allItems(), dao.allDiary(), dao.allWeights(), dao.allSportDays(), dao.allSportEntries())
        val before = all()
        Backup(repo).write(file.outputStream())
        dao.upsert(Profile(heightCm = 150.0))
        dao.allDiary().forEach { dao.delete(it) }
        repo.imageDir.listFiles()?.forEach { it.delete() }
        if (Backup(repo).read("kein Backup".byteInputStream())) return "fehler: fremde Datei angenommen"
        if (dao.allProducts().isEmpty()) return "fehler: fremde Datei hat Daten gelöscht"
        // Ein Backup, das beim Einfügen scheitert, darf nichts löschen: Bis 0.5.23 waren die Daten dann weg.
        val broken = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { it.putNextEntry(ZipEntry("data.json")); it.write(Json.encodeToString(BackupData(products = listOf(product, product))).toByteArray()); it.closeEntry() }
        }
        val rows = dao.allProducts()
        if (runCatching { Backup(repo).read(broken.toByteArray().inputStream()) }.getOrDefault(false)) return "fehler: kaputtes Backup angenommen"
        if (dao.allProducts() != rows || dao.allRecipes().isEmpty()) return "fehler: kaputtes Backup hat Daten gelöscht"
        if (!Backup(repo).read(file.inputStream())) return "fehler: Backup nicht gelesen"
        if (all() != before) return "fehler: Daten weichen ab"
        val image = dao.product(product.id)?.imageFile ?: return "fehler: Bildname fehlt"
        return if (File(repo.imageDir, image).length() > 0) "ok" else "fehler: Bild fehlt"
    }

    suspend fun fill(repo: Repo) {
        val dao = repo.dao
        val t = today()
        val now = System.currentTimeMillis()
        dao.upsert(Profile(sex = Sex.MALE, birthDay = LocalDate.now().minusYears(34).minusDays(40).toEpochDay(), heightCm = 178.0, bodyFat = 20.0, pal = Pal.MIXED, goal = Goal.LOSE_SLOW, targetKg = 78.0, setupDone = true, confirmedAt = t))
        listOf(84.6, 84.3, 84.4, 83.9, 83.6, 83.7, 83.2, 82.9, 83.0, 82.6, 82.3, 82.0).forEachIndexed { i, kg -> dao.upsert(WeightEntry(t - (11 - i) * 7L, kg)) }

        suspend fun own(name: String, brand: String, n: Nutrition, pack: String, aisle: Aisle, pending: Nutrition? = null) = dao.insert(
            Product(source = Source.OFF, name = name, brand = brand, packaging = pack, aisle = aisle.name, nutrition = n, checkedAt = now, createdAt = now, baseline = Json.encodeToString(n), pending = pending?.let { Json.encodeToString(it) }),
        )
        suspend fun bls(q: String) = repo.productFromBls(repo.bls.search(q).first().first)
        val pasta = Nutrition(350.0, 13.0, 2.5, 0.5, 64.0, 3.0, 8.0, 0.02)
        val spaghetti = own("Vollkornspaghetti", "Casa Verde", pasta, "500 g", Aisle.PANTRY, pasta.copy(kcal = 354.0, protein = 12.0, carbs = 66.0))
        val tomato = own("Passierte Tomaten", "Casa Verde", Nutrition(32.0, 1.5, 0.2, 0.0, 5.1, 4.2, 1.6, 0.05), "500 g", Aisle.PANTRY)
        val lentils = own("Rote Linsen", "Feldgut", Nutrition(338.0, 23.4, 1.6, 0.2, 52.0, 2.0, 11.0, 0.01), "500 g", Aisle.PANTRY)
        val cheese = own("Hartkäse gerieben", "Hofgut Birke", Nutrition(402.0, 33.0, 30.0, 19.0, 0.0, 0.0, 0.0, 1.6), "150 g", Aisle.CHILLED)
        val bar = own("Proteinriegel Haselnuss", "Hofgut Birke", Nutrition(355.0, 33.0, 12.0, 5.0, 30.0, 4.0, 7.0, 0.4), "45 g", Aisle.SNACKS)
        val onion = bls("Zwiebel")
        val oil = bls("Olivenöl")
        val banana = bls("Banane")
        val oats = bls("Haferflocken")
        val skyr = bls("Skyr")
        val recipe = dao.insert(Recipe(name = "Linsen-Bolognese", portions = 4, cookedWeight = 2350.0, createdAt = now, steps = "Zwiebel würfeln und im Öl glasig braten.\nLinsen und passierte Tomaten dazugeben, 15 Minuten köcheln lassen.\nSpaghetti kochen und mit dem Käse servieren."))
        listOf(lentils to 250.0, tomato to 500.0, spaghetti to 400.0, onion to 150.0, oil to 20.0, cheese to 60.0).forEach { (p, g) -> dao.insert(RecipeItem(recipeId = recipe, productId = p, amount = g)) }

        suspend fun eat(day: Long, meal: Int, id: Long, g: Double, planned: Boolean = false) {
            val p = dao.product(id)!!
            val n = p.nutrition
            fun of(v: Double?) = v?.let { g / 100 * it }
            dao.insert(DiaryEntry(day = day, meal = meal, productId = id, name = p.name, amount = g, unit = "g", kcal = g / 100 * n.kcal, protein = g / 100 * n.protein, fat = g / 100 * (n.fat ?: 0.0), carbs = g / 100 * (n.carbs ?: 0.0), createdAt = now, planned = planned, satFat = of(n.satFat), sugar = of(n.sugar), fiber = of(n.fiber), salt = of(n.salt)))
        }
        val portion = RecipeMath.perPortion(dao.allItems().filter { it.recipeId == recipe }.map { Portion(it.amount, dao.product(it.productId)!!.nutrition) }, 4)
        suspend fun cooked(day: Long, meal: Int, planned: Boolean) = dao.insert(
            DiaryEntry(
                day = day, meal = meal, recipeId = recipe, name = "Linsen-Bolognese", amount = 1.0, unit = "Portion", kcal = portion.kcal, protein = portion.protein, fat = portion.fat, carbs = portion.carbs,
                createdAt = now, planned = planned, satFat = portion.satFat, sugar = portion.sugar, fiber = portion.fiber, salt = portion.salt,
            ),
        )
        for (d in 0L..8L) {
            eat(t - d, 0, oats, 60.0)
            eat(t - d, 0, skyr, 200.0)
            eat(t - d, 0, banana, 120.0)
            cooked(t - d, 1, false)
            eat(t - d, 3, bar, 45.0, planned = d == 0L)
        }
        for (d in 1L..3L) {
            eat(t + d, 0, oats, 60.0, true)
            eat(t + d, 0, skyr, 200.0, true)
            eat(t + d, 0, banana, 120.0, true)
            cooked(t + d, 2, true)
        }
        listOf(1L to "NO", 2L to "YES", 3L to "NO", 4L to "YES", 5L to "LATER", 6L to "YES", 9L to "YES", 11L to "NO", 13L to "YES", 16L to "YES").forEach { (d, a) ->
            dao.upsert(SportDay(t - d, a))
            if (a == "YES") dao.insert(SportEntry(day = t - d, code = "12020", name = "Joggen, eigenes Tempo", minutes = 35, kcal = 311.0, estimated = true))
        }
    }
}
