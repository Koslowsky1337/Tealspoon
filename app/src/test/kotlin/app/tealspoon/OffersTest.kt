package app.tealspoon

import app.tealspoon.core.Offers
import org.junit.Assert.*
import org.junit.Test

class OffersTest {
    private fun kind(name: String, brand: String = "", vararg hints: String) = Offers.terms(name, brand, hints.toList()).firstOrNull { it.scope == Offers.Scope.KIND }?.text
    private fun all(name: String, brand: String = "", vararg hints: String) = Offers.terms(name, brand, hints.toList()).map { it.text }

    /** Namen, wie sie auf Packungen und bei Open Food Facts stehen. Rechts das Wort, unter dem es im Prospekt steht. */
    @Test fun packagedProducts() {
        val cases = """
            Blütenzarte Haferflocken=Haferflocken
            Echte Kernige - Haferflocken aus vollem Korn=Haferflocken
            Skyr Natur=Skyr
            High Protein Pudding Schokolade=Pudding
            Bio Weidemilch 3,8 %=Milch
            H-Milch 1,5% Fett=Milch
            Frische Vollmilch=Milch
            Körniger Frischkäse leicht=Körniger Frischkäse
            Hüttenkäse=Körniger Frischkäse
            Erdbeerjoghurt=Joghurt
            Joghurt mild Erdbeere=Joghurt
            Joghurt nach griechischer Art=Joghurt
            Speisequark Magerstufe=Quark
            Vollmilch Schokolade=Schokolade
            Tafelschokolade Haselnuss=Schokolade
            Spaghetti No. 5=Spaghetti
            Vollkorn Penne Rigate=Penne
            Pizza Salami=Pizza
            Ristorante Pizza Mozzarella=Pizza
            Steinofenpizza Spinat=Pizza
            Thunfisch Filets in Olivenöl=Thunfisch
            Rinderhackfleisch=Hackfleisch
            Hähnchenbrustfilet Aufschnitt=Hähnchenbrust
            Hähnchen-Innenfilets=Hähnchenbrust
            Tomaten Ketchup=Ketchup
            Passierte Tomaten=Passierte Tomaten
            Kartoffelchips ungarisch=Chips
            Chipsfrisch ungarisch=Chipsfrisch
            Gebackene Bohnen=Bohnen
            Limburger=Limburger
            Schnittlauch=Schnittlauch
            Walnusseis=Eis
            Preiselbeeren=Preiselbeeren
            Basmati Reis=Basmatireis
            Junger Gouda in Scheiben=Gouda
            Gouda jung=Gouda
            Dinkel Vollkornbrot=Brot
            Butter Toast=Toastbrot
            Vollkorn Toast=Toastbrot
            Knäckebrot Roggen=Knäckebrot
            Orangensaft 100 % Direktsaft=Orangensaft
            Apfelschorle=Apfelschorle
            Mineralwasser Medium=Mineralwasser
            Barista Haferdrink=Haferdrink
            Hafer Drink=Haferdrink
            Erdnussbutter crunchy=Erdnussbutter
            Peanut Butter=Erdnussbutter
            Nuss-Nugat-Creme=Nuss-Nougat-Creme
            Schoko Müsli=Müsli
            Knusper Müsli Honig=Müsli
            Proteinriegel Cookie Dough=Proteinriegel
            Protein Bar Chocolate=Proteinriegel
            Butterkeks=Kekse
            Milchreis Klassik=Milchreis
            Kichererbsen=Kichererbsen
            Kidney Bohnen=Kidneybohnen
            Rote Linsen=Linsen
            Natives Olivenöl extra=Olivenöl
            Rapsöl=Rapsöl
            Freilandeier Größe M=Eier
            10 frische Eier aus Bodenhaltung=Eier
            Mandeln naturbelassen=Mandeln
            Honig-Senf-Dressing=Dressing
            Räuchertofu=Tofu
            Fischstäbchen=Fischstäbchen
            Alaska-Seelachsfilet=Seelachs
            Räucherlachs=Lachs
            Wiener Würstchen=Wiener Würstchen
            Delikatess Leberwurst=Leberwurst
            Rahmspinat=Rahmspinat
            Vanille Eis=Eis
            Kräutertee=Tee
            Weizenmehl Type 405=Mehl
            Fettarmer Joghurt 1,5 %=Joghurt
            Buttermilch=Buttermilch
            Erdbeer Konfitüre extra=Marmelade
        """.trimIndent().lines().map { it.substringBefore('=') to it.substringAfter('=').ifEmpty { null } }
        val wrong = cases.mapNotNull { (n, want) -> kind(n).let { if (it == want) null else "$n: $it statt $want" } }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }

    /** Namen aus dem Bundeslebensmittelschlüssel: das Lebensmittel steht vorn, die Zubereitung dahinter. */
    @Test fun blsNames() {
        val cases = mapOf(
            "Banane roh" to "Bananen", "Tomate roh" to "Tomaten", "Hafer Flocken" to "Haferflocken", "Schwein Hackfleisch, roh" to "Hackfleisch", "Hähnchen Brust, ohne Haut, roh" to "Hähnchenbrust",
            "Hühnerei roh" to "Eier", "Linse rot reif" to "Linsen", "Karotte/Möhre, roh" to "Möhren", "Reis poliert, roh" to "Reis", "Apfel roh" to "Äpfel", "Kartoffel ohne Schale, roh" to "Kartoffeln",
            "Heilbutt/Weißer Heilbutt, roh" to "Heilbutt", "Salami (Schweinefleisch, Rindfleisch)" to "Salami", "Steinpilz roh" to "Pilze", "Broccoli roh" to "Brokkoli", "Gemüsepaprika rot, roh" to "Paprika", "Gouda 48 % Fett i. Tr." to "Gouda", "Mandel süß" to "Mandeln", "Skyr, Frischkäse < 10 % Fett i. Tr." to "Skyr", "Milch fettarm, frisch, 1,5 % Fett, pasteurisiert" to "Milch",
        )
        val wrong = cases.mapNotNull { (n, want) -> kind(n).let { if (it == want) null else "$n: $it statt $want" } }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }

    /** Sagt der Name nichts, helfen Bezeichnung und Kategorien aus dem Scan. */
    @Test fun hintsFillTheGap() {
        assertEquals(listOf("Nutella", "Nuss-Nougat-Creme", "Ferrero"), all("Nutella", "Ferrero", "Nuss-Nugat-Creme", "Süße Brotaufstriche", "Frühstück"))
        assertEquals(listOf("Nutella", "Nuss-Nougat-Creme"), all("Nutella", "Nutella", "Nuss-Nougat-Creme"))
        assertEquals(listOf("Mandeldrink", "Danone Mandeldrink", "Danone"), all("Alpro Mandeldrink, Original 1L", "Danone Belux nv", "Mandelmilch"))
        assertEquals("Segafredo", all("Espresso", "Segafredo").last())
        assertEquals("Joghurt", kind("Activia Erdbeere", "Danone", "Fruchtjoghurts", "Milchprodukte"))
        assertEquals(listOf("Schokolade", "Ritter Sport Schokolade", "Ritter Sport"), all("Ritter Sport Marzipan", "Ritter Sport", "Schokoladen mit Marzipan", "Süßigkeiten"))
        assertEquals(listOf("Chipsfrisch", "Chips", "funny-frisch"), all("Chipsfrisch ungarisch", "funny-frisch", "Kartoffelchips", "Salzige Snacks"))
        assertEquals("Bananen", kind("Bananen", "Chiquita", "Früchte", "Pflanzliche Lebensmittel"))
    }

    @Test fun brandWiderAndOwn() {
        assertEquals(listOf("Haferflocken", "Kölln Haferflocken", "Kölln"), all("Blütenzarte Haferflocken", "Kölln, Peter Kölln"))
        assertEquals(listOf("Spaghetti", "Nudeln", "Barilla"), all("Spaghetti No. 5", "Barilla"))
        assertEquals(listOf("Bananen"), all("Banane roh"))
        val own = Offers.terms("Blütenzarte Haferflocken", "Kölln", own = "Kölln Flocken")
        assertEquals("Kölln Flocken", own.first().text); assertEquals(Offers.Scope.OWN, own.first().scope)
        assertEquals("dein Begriff", own.first().hint)
        assertEquals("Milch", all("Milch", "Milch").single())
    }

    /** Egal wie seltsam der Name ist: Es gibt immer einen Begriff, nie einen leeren und nie mehr als vier. */
    @Test fun neverEmpty() {
        for (n in listOf("Duplo", "XYZ", "Crunchips Paprika", "100% Whey", "Dr. Oetker Vitalis", "ja!", "Käse & Schinken", "Maggi 5 Minuten Terrine", "7 Days", "Topinambur roh")) {
            val t = Offers.terms(n, "")
            assertTrue("$n: $t", t.size in 1..4 && t.all { it.text.isNotBlank() })
        }
    }

    @Test fun addressIsSafe() {
        assertEquals("https://www.marktguru.de/search/K%C3%B6lln%20Haferflocken", Offers.url("Kölln Haferflocken"))
        assertEquals("https://www.marktguru.de/search/a%20b%3Fc%23d%26e", Offers.url("a/b?c#d&e"))
    }
}
