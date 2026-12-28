package app.tealspoon

import app.tealspoon.core.Aisle
import app.tealspoon.core.Nutrition
import app.tealspoon.core.Offers
import app.tealspoon.core.Shopping
import app.tealspoon.data.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class DataTest {
    private fun found(body: String) = (OffParser.parse("1", body) as OffResult.Found).product

    @Test fun classicFormat() {
        val p = found("""{"code":"1","status":"success","product":{"product_name":"Skyr","product_name_de":"Skyr Natur","brands":"Hof A, Hof B",
            "quantity":"500 g","serving_quantity":"150","image_front_url":"https://images.openfoodfacts.org/a.jpg",
            "nutriments":{"energy-kcal_100g":63,"proteins_100g":"11","fat_100g":0.2,"carbohydrates_100g":4,"salt_100g":0.13}}}""")
        assertEquals("Skyr Natur", p.name); assertEquals("Hof A", p.brand); assertEquals("g", p.unit)
        assertEquals(63.0, p.kcal!!, 0.0); assertEquals(11.0, p.protein!!, 0.0); assertNull(p.fiber); assertEquals(150.0, p.servingSize!!, 0.0)
    }

    @Test fun newNutritionFormat() {
        val p = found("""{"product":{"product_name":"Milch","quantity":"1 l","nutrition":{"aggregated_set":{"per":"100ml","preparation":"as_sold",
            "nutrients":{"energy-kj":{"value":272,"unit":"kJ"},"proteins":{"value":3.4,"unit":"g"},"fat":{"value_computed":3.5,"unit":"g"}}}}}}""")
        assertEquals(65.0, p.kcal!!, 0.1); assertEquals(3.4, p.protein!!, 0.0); assertEquals(3.5, p.fat!!, 0.0); assertEquals("ml", p.unit)
    }

    @Test fun incompleteAndMissing() {
        assertNull(found("""{"product":{"product_name":"X","nutriments":{"energy-kcal_100g":100}}}""").nutrition)
        assertNull(found("""{"product":{"product_name":"X","nutrition":{"aggregated_set":{"per":"serving","nutrients":{"proteins":{"value":3}}}}}}""").protein)
        assertEquals(OffResult.NotFound, OffParser.parse("1", """{"status":"failure","result":{"id":"product_not_found"}}"""))
        assertEquals(OffResult.Busy, OffParser.parse("1", "<html>"))
    }

    @Test fun blsFileIsCompleteAndSearchable() {
        val file = listOf(File("src/main/assets/bls.tsv"), File("app/src/main/assets/bls.tsv")).first { it.exists() }
        val rows = file.readLines().mapNotNull(Bls::parse)
        val foods = Bls.group(rows)
        assertEquals(file.readLines().size, rows.size)
        assertTrue("${foods.size}", foods.size in 2900..3200)
        assertTrue(rows.all { FoodGroup.of(it.code) != null })
        assertEquals("Codes doppelt", rows.size, rows.map { it.code }.toSet().size)
        assertEquals("Namen doppelt", rows.size, foods.flatMap { it.foods }.map { it.name }.toSet().size)
        fun first(q: String) = Bls.search(foods, q, 5).map { it.name }
        val want = mapOf(
            "banane" to "Banane", "Apfel" to "Apfel", "haferflocken" to "Haferflocken", "Ei" to "Ei", "eier" to "Ei", "reis" to "Reis, weiß", "reis gekocht" to "Reis, weiß", "möhre" to "Karotte (Möhre)", "broccoli" to "Brokkoli", "Tomaten" to "Tomate", "Äpfel" to "Apfel",
            "Kartoffeln" to "Kartoffeln", "kartoffel" to "Kartoffeln", "milch" to "Milch 1,5 % Fett", "vollmilch" to "Milch 3,5 % Fett (Vollmilch)", "hackfleisch" to "Hackfleisch, gemischt", "spaghetti" to "Nudeln", "hähnchen" to "Hähnchenbrustfilet", "speisezwiebel" to "Zwiebel", "döner" to "Döner mit Geflügel",
            "quark" to "Magerquark", "käse" to "Gouda 48 % Fett i. Tr.", "hüttenkäse" to "Körniger Frischkäse, mager (Hüttenkäse)", "peperoni" to "Chilischote, rot", "kichererbsen" to "Kichererbsen", "schnitzel" to "Schweineschnitzel",
        )
        val wrong = want.mapNotNull { (q, n) -> first(q).firstOrNull().let { if (it == n) null else "$q: $it statt $n" } }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
        assertTrue(first("xyzxyz").isEmpty())
    }

    /** Rezepte legt man selbst an. In der Liste stehen nur Zutaten und Fertiges, jedes einmal mit seinen Formen. */
    @Test fun blsHasNoDishes() {
        val file = listOf(File("src/main/assets/bls.tsv"), File("app/src/main/assets/bls.tsv")).first { it.exists() }
        val foods = Bls.group(file.readLines().mapNotNull(Bls::parse))
        for (dish in listOf("Pfannkuchen", "Kartoffelsalat", "Gulasch mit", "Auflauf", "Eintopf", "Lasagne", "Rührei")) assertTrue(dish, foods.none { it.name.startsWith(dish) })
        val rice = foods.first { it.name == "Reis, weiß" }
        assertEquals(listOf("roh", "gekocht"), rice.states)
        assertEquals("Reis, weiß, gekocht", rice.foods[1].name)
        assertTrue(rice.foods[0].nutrition.kcal > 2 * rice.foods[1].nutrition.kcal)
        assertEquals(listOf("roh", "gekocht", "gebraten", "geschmort", "gegrillt"), foods.first { it.name == "Hähnchenbrustfilet" }.states)
        assertEquals("Banane", foods.first { it.name == "Banane" }.first.name)
        assertTrue(foods.all { g -> g.foods.map { it.state }.toSet().size == g.foods.size })
    }

    @Test fun recipeStepsAreOptional() {
        assertTrue(Recipe(name = "Pfannkuchen").stepList.isEmpty())
        assertEquals(listOf("Mehl und Milch verrühren", "Ausbacken"), Recipe(name = "Pfannkuchen", steps = "Mehl und Milch verrühren\n\n  Ausbacken \n").stepList)
        assertEquals("Menge fehlt", Shopping.amount(0.0, "g"))
    }

    /** Ein Backup aus Version 0.1 kennt die neuen Felder nicht und muss trotzdem vollständig ankommen. */
    @Test fun oldBackupStillReads() {
        val d = Json { ignoreUnknownKeys = true }.decodeFromString<BackupData>("""{"format":1,"profile":{"sex":"MALE","birthDay":8000,"heightCm":178.0,"pal":"MIXED"},
            "products":[{"id":1,"source":"OFF","barcode":"4000540000108","name":"Haferflocken","nutrition":{"kcal":372.0,"protein":13.5}},{"id":2,"source":"BLS","blsCode":"F503100","name":"Banane roh","nutrition":{"kcal":95.0,"protein":1.1}}],
            "diary":[{"id":1,"day":20000,"meal":0,"productId":1,"name":"Haferflocken","amount":60.0,"unit":"g","kcal":223.2,"protein":8.1}],"weights":[{"day":20000,"kg":82.5}]}""")
        assertFalse(d.diary.single().planned); assertEquals(3, d.profile!!.checkWeeks); assertFalse(d.profile!!.setupDone)
        assertEquals(Aisle.OTHER, d.products[0].shelf); assertEquals(Aisle.PRODUCE, d.products[1].shelf); assertEquals(82.5, d.weights.single().kg, 0.0)
    }

    @Test fun categoriesBecomeAisles() {
        val p = found("""{"product":{"product_name":"Skyr","categories_tags":["en:dairies","en:fermented-foods","en:skyrs"],"nutriments":{"energy-kcal_100g":63,"proteins_100g":11}}}""")
        assertEquals(Aisle.CHILLED, p.aisle)
        assertNull(found("""{"product":{"product_name":"X","nutriments":{}}}""").aisle)
    }

    /** Bezeichnung und Kategorien aus dem Scan landen in der richtigen Reihenfolge in der Angebotssuche. */
    @Test fun scanGivesOfferHints() {
        val p = found("""{"product":{"product_name":"Nutella","brands":"Ferrero","generic_name_de":"Nuss-Nugat-Creme",
            "categories_tags_de":["Frühstück","Brotaufstriche","Süße Brotaufstriche","en:hazelnut-spreads"],"nutriments":{"energy-kcal_100g":539,"proteins_100g":6.3}}}""")
        assertEquals(listOf("Nuss-Nugat-Creme", "Süße Brotaufstriche", "Brotaufstriche", "Frühstück"), p.hints)
        val saved = Product(source = Source.OFF, name = p.name, brand = p.brand, nutrition = p.nutrition!!, hints = p.hints.joinToString("|"))
        assertEquals(listOf("Nutella", "Nuss-Nougat-Creme", "Ferrero"), Offers.terms(saved.name, saved.brand, saved.hintList).map { it.text })
        assertTrue(found("""{"product":{"product_name":"X","nutriments":{}}}""").hints.isEmpty())
        assertEquals("Alpro", found("""{"product":{"product_name":"Alpro Mandeldrink","brands":"Danone Belux nv, Alpro","nutriments":{}}}""").brand)
    }

    @Test fun planBecomesIngredients() {
        val n = Nutrition(100.0, 5.0)
        val products = listOf(Product(1, Source.OWN, name = "Nudeln", nutrition = n, packaging = "500 g", aisle = "PANTRY"), Product(2, Source.BLS, blsCode = "G560100", name = "Tomate roh", nutrition = n))
        val recipe = RecipeWithItems(Recipe(7, "Pasta", portions = 4, cookedWeight = 2000.0), listOf(RecipeItem(1, 7, 1, 400.0), RecipeItem(2, 7, 2, 800.0)))
        fun entry(amount: Double, unit: String, product: Long? = null, r: Long? = null, name: String = "x") = DiaryEntry(day = 1, meal = 0, productId = product, recipeId = r, name = name, amount = amount, unit = unit, kcal = 0.0, protein = 0.0)
        val list = Shopping.build(ShoppingPlan.needs(listOf(entry(2.0, "Portion", r = 7), entry(500.0, "g", r = 7), entry(50.0, "g", 2), entry(1.0, "Portion", r = 99, name = "Alter Eintopf")), products, listOf(recipe)))
        assertEquals(listOf("Tomate" to 650.0, "Nudeln" to 300.0, "Alter Eintopf" to 1.0), list.map { it.name to it.amount })
        assertEquals("Alter Eintopf, 1 Portion", Shopping.line(list.last()))
    }

    @Test fun csvIsSafe() {
        assertEquals("\"Käse \"\"alt\"\"\"", Backup.csvText("Käse \"alt\""))
        assertEquals("\"'=1+1\"", Backup.csvText("=1+1"))
    }

    /** Fragt die echte Schnittstelle ab. Läuft nur, wenn LIVE_API gesetzt ist. */
    @Test fun liveApi() {
        assumeTrue(System.getenv("LIVE_API") == "1")
        val api = OpenFoodFacts("Tealspoon/0.1 (https://github.com/Koslowsky1337/Tealspoon)")
        runBlocking {
            for (code in listOf("3017620422003", "4000540000108", "4000417025005", "8076800195057", "4025500021474", "4008400202037", "5411188110835", "4001724819004", "4002309008574")) {
                val r = api.product(code)
                println("LIVE $code -> $r")
                (r as? OffResult.Found)?.product?.let { p -> println("LIVE Angebote ${p.name} (${p.brand}) -> ${Offers.terms(p.name, p.brand, p.hints).map { it.text }}") }
                Thread.sleep(4500)
            }
            println("LIVE unbekannt -> ${api.product("2001234567893")}")
            val r = api.product("3017620422003")
            assertTrue("$r", r is OffResult.Found && r.product.nutrition != null)
            val img = (r as OffResult.Found).product.imageUrl
            println("LIVE Bild $img -> ${img?.let { api.image(it)?.size }} Bytes")
            assertNotNull(img)
        }
    }
}
