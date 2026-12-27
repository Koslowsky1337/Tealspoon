package app.tealspoon

import app.tealspoon.core.Nutrition
import app.tealspoon.data.*
import kotlinx.coroutines.runBlocking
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
        val foods = file.readLines().mapNotNull(Bls::parse)
        assertEquals(7140, foods.size)
        assertTrue(foods.all { FoodGroup.of(it.code) != null })
        fun first(q: String) = Bls.search(foods, q, 5).map { it.name }
        assertEquals("Banane roh", first("banane").first())
        assertEquals("Apfel roh", first("Apfel").first())
        assertEquals("Hafer Flocken", first("haferflocken").first())
        assertEquals("Hühnerei roh", first("Ei").first())
        assertEquals("Reis poliert, roh", first("reis").first())
        assertEquals("Karotte/Möhre, roh", first("möhre roh").first())
        assertEquals("Broccoli roh", first("brokkoli").first())
        assertEquals("Tomate roh", first("Tomaten").first())
        assertEquals("Apfel roh", first("Äpfel").first())
        assertTrue(first("Kartoffeln").first().startsWith("Kartoffel "))
        assertTrue(first("xyzxyz").isEmpty())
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
            for (code in listOf("3017620422003", "4000540000108", "4000417025005")) {
                println("LIVE $code -> ${api.product(code)}")
                Thread.sleep(1500)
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
