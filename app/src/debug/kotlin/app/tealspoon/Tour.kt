package app.tealspoon

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import androidx.core.app.NotificationManagerCompat
import app.tealspoon.core.Achievements
import app.tealspoon.core.Goal
import app.tealspoon.core.Offers
import app.tealspoon.core.Pal
import app.tealspoon.core.RecipeMath
import app.tealspoon.core.Science
import app.tealspoon.core.Sex
import app.tealspoon.data.AutoBackup
import app.tealspoon.data.DiaryEntry
import app.tealspoon.data.Open
import app.tealspoon.data.Source
import app.tealspoon.data.SportAnswer
import app.tealspoon.data.Update
import app.tealspoon.data.Updates
import app.tealspoon.ui.Guide
import app.tealspoon.ui.Help
import app.tealspoon.ui.WEEKDAYS
import app.tealspoon.ui.fmt
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Der Rundgang: bedient jeden Bereich einmal und vergleicht mit dem, was danach in der Datenbank steht. */
object Tour {
    suspend fun run(context: Context, check: suspend (String, suspend () -> String) -> Unit) {
        open(context, null, check) { a -> steps(a, Robot(a), check) }
        LOOKS.forEach { look -> open(context, look, check) { a -> check(look.name) { Looks.walk(a, Robot(a)) } } }
    }

    /** Nachgestellte Bildschirme: ein kleines Handy, und die größte Schrift, die Android anbietet. */
    private val LOOKS = listOf(Look("Kleiner Bildschirm", 320, 1.3f), Look("Sehr große Schrift", 360, 2f))

    private suspend fun open(context: Context, look: Look?, check: suspend (String, suspend () -> String) -> Unit, block: suspend (TourActivity) -> Unit) {
        val ready = CompletableDeferred<TourActivity>()
        TourActivity.ready = ready
        TourActivity.look = look
        withContext(Dispatchers.Main) { context.startActivity(Intent(context, TourActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        val a = runCatching { withTimeout(15_000) { ready.await() } }.getOrNull() ?: return check(look?.name ?: "App bedienen") { "Testfenster öffnet sich nicht" }
        try {
            block(a)
        } finally {
            withContext(Dispatchers.Main) { a.finish() }
            repeat(50) { if (!a.isDestroyed) delay(100) }
        }
    }

    private suspend fun steps(a: TourActivity, r: Robot, check: suspend (String, suspend () -> String) -> Unit) {
        val vm = a.vm
        val dao = a.repo.dao
        val t = today()
        val camera = a.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val notes = NotificationManagerCompat.from(a).areNotificationsEnabled()
        var skipped = ""

        /** Ein Schritt läuft im Hauptfaden wie echte Eingaben. Danach geht es immer von der Startseite weiter. */
        suspend fun step(name: String, block: suspend () -> Unit) = check("App: $name") {
            withContext(Dispatchers.Main) {
                val start = System.currentTimeMillis()
                skipped = ""
                try {
                    withTimeout(90_000) { block() }
                    "ok ${(System.currentTimeMillis() - start) / 100 / 10.0} s$skipped"
                } finally {
                    a.shelf.offline = false; a.shelf.busy = false; a.answer = null
                    if (r.holding) r.cancelSwipe()
                    repeat(6) { if (!vm.setup.value && vm.guide.value == null && !r.atHome()) r.back() }
                    if (vm.guide.value == null) vm.showToday()
                    delay(200)
                }
            }
        }

        step("Einrichtung") {
            r.see("Willkommen bei Tealspoon")
            r.tap("Einrichten"); r.tap("Weiblich"); r.cursor("Tag"); r.tap("Zurück"); r.tap("Männlich")
            r.cursor("Tag"); r.keys("1451990"); r.see("05"); r.see("1990"); r.enter()
            r.cursor("Größe"); r.keys("178"); r.enter(); r.cursor("Gewicht"); r.keys("82"); r.enter()
            r.tap("Sitzen, stehen und gehen"); r.tap("Weiß ich nicht"); r.tap("Langsam abnehmen")
            val plan = vm.body.value.planFor(t) ?: throw RobotError("kein Tagesziel berechnet")
            val expected = (10 * 82.0 + 6.25 * 178 - 5 * vm.body.value.ageOn(t)!! + 5) * 1.6 - 300
            if (abs(plan.target - expected) > .01) throw RobotError("Tagesziel ${plan.target} statt $expected")
            r.see("${fmt(expected)} kcal")
            r.tap("Los geht's"); r.see("Kleiner Rundgang")
        }
        if (vm.setup.value) withContext(Dispatchers.Main) { vm.finishSetup(); delay(500) }
        step("Rundgang") {
            val steps = Guide.steps(true)
            r.see("Kleiner Rundgang"); r.tap("Rundgang starten")
            steps.drop(1).forEachIndexed { i, x ->
                try {
                    r.see(x.title); r.see(x.text); r.framed()
                    if (x.title == "Scannen") { r.tap("Zurück"); r.see("Schnelleintrag"); r.framed(); r.tap("Weiter"); r.see(x.title); r.framed() }
                } catch (e: RobotError) { throw RobotError("${x.title}: ${e.message}") }
                r.tap(if (i == steps.size - 2) "Fertig" else "Weiter")
            }
            r.see("kcal übrig"); if (vm.guide.value != null || a.repo.prefs.guide != 0L) throw RobotError("Rundgang nicht beendet")
            r.tap("Hilfe"); r.tap("Rundgang starten"); r.see("Kleiner Rundgang"); r.tap("Rundgang starten"); r.see("Dein Tag"); r.tap("Überspringen"); r.see("kcal übrig")
        }
        if (vm.guide.value != null) withContext(Dispatchers.Main) { vm.endGuide(); delay(300) }
        step("Alles noch leer") {
            r.see("${fmt(0.0)} gegessen"); r.tap("Produkte"); r.see("Noch nichts im Vorrat"); r.tap("Rezepte"); r.see("Noch kein Rezept"); r.tap("Heute")
            r.tap("Woche"); r.see("Noch keine Einträge in diesem Zeitraum"); r.see("Daraus macht die App eine Einkaufsliste"); r.tap("Monat"); r.see("0 von"); r.tap("Erfolge"); r.see("von ${Achievements.all.size}")
        }
        withContext(Dispatchers.Default) { Demo.fill(a.repo) }
        delay(800)

        step("Lebensmittel suchen und eintragen") {
            r.tap("Snacks"); r.write("Apfel, Reis, Skyr", "tomaten"); r.tap("Tomate"); r.tap("gekocht"); r.tap("roh"); r.tap("150 g"); r.tap("Eintragen")
            r.until("Eintrag fehlt oder falsch") { dao.allDiary().any { it.day == t && it.name == "Tomate, roh" && it.amount == 150.0 && !it.planned && it.kcal in 20.0..45.0 } }
            r.see("Tomate, roh")
        }
        step("Eintrag ändern und löschen") {
            r.tap("Tomate, roh"); r.write("Menge", "300"); r.tap("Änderung speichern")
            r.until("Menge nicht geändert") { dao.allDiary().any { it.name == "Tomate, roh" && it.amount == 300.0 } }
            r.tap("Tomate, roh"); r.tap("Eintrag löschen")
            r.until("Eintrag nicht gelöscht") { dao.allDiary().none { it.name == "Tomate, roh" } }
        }
        step("Schnelleintrag") {
            suspend fun entry(name: String) = dao.allDiary().filter { it.name == name }
            r.tap("Mittagessen"); r.tap("Schnelleintrag"); r.locked("Eintragen"); r.write("Name", "Döner"); r.write("Kalorien", "20000"); r.see("Zu hoch"); r.locked("Eintragen")
            r.write("Kalorien", "650"); r.write("Eiweiß", "32"); r.tap("Eintragen")
            r.until("Eintrag fehlt oder falsch") { entry("Döner").singleOrNull()?.let { it.quick && it.kcal == 650.0 && it.protein == 32.0 && it.meal == 1 && !it.planned } == true }
            r.tap("Döner"); r.see("Eintrag ändern"); r.write("Kalorien", "700"); r.tap("Änderung speichern"); r.until("nicht geändert") { entry("Döner").single().kcal == 700.0 }
            // Gesucht und nicht gefunden: der Name ist schon ausgefüllt.
            r.tap("Mittagessen"); r.write("Apfel, Reis, Skyr", "Kantine Tagesgericht"); r.tap("Schnelleintrag"); r.write("Kalorien", "550"); r.tap("Eintragen")
            r.until("Name nicht übernommen") { entry("Kantine Tagesgericht").singleOrNull()?.protein == 0.0 }
            // Geplantes aus dem Schnelleintrag kauft man nicht ein.
            r.tap("Nächster Tag"); r.tap("Mittagessen"); r.tap("Schnelleintrag"); r.write("Name", "Betriebsfeier"); r.write("Kalorien", "900"); r.tap("Einplanen")
            r.until("nicht geplant") { entry("Betriebsfeier").singleOrNull()?.planned == true }
            r.tap("Einkaufsliste"); r.see("Obst und Gemüse"); r.gone("Betriebsfeier")
        }
        step("Oft gegessen steht vorn") {
            val id = a.repo.productFromBls(a.repo.bls.search("Birne").first().first)
            val pear = dao.product(id)!!
            listOf(1L to 180.0, 2L to 120.0, 3L to 150.0).forEach { (d, g) -> dao.insert(DiaryEntry(day = t - d, meal = 0, productId = id, name = pear.name, amount = g, unit = "g", kcal = pear.nutrition.kcal * g / 100, protein = 0.0)) }
            r.tap("Frühstück"); r.see("Oft gegessen"); r.see("Mit der letzten Menge"); r.see("180 g"); r.tap(pear.name, part = true); r.see("${fmt(pear.nutrition.kcal * 1.8)} kcal"); r.tap("Eintragen")
            r.until("letzte Menge nicht übernommen") { dao.allDiary().any { it.day == t && it.productId == id && it.amount == 180.0 } }
            // Auch auf der Produktseite ist die letzte Menge der Vorschlag.
            r.tap("Produkte"); r.write("Name oder Marke", "birne"); r.tap(pear.name, part = true); r.tap("Eintragen"); r.see("${fmt(pear.nutrition.kcal * 1.8)} kcal"); r.tap("Tabelle schließen")
            // Und den Döner von vorhin gibt es mit einem Tipp noch einmal.
            dao.insert(dao.allDiary().first { it.name == "Döner" }.copy(id = 0, day = t - 4))
            repeat(4) { if (!r.atHome()) r.back() }
            r.tap("Mittagessen"); r.tap("Döner"); r.see("Schnelleintrag"); r.tap("Eintragen")
            r.until("Schnelleintrag nicht wiederholt") { dao.allDiary().count { it.day == t && it.name == "Döner" && it.kcal == 700.0 } == 2 }
            dao.allDiary().filter { it.productId == id || it.quick }.forEach { dao.delete(it) }
        }
        step("Produkt selbst anlegen") {
            r.tap("Produkte"); r.tap("Produkt ohne Barcode hinzufügen"); r.tap("Selbst anlegen")
            r.write("Name", "Testkuchen"); r.write("Brennwert", "350"); r.write("Eiweiß", "6"); r.write("Fett", "15"); r.write("Kohlenhydrate", "48"); r.tap("Speichern")
            r.see("Nährwerte")
            r.until("Produkt fehlt") { dao.allProducts().any { it.name == "Testkuchen" && it.nutrition.kcal == 350.0 } }
            r.tap("Produkt löschen"); r.tap("Löschen")
            r.until("Produkt nicht gelöscht") { dao.allProducts().none { it.name == "Testkuchen" } }
        }
        /** Tippt einen Barcode auf der Scanseite ein. Die Kamera liefert dieselbe Zahl. */
        suspend fun scan(code: String) { r.tap("Produkt scannen"); r.write("Barcode", code); r.tap("Suchen") }
        suspend fun stored(code: String) = dao.productByBarcode(code)
        a.shelf.stock[Shelf.MILK] = Shelf.item(Shelf.MILK, "Testmilch", "1 l", 47.0, 3.4, "ml", 200.0)
        a.shelf.stock[Shelf.COOKIES] = Shelf.item(Shelf.COOKIES, "Testkekse", "200 g", 480.0, null)
        a.shelf.stock[Shelf.COOKIES_2] = Shelf.item(Shelf.COOKIES_2, "Haferkekse", "6 x 25 g", 440.0, null)
        a.shelf.stock[Shelf.JAM] = Shelf.item(Shelf.JAM, "Testmarmelade", "340 g", 240.0, .4)
        val noCamera = ", übersprungen: Kamera ist nicht erlaubt"

        step("Produkt scannen") {
            if (!camera) { skipped = noCamera; return@step }
            r.tap("Produkt scannen"); r.write("Barcode", "2000000000113"); r.see("Zahl stimmt nicht"); r.locked("Suchen")
            r.write("Barcode", Shelf.MILK); r.tap("Suchen"); r.see("Nährwerte"); r.see("Testmilch")
            stored(Shelf.MILK).let { if (it?.unit != "ml" || it.servingSize != 200.0 || it.packaging != "1 l") throw RobotError("falsch gespeichert: $it") }
            r.back(); scan(Shelf.MILK); r.see("Nährwerte")
            if (dao.allProducts().count { it.barcode == Shelf.MILK } != 1) throw RobotError("doppelt gespeichert")
            r.tap("Eintragen"); r.see("1 Portion, 200 ml"); r.tap("Morgen"); r.tap("Einplanen")
            r.until("nicht für morgen eingeplant") { dao.allDiary().any { it.day == t + 1 && it.name == "Testmilch" && it.planned && it.amount == 200.0 && abs(it.kcal - 94) < .1 } }
            r.see("Morgen"); r.tap("Testmilch"); r.tap("Eintrag löschen")
        }
        step("Jetzt alle prüfen") {
            if (!camera) { skipped = noCamera; return@step }
            r.tap("Einstellungen")
            a.shelf.offline = true; r.tap("Jetzt alle prüfen"); r.see("war nicht erreichbar"); a.shelf.offline = false
            r.tap("Jetzt alle prüfen"); r.see("nichts hat sich geändert")
            a.shelf.stock[Shelf.MILK] = Shelf.item(Shelf.MILK, "Testmilch", "1 l", 60.0, 3.4, "ml", 200.0)
            r.tap("Jetzt alle prüfen"); r.see("Ein Produkt hat neue Werte")
            r.back(); vm.open.value = Open.REVIEW; r.see("Prüfen 2"); r.tap("Testmilch"); r.see("Wenn du die neuen Werte nimmst"); r.tap("Bisherige Werte behalten")
            r.until("alte Werte nicht behalten") { stored(Shelf.MILK)?.let { it.pending == null && it.nutrition.kcal == 47.0 } == true }
            vm.productFilter.value = 0
        }
        step("Unbekannt, unvollständig, ohne Internet") {
            if (!camera) { skipped = noCamera; return@step }
            scan(Shelf.UNKNOWN); r.see("Noch nicht in der Datenbank"); r.tap("Werte eintragen"); r.see("Der Barcode ${Shelf.UNKNOWN}")
            r.write("Name", "Brot vom Markt"); r.write("Brennwert", "250"); r.write("Eiweiß", "8,5"); r.tap("Speichern"); r.see("Selbst angelegt")
            r.back(); scan(Shelf.UNKNOWN); r.see("Brot vom Markt"); r.back()
            scan(Shelf.COOKIES); r.see("fehlen Angaben"); r.locked("Speichern"); r.write("Eiweiß", "6"); r.tap("Speichern"); r.see("Testkekse")
            r.until("ergänztes Produkt falsch") { stored(Shelf.COOKIES)?.let { it.source == Source.OFF && it.nutrition.kcal == 480.0 && it.nutrition.protein == 6.0 && it.packaging == "200 g" } == true }
            r.back(); a.shelf.offline = true; scan(Shelf.JAM); r.see("Keine Verbindung"); r.tap("Noch einmal versuchen"); r.see("Keine Verbindung")
            a.shelf.offline = false; a.shelf.busy = true; r.tap("Noch einmal versuchen"); r.see("gerade überlastet")
            a.shelf.busy = false; r.tap("Noch einmal versuchen"); r.see("Testmarmelade"); r.see("Nährwerte")
            r.back(); a.shelf.offline = true; scan(Shelf.MILK); r.see("Nährwerte")  // Bekanntes geht auch offline.
        }
        step("Eigenes Foto") {
            val file = File(a.cacheDir, "hochkant.jpg")
            withContext(Dispatchers.IO) {
                file.outputStream().use { Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) }
                ExifInterface(file.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "6"); saveAttributes() }
            }
            suspend fun size(): Pair<Int, Int>? = dao.allProducts().first { it.name == "Passierte Tomaten" }.imageFile?.let { n ->
                BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(File(a.repo.imageDir, n).path, it) }.let { it.outWidth to it.outHeight }
            }
            r.tap("Produkte"); r.tap("Passierte Tomaten"); r.tap("Bild ändern")
            a.answer = { Intent().setData(Uri.fromFile(file)) }
            r.tap("Aus der Galerie wählen"); r.until("Foto aus der Galerie fehlt oder liegt quer") { size() == 450 to 600 }
            if (camera) {
                a.answer = { Intent().putExtra("data", Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)) }
                r.tap("Bild ändern"); r.tap("Foto aufnehmen"); r.until("Foto von der Kamera fehlt") { size() == 300 to 200 }
            } else skipped = noCamera
            r.see("Bild von Passierte Tomaten"); file.delete()
        }
        step("Rezept öffnen und eintragen") {
            r.tap("Rezepte"); r.tap("Linsen-Bolognese"); r.see("Zutaten"); r.tap("Eintragen"); r.tap("Heute eintragen")
            r.until("Rezept nicht eingetragen") { dao.allDiary().count { it.day == t && it.recipeId != null } == 2 }
        }
        step("Neues Rezept") {
            r.tap("Rezepte"); r.tap("Neues Rezept"); r.write("Name", "Testrezept"); r.tap("Anlegen", part = true)
            r.until("Rezept fehlt") { dao.allRecipes().any { it.name == "Testrezept" } }
            suspend fun items() = dao.allRecipes().first { it.name == "Testrezept" }.let { dao.itemsOf(it.id) }
            r.see("Zutaten sammeln"); r.tap("Rote Linsen")
            r.until("eigenes Produkt fehlt") { items().singleOrNull()?.amount == 0.0 }
            r.write("Mehl, Milch, Tomate", "kartoffel"); r.tap("Kartoffeln"); r.tap("gekocht", part = true)
            r.until("Zutat aus der Datenbank fehlt") { items().size == 2 && dao.allProducts().any { it.name == "Kartoffeln, gekocht" } }
            if (a.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                r.tap("Nacheinander scannen", part = true)
                r.write("Barcode", "4000540000108"); r.tap("Dazu"); r.until("erster Barcode fehlt", 15_000) { items().size == 3 }
                r.write("Barcode", "4000417025005"); r.tap("Dazu"); r.until("zweiter Barcode fehlt", 15_000) { items().size == 4 }
                r.tap("Fertig, 2 Zutaten")
            } else r.tap("Weiter mit 2 Zutaten")
            r.see("Wie viel kommt ins ganze Rezept?"); r.write("Menge", "250")
            r.until("Menge nicht gespeichert") { items().first().amount == 250.0 }
            r.tap("Fertig,", part = true); r.see("fehlt die Menge"); r.tap("Schritte aufschreiben (freiwillig)")
            r.write("Schritte", "Linsen waschen\nAlles kochen"); r.tap("Speichern"); r.see("Alles kochen")
            r.until("Schritte fehlen") { dao.allRecipes().first { it.name == "Testrezept" }.stepList.size == 2 }
        }
        step("Rezept teilen und übernehmen") {
            suspend fun recipe(name: String) = dao.allRecipes().firstOrNull { it.name == name }
            val old = recipe("Linsen-Bolognese")!!
            val before = dao.allProducts().size
            r.tap("Rezepte"); r.tap("Linsen-Bolognese"); r.tap("Rezept teilen"); r.tap("Als Text schicken")
            r.until("Text falsch: ${a.shared}") { a.shared?.let { it.startsWith("Linsen-Bolognese\nFür 4 Portionen, pro Portion ") && "- Rote Linsen, 250 g" in it && "\n1. " in it } == true }
            r.tap("Rezept teilen"); r.tap("Als Rezeptdatei schicken"); r.until("keine Datei geteilt") { a.sharedFile != null }
            val file = a.sharedFile!!
            if (file.lastPathSegment != "Rezept Linsen-Bolognese.json") throw RobotError("Dateiname ${file.lastPathSegment}")
            // Zurück an uns selbst: Alle Zutaten sind schon da und dürfen nicht doppelt entstehen.
            vm.receive(file); r.see("Rezept übernehmen"); r.see("6 Zutaten"); r.tap("Rezept übernehmen"); r.see("Linsen-Bolognese 2")
            val copy = recipe("Linsen-Bolognese 2") ?: throw RobotError("Rezept fehlt")
            fun kcal(id: Long) = vm.recipes.value.firstOrNull { it.recipe.id == id }?.let { RecipeMath.total(vm.portions(it)).kcal }
            r.until("Werte weichen ab: ${kcal(old.id)} und ${kcal(copy.id)}") { kcal(copy.id)?.let { abs(it - kcal(old.id)!!) < .01 } == true }
            if (copy.steps != old.steps || copy.cookedWeight != old.cookedWeight || copy.portions != 4) throw RobotError("Angaben fehlen: $copy")
            if (dao.allProducts().size != before) throw RobotError("Zutaten doppelt angelegt")
            r.tap("Rezept löschen"); r.tap("Löschen"); r.until("nicht gelöscht") { recipe("Linsen-Bolognese 2") == null }
            // Von jemand anderem, über die Dateiauswahl: Unbekanntes kommt in den Vorrat.
            val foreign = File(a.cacheDir, "fremd.json")
            foreign.writeText("""{"tealspoon":1,"name":"Omas Pfannkuchen","portions":3,"items":[{"amount":250,"name":"Mehl Type 405","brand":"Testmühle","nutrition":{"kcal":348,"protein":10}},{"amount":0,"name":"Rohmilch","unit":"ml","nutrition":{"kcal":66,"protein":3.4}}],"neu":true}""")
            a.answer = { Intent().setData(Uri.fromFile(foreign)) }
            r.tap("Rezepte"); r.tap("Rezept aus Datei übernehmen"); r.see("Omas Pfannkuchen"); r.see("Menge fehlt"); r.tap("Rezept übernehmen"); r.see("Bei einer Zutat fehlt die Menge")
            r.until("neue Zutat fehlt") { dao.allProducts().any { it.name == "Mehl Type 405" && it.source == Source.OWN && it.nutrition.kcal == 348.0 } }
            // Falsche Dateien ändern nichts.
            val count = dao.allRecipes().size
            for (bad in listOf("kein Rezept", """{"tealspoon":1,"name":"X","portions":1,"items":[{"amount":5,"name":"Y","nutrition":{"kcal":-5,"protein":1}}]}""")) {
                foreign.writeText(bad); vm.receive(Uri.fromFile(foreign)); r.see("Kein Rezept gefunden"); r.tap("Schließen")
            }
            if (dao.allRecipes().size != count) throw RobotError("falsche Datei angenommen")
            recipe("Omas Pfannkuchen")?.let { a.repo.removeRecipe(it) }
            dao.allProducts().filter { it.name in listOf("Mehl Type 405", "Rohmilch") }.forEach { dao.delete(it) }
            foreign.delete()
        }
        step("Rezept scannen, alle Fälle") {
            if (!camera) { skipped = noCamera; return@step }
            suspend fun items() = dao.allRecipes().first { it.name == "Scanrezept" }.let { dao.itemsOf(it.id) }
            suspend fun next(code: String) { r.write("Barcode", code); r.tap("Dazu") }
            suspend fun amount(code: String) = stored(code)?.id.let { id -> items().firstOrNull { it.productId == id }?.amount }
            r.tap("Rezepte"); r.tap("Neues Rezept"); r.write("Name", "Scanrezept"); r.tap("Anlegen"); r.see("Zutaten sammeln")
            r.tap("Rote Linsen"); r.until("Zutat fehlt") { items().size == 1 }; r.tap("Rote Linsen"); r.until("Zutat nicht wieder entfernt") { items().isEmpty() }
            r.tap("Rote Linsen"); r.tap("Nacheinander scannen", part = true)
            next(Shelf.MILK); r.until("Milch fehlt") { amount(Shelf.MILK) == 0.0 }
            next(Shelf.UNKNOWN_2); r.see("noch nicht in der Datenbank"); r.tap("Ergänzen"); r.see("Der Barcode ${Shelf.UNKNOWN_2}")
            r.write("Name", "Eier vom Hof"); r.write("Brennwert", "137"); r.write("Eiweiß", "12"); r.write("Fett", "9,5"); r.tap("Speichern")
            r.until("ergänztes Produkt nicht im Rezept") { amount(Shelf.UNKNOWN_2) == 0.0 }; r.see("Eier vom Hof")
            next(Shelf.COOKIES_2); r.see("Angaben fehlen"); r.tap("Ergänzen"); r.see("fehlen Angaben"); r.write("Eiweiß", "7"); r.tap("Speichern")
            r.until("unvollständiges Produkt nicht im Rezept") { amount(Shelf.COOKIES_2) == 0.0 }
            dao.productByBarcode(Shelf.JAM)?.let { dao.delete(it) }
            a.shelf.offline = true; next(Shelf.JAM); r.see("keine Verbindung"); a.shelf.offline = false; r.tap("Noch einmal")
            r.until("Marmelade fehlt nach dem zweiten Versuch") { amount(Shelf.JAM) == 0.0 }
            r.tap("Fertig, 4 Zutaten"); r.see("Wie viel kommt ins ganze Rezept?")
            r.tap("Packung, 1.000 ml"); r.tap("Packung, 150 g"); r.until("Packung nicht übernommen") { amount(Shelf.MILK) == 1000.0 && amount(Shelf.COOKIES_2) == 150.0 }
            r.tap("Testmarmelade entfernen"); r.until("Zutat nicht entfernt") { items().size == 4 && amount(Shelf.JAM) == null }
            r.tap("Fertig, 2 Mengen fehlen noch"); r.see("Bei 2 Zutaten fehlt die Menge")
            r.tap("Zutaten hinzufügen"); r.tap("Nacheinander scannen", part = true); next(Shelf.MILK); r.see("war schon im Rezept"); r.tap("Fertig, eine Zutat")
            if (items().size != 4) throw RobotError("doppelte Zutat im Rezept")
        }
        step("Rezept ändern und löschen") {
            val id = dao.allRecipes().first { it.name == "Testrezept" }.id
            suspend fun recipe() = dao.allRecipes().firstOrNull { it.id == id }
            val start = recipe()!!
            val lentils = dao.allProducts().first { it.name == "Rote Linsen" }
            r.tap("Rezepte"); r.tap("Testrezept"); r.tap("Umbenennen"); r.write("Name", "Linsentopf"); r.tap("Speichern"); r.until("Name nicht geändert") { recipe()?.name == "Linsentopf" }
            r.tap("Eine Portion mehr"); r.until("Portionen nicht geändert") { recipe()?.portions == start.portions + 1 }; r.tap("Eine Portion weniger")
            r.tap("Rote Linsen"); r.write("Menge", "300"); r.tap("Speichern"); r.until("Menge nicht geändert") { dao.itemsOf(id).any { it.productId == lentils.id && it.amount == 300.0 } }
            r.tap("Gewicht nach dem Kochen"); r.write("Gewicht", "800"); r.tap("Speichern"); r.until("Gewicht nicht gespeichert") { recipe()?.cookedWeight == 800.0 }
            r.tap("100 g fertig"); r.see(fmt(lentils.nutrition.kcal * 3 / 8)); r.tap("Gesamt"); r.see(fmt(lentils.nutrition.kcal * 3))
            r.tap("Eintragen"); r.tap("Gramm"); r.write("Menge", "200"); r.tap("Heute eintragen")
            r.until("Gramm falsch gerechnet") { dao.allDiary().any { it.name == "Linsentopf" && it.unit == "g" && abs(it.kcal - lentils.nutrition.kcal * 3 / 4) < .1 } }
            r.tap("Rezepte"); r.tap("Linsentopf"); r.tap("Bearbeiten"); r.write("Schritte", ""); r.tap("Speichern"); r.until("Schritte nicht gelöscht") { recipe()?.stepList?.isEmpty() == true }
            r.tap("Kartoffeln, gekocht"); r.tap("Aus dem Rezept entfernen"); r.until("Zutat nicht entfernt") { dao.itemsOf(id).none { i -> dao.product(i.productId)?.name == "Kartoffeln, gekocht" } }
            r.tap("Rezept löschen"); r.tap("Löschen"); r.until("Rezept nicht gelöscht") { recipe() == null && dao.itemsOf(id).isEmpty() }
            if (dao.allDiary().none { it.name == "Linsentopf" }) throw RobotError("Tagebucheintrag mit gelöscht")
        }
        step("Produkt ändern und löschen") {
            suspend fun product(name: String) = dao.allProducts().firstOrNull { it.name == name }
            r.tap("Produkte"); r.write("Name oder Marke", "proteinr"); r.gone("Rote Linsen"); r.tap("Proteinriegel Haselnuss"); r.tap("Werte bearbeiten")
            r.write("Brennwert", "950"); r.see("905 kcal pro 100 g"); r.locked("Speichern"); r.write("Brennwert", "1500"); r.locked("Speichern")
            r.write("Brennwert", "650"); r.see("Hast du kJ statt kcal"); r.write("Brennwert", "356"); r.tap("Speichern"); r.see("Von dir angepasst")
            r.until("Wert nicht geändert") { product("Proteinriegel Haselnuss")?.let { it.edited && it.nutrition.kcal == 356.0 } == true }
            r.back(); r.write("proteinr", "gibt es nicht"); r.see("Nichts gefunden"); r.write("gibt es nicht", ""); r.tap("Ohne Barcode"); r.tap("Alle ", part = true)
            // Steckt ein Produkt in einem Rezept, bleibt es dort erhalten und verschwindet nur aus der Liste.
            val before = vm.recipes.value.first { it.recipe.name == "Linsen-Bolognese" }.let { RecipeMath.total(vm.portions(it)).kcal }
            r.tap("Hartkäse gerieben"); r.tap("Produkt löschen"); r.tap("Löschen"); r.until("nicht ausgeblendet") { product("Hartkäse gerieben")?.archived == true }
            r.gone("Hartkäse gerieben"); r.tap("Rezepte"); r.tap("Linsen-Bolognese"); r.see("Hartkäse gerieben")
            if (abs(vm.recipes.value.first { it.recipe.name == "Linsen-Bolognese" }.let { RecipeMath.total(vm.portions(it)).kcal } - before) > .01) throw RobotError("Rezeptwerte haben sich geändert")
            product("Hartkäse gerieben")?.let { dao.update(it.copy(archived = false)) }
        }
        step("Eintrag planen, abhaken, verschieben") {
            suspend fun banana() = dao.allDiary().first { it.day == t && it.name == "Banane" }
            r.tap("Banane"); r.tap("Nur geplant"); r.until("nicht geplant") { banana().planned }
            r.tap("Banane als gegessen abhaken"); r.until("nicht abgehakt") { !banana().planned }
            r.tap("Banane"); r.tap("Abendessen"); r.tap("Änderung speichern"); r.until("Mahlzeit nicht geändert") { banana().meal == 2 }
        }
        step("Datum wählen und blättern") {
            r.tap("Vorheriger Tag"); r.see("Gestern"); r.tap("Vorheriger Tag"); r.back(); r.see("Heute")
            val first = LocalDate.now().withDayOfMonth(1)
            r.tap(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)))
            r.tap(first.format(DateTimeFormatter.ofPattern("d. MMMM yyyy", Locale.GERMANY)), part = true); r.tap("Übernehmen")
            r.until("falscher Tag: ${vm.day.value}") { vm.day.value == first.toEpochDay() }
        }
        step("Sport auf später") {
            // Ohne Erlaubnis würde hier das Fenster von Android dazwischenkommen.
            if (notes) r.tap("Später") else { vm.answerSport(t, SportAnswer.LATER); skipped = ", ohne Benachrichtigung" }
            r.see("Du wolltest es später eintragen"); r.gone("Später", part = false)
            r.until("Antwort fehlt") { dao.sportDay(t)?.answer == SportAnswer.LATER }
        }
        step("Sport eintragen") {
            r.tap("Ja"); r.tap("Joggen, eigenes Tempo"); r.tap("Sport speichern")
            val expected = Science.sportNetKcal(7.5, 82.0, 30)
            r.until("Sport fehlt oder falsch gerechnet") { dao.allSportEntries().any { it.day == t && abs(it.kcal - expected) < .1 } }
            r.see("durch Sport im Ziel")
        }
        step("Gewicht eintragen") {
            r.tap("Körper"); r.tap("Gewicht"); r.tap("Gewicht eintragen"); r.write("Gewicht heute", "81,5"); r.tap("Speichern")
            r.until("Messung fehlt") { dao.allWeights().any { it.day == t && it.kg == 81.5 } }
            r.see("81,5 kg")
        }
        step("Messung ändern, löschen, Zielgewicht") {
            r.tap("Körper"); r.tap("Gewicht"); r.tap("81,5 kg"); r.write("Gewicht", "81,2"); r.tap("Speichern"); r.until("nicht geändert") { dao.allWeights().any { it.day == t && it.kg == 81.2 } }
            r.tap("81,2 kg"); r.tap("Messung löschen"); r.until("nicht gelöscht") { dao.allWeights().none { it.day == t } }
            r.tap("Zielgewicht"); r.write("Zielgewicht", "50"); r.see("Das wäre Untergewicht"); r.locked("Speichern"); r.write("Zielgewicht", "76"); r.tap("Speichern")
            r.until("Zielgewicht fehlt") { dao.profileNow()?.targetKg == 76.0 }; r.see("76,0 kg")
            r.tap("Zielgewicht"); r.tap("Kein Zielgewicht"); r.until("Zielgewicht noch da") { dao.profileNow()?.targetKg == null }
            vm.saveWeight(t, 82.0)
        }
        step("Alle Körperangaben") {
            val before = dao.profileNow()!!
            suspend fun saved(what: String, test: (app.tealspoon.data.Profile) -> Boolean) = r.until("$what nicht gespeichert") { dao.profileNow()?.let(test) == true }
            r.tap("Körper"); r.tap("Größe"); r.write("Größe", "300"); r.see("Möglich sind 120 bis 230 cm"); r.locked("Speichern"); r.write("Größe", "180,5"); r.tap("Speichern"); saved("Größe") { it.heightCm == 180.5 }
            r.tap("Alltag ohne Sport"); r.tap(Pal.STANDING.title); saved("Alltag") { it.pal == Pal.STANDING }
            r.tap("Eiweiß"); r.tap("1,6 g pro kg"); saved("Eiweiß") { it.proteinFactor == 1.6 }
            r.tap("Körperfett (freiwillig)"); r.tap("Mit Maßband"); r.write("Hals", "38"); r.write("Bauch", "88"); r.see("% Körperfett"); r.tap("Speichern")
            val fat = Science.bodyFatFromCircumference(Sex.MALE, 180.5, 38.0, 88.0, null)!!
            saved("Körperfett") { abs((it.bodyFat ?: 0.0) - fat) < .01 }
            r.tap("Körperfett (freiwillig)"); r.write("Körperfett", "18"); r.tap("Speichern"); saved("Körperfett") { it.bodyFat == 18.0 }
            r.tap("Körperfett (freiwillig)"); r.tap("Angabe entfernen"); saved("Körperfett") { it.bodyFat == null }
            r.tap("Weiblich"); saved("Geschlecht") { it.sex == Sex.FEMALE }
            r.tap("Körperfett (freiwillig)"); r.tap("Mit Maßband"); r.see("Hüfte"); r.tap("Tabelle schließen")
            r.tap(Goal.GAIN.title); saved("Ziel") { it.goal == Goal.GAIN }; r.tap("Sport zum Tagesziel zählen"); saved("Sport im Ziel") { it.addSport != before.addSport }
            dao.upsert(before)
        }
        step("Unter 18 und Untergewicht") {
            val before = dao.profileNow()!!
            vm.saveProfile { it.copy(birthDay = LocalDate.now().minusYears(16).toEpochDay()) }
            r.see("kcal gegessen"); r.gone("kcal übrig"); r.tap("Körper"); r.see("Unter 18 Jahren zeigt die App deshalb kein Tagesziel"); r.gone("Dein Ziel", part = false)
            dao.upsert(before); vm.saveWeight(t, 50.0); r.see("Bei Untergewicht bietet die App kein Abnehmen an"); r.locked(Goal.LOSE.title)
            vm.saveWeight(t, 82.0)
        }
        step("Taille und BMI") {
            r.tap("Körper"); r.tap("Taille (freiwillig)"); r.write("Taille", "86"); r.tap("Speichern"); r.see("0,48, im grünen Bereich")
        }
        step("Weiterspringen beim Eintippen") {
            val before = dao.profileNow()?.birthDay
            suspend fun born(keys: String, expected: LocalDate) {
                r.tap("Geburtsdatum"); r.cursor("Tag"); r.keys(keys); r.cursor("Jahr"); r.see("%02d".format(expected.dayOfMonth)); r.see("%02d".format(expected.monthValue)); r.enter()
                r.until("Geburtsdatum nach „$keys“ falsch") { dao.profileNow()?.birthDay == expected.toEpochDay() }
                delay(300)
            }
            r.tap("Körper")
            born("28121985", LocalDate.of(1985, 12, 28))
            born("7.3.2001", LocalDate.of(2001, 3, 7))
            r.tap("Geburtsdatum"); r.write("Monat", ""); r.write("Jahr", ""); r.write("Tag", "14051990"); r.cursor("Jahr"); r.see("1990"); r.enter()
            r.until("eingefügtes Datum falsch") { dao.profileNow()?.birthDay == LocalDate.of(1990, 5, 14).toEpochDay() }
            delay(300)
            // Verschieden schnell tippen, bis zu 50 Ziffern in der Sekunde und alles auf einmal. Keine Ziffer darf fehlen oder verrutschen.
            listOf(0L, 20L, 35L, 50L, 70L, 100L).forEachIndexed { i, pause ->
                val day = LocalDate.of(1985 + i, 12 - i, 5 + i * 4)
                r.tap("Geburtsdatum"); r.cursor("Tag"); r.keys(day.format(DateTimeFormatter.ofPattern("ddMMyyyy")), pause); r.cursor("Jahr"); delay(150); val shown = r.fields(); r.enter()
                r.until("Tippen mit $pause ms Abstand: $shown statt $day") { dao.profileNow()?.birthDay == day.toEpochDay() }
                delay(300)
            }
            r.tap("Geburtsdatum"); r.cursor("Tag"); r.keys("1"); r.enter(); r.cursor("Monat"); r.keys("1"); r.enter(); r.cursor("Jahr"); r.keys("1999"); r.enter()
            r.until("Geburtsdatum mit Eingabetaste falsch") { dao.profileNow()?.birthDay == LocalDate.of(1999, 1, 1).toEpochDay() }
            vm.saveProfile { it.copy(birthDay = before) }
            r.back()
            r.tap("Produkte"); r.tap("Produkt ohne Barcode hinzufügen"); r.tap("Selbst anlegen"); r.tap("Name")
            listOf("Name", "Marke", "Brennwert", "Eiweiß", "Fett", "gesättigt", "Kohlenhydrate", "Zucker", "Ballaststoffe", "Salz").forEach { r.cursor(it); if (it != "Salz") r.enter() }
        }
        step("Woche und Monat") {
            r.tap("Woche"); r.see("kcal am Tag"); r.see("Aktive Minuten"); r.tap("Vorherige Woche"); r.see("Letzte Woche")
            r.tap("Monat"); r.see("Tage notiert"); r.tap("Vorheriger Monat"); r.tap("Tag")
        }
        step("Nährstoffe") { r.tap("Nährstoffe:", part = true); r.see("Am meisten aus"); r.see("Ballaststoffe"); r.see("höchstens") }
        step("Essen planen") {
            r.tap("Nächster Tag"); r.see("kcal geplant"); r.tap("Snacks"); r.write("Apfel, Reis, Skyr", "protein"); r.tap("Proteinriegel Haselnuss"); r.tap("Einplanen")
            r.until("Eintrag nicht geplant") { dao.allDiary().any { it.day == t + 1 && it.meal == 3 && it.planned } }
        }
        step("Tag kopieren") {
            val before = dao.allDiary().count { it.day == t + 5 }
            val d = LocalDate.ofEpochDay(t + 5)
            r.tap("Diesen Tag kopieren"); r.tap("${WEEKDAYS[d.dayOfWeek.value - 1]} ${d.dayOfMonth}.${d.monthValue}."); r.tap("Auf einen Tag kopieren")
            r.until("nicht kopiert") { dao.allDiary().count { it.day == t + 5 && it.planned } > before }
        }
        step("Geplantes abhaken") {
            r.tap("Alles gegessen")
            r.until("noch geplant") { dao.allDiary().none { it.day == t && it.planned } }
        }
        step("Einkaufsliste") {
            r.tap("Woche"); r.tap("Einkaufsliste"); r.see("Obst und Gemüse"); r.see("Banane"); r.tap("Banane"); r.see("Schon da")
        }
        step("Einkaufsliste teilen") {
            r.tap("Woche"); r.tap("Einkaufsliste"); r.tap("Nächste Woche"); r.tap("Alles Geplante"); r.see("Obst und Gemüse"); r.tap("Liste teilen")
            r.until("Liste nicht geteilt") { a.shared?.let { "Einkaufsliste" in it && Regex("Banane, \\d+ g").containsMatchIn(it) && "Rote Linsen" in it } == true }
            r.tap("Banane"); r.see("Schon da"); r.tap("Liste teilen"); r.until("Vorhandenes steht noch auf der Liste") { a.shared?.let { "Banane" !in it && "Rote Linsen" in it } == true }
        }
        step("Angebote suchen") {
            r.tap("Woche"); r.tap("Einkaufsliste"); r.tap("Angebote für Rote Linsen"); r.see("Feldgut Linsen"); r.tap("Linsen")
            if (a.opened != Offers.url("Linsen")) throw RobotError("falsche Seite: ${a.opened}")
            r.see("schon angesehen"); r.write("Anderer Begriff", "Linsen rot"); r.tap("Suchen")
            r.until("eigener Begriff nicht gemerkt") { a.opened == Offers.url("Linsen rot") && dao.allProducts().any { it.name == "Rote Linsen" && it.offerTerm == "Linsen rot" } }
            r.tap("Tabelle schließen"); delay(400); r.tap("Angebote für Rote Linsen"); r.see("dein Begriff")
        }
        step("Geänderte Nährwerte prüfen") {
            vm.open.value = Open.REVIEW; r.see("Prüfen 1"); r.gone("Rote Linsen"); r.tap("Vollkornspaghetti", part = true); r.tap("Neue Werte übernehmen")
            r.until("Werte nicht übernommen") { dao.allProducts().first { it.name == "Vollkornspaghetti" }.let { it.pending == null && it.nutrition.kcal == 354.0 } }
        }
        step("Nachfrage nach drei Wochen") {
            vm.saveProfile { it.copy(confirmedAt = t - 21) }
            r.see("Stimmen deine Angaben noch?"); r.tap("Stimmt noch")
            r.until("nicht bestätigt") { dao.profileNow()?.confirmedAt == t }
            vm.saveProfile { it.copy(confirmedAt = t - 30) }
            r.tap("Neues Gewicht"); r.write("Gewicht heute", "81,9"); r.tap("Speichern"); r.until("Gewicht nicht übernommen") { dao.profileNow()?.confirmedAt == t && dao.allWeights().any { it.day == t && it.kg == 81.9 } }
            vm.saveProfile { it.copy(confirmedAt = t - 30) }
            r.tap("Andere Angaben ändern"); r.see("Alltag ohne Sport"); r.until("nicht bestätigt") { dao.profileNow()?.confirmedAt == t }
        }
        step("Zurückwischen und halten") {
            suspend fun home() { repeat(6) { if (!r.atHome()) r.back() }; vm.showToday(); delay(200) }
            /** Öffnet eine Seite, prüft das gehaltene und das abgebrochene Wischen und geht dann wirklich zurück. */
            suspend fun page(name: String, after: String?, open: suspend () -> Unit) {
                open(); delay(400)
                r.swipeCheck(name)
                val title = r.heading()!!.first
                r.hold(.7f); r.back(); r.until("$name: nach dem Loslassen nicht zurück") { r.heading()?.first != title }
                if (after != null) r.see(after)
            }
            page("Produkte", "kcal") { r.tap("Produkte"); r.see("Name oder Marke") }
            page("Produkt", "Name oder Marke") { r.tap("Produkte"); r.tap("Rote Linsen"); r.see("Nährwerte") }; home()
            page("Rezepte", "kcal") { r.tap("Rezepte"); r.see("Linsen-Bolognese") }
            page("Rezept", "Pro Portion") { r.tap("Rezepte"); r.tap("Linsen-Bolognese"); r.see("Zutaten") }; home()
            page("Mengen", "Zubereitung") { r.tap("Rezepte"); r.tap("Linsen-Bolognese"); r.tap("Mengen ändern"); r.see("Wie viel kommt ins ganze Rezept?") }; home()
            page("Zutaten sammeln", "Zubereitung") { r.tap("Rezepte"); r.tap("Linsen-Bolognese"); r.tap("Zutaten hinzufügen"); r.see("Zutaten sammeln") }; home()
            page("Körper", "kcal") { r.tap("Körper"); r.see("Grundumsatz") }
            page("Einstellungen", "kcal") { r.tap("Einstellungen"); r.see("Automatisches Backup") }
            page("Lizenzen", "Automatisches Backup") { r.tap("Einstellungen"); r.tap("Lizenzen und Datenquellen"); r.see("Software und Schrift") }; home()
            page("So wird gerechnet", "Automatisches Backup") { r.tap("Einstellungen"); r.tap("So wird gerechnet"); r.see("Gegenprobe") }; home()
            page("Hilfe", "kcal") { r.tap("Hilfe"); r.see("So geht's") }
            page("Erfolge", "kcal") { r.tap("Erfolge"); r.see("von ${Achievements.all.size}") }
            page("Nährstoffe", "kcal") { r.tap("Nährstoffe:", part = true); r.see("Am meisten aus") }
            page("Einkaufsliste", "kcal") { r.tap("Einkaufsliste"); r.see("Obst und Gemüse") }
            // Der Tag, den man sich gerade ansieht, bleibt beim Zurückwischen eingestellt.
            r.tap("Nächster Tag"); page("Eintragen", "kcal geplant") { r.tap("Snacks"); r.see("Schnelleintrag") }
            if (vm.day.value != t + 1) throw RobotError("Tag verstellt: ${vm.day.value - t}"); home()
            // Eingetipptes übersteht ein abgebrochenes Wischen.
            r.tap("Produkte"); r.tap("Produkt ohne Barcode hinzufügen"); r.tap("Selbst anlegen"); r.write("Name", "Wischkuchen"); r.write("Brennwert", "321"); r.write("Eiweiß", "7,5")
            r.swipeCheck("Produkt anlegen"); if (r.fields().let { "Wischkuchen" !in it || "321" !in it || "7,5" !in it }) throw RobotError("Eingaben verloren: ${r.fields()}")
            r.back(); r.write("Apfel, Reis, Skyr", "tomate"); delay(400); r.swipeCheck("Suche"); if ("tomate" !in r.fields()) throw RobotError("Suchwort verloren")
        }
        step("Erinnerung öffnet die Sportfrage") {
            vm.open.value = Open.SPORT
            r.tap("Nein, heute nicht")
            r.until("Antwort fehlt") { dao.sportDay(t)?.answer == SportAnswer.NO }
            vm.open.value = Open.SPORT_YES; r.see("Welche Sportart?"); r.tap("Tabelle schließen"); r.until("bleibt offen") { vm.open.value == null }
        }
        step("Eigene Sportart und Kalender") {
            r.see("Kein Sport"); r.tap("Eintragen"); r.write("Sportart suchen", "gibt es nicht"); r.tap("Andere Sportart")
            r.write("Sportart", "Kegeln"); r.tap("45 min"); r.locked("Sport speichern"); r.write("Verbrannte kcal", "210"); r.tap("Sport speichern")
            suspend fun entry() = dao.allSportEntries().firstOrNull { it.day == t && it.name == "Kegeln" }
            r.until("eigene Sportart fehlt") { entry()?.let { it.minutes == 45 && it.kcal == 210.0 && !it.estimated } == true }
            r.tap("Kegeln"); r.write("Dauer", "90"); r.tap("Sport speichern"); r.until("Dauer nicht geändert") { entry()?.minutes == 90 }
            r.tap("Körper"); r.tap("Sport"); r.see("Sporttag"); r.tap("Vorheriger Monat"); r.tap("Nächster Monat"); r.tap("${LocalDate.now().dayOfMonth}., Sport")
            r.tap("Kegeln"); r.tap("Eintrag löschen"); r.until("Sport nicht gelöscht") { entry() == null }
            r.tap("Nein"); r.until("Antwort fehlt") { dao.sportDay(t)?.answer == SportAnswer.NO }
        }
        step("Erfolge") {
            r.tap("Erfolge"); r.see("von ${Achievements.all.size}")
            r.until("keine Erfolge freigeschaltet") { dao.allUnlocked().size >= 8 }
        }
        step("Hilfe") {
            r.see("Hilfe"); r.tap("Hilfe"); r.see("So geht's")
            Help.topics.forEach { x -> r.tap(x.title); r.see(x.points.last()); r.tap(x.title); r.gone(x.points.last()) }
            // Jeder Knopf führt wirklich zu seiner Seite.
            val goals = mapOf(
                "today" to "kcal übrig", "plan" to "kcal geplant", "shopping" to "Alles Geplante", "week" to "Aktive Minuten", "products" to "Name oder Marke",
                "recipes" to "Pro Portion", "body" to "Grundumsatz", "sport" to "Kein Sport", "backup" to "Backup speichern", "achievements" to "von ${Achievements.all.size}",
            ) + if (camera) mapOf("scan" to "Barcode in den Rahmen") else emptyMap()
            Help.topics.filter { it.button != null && it.key in goals }.forEach { x ->
                r.tap(x.title); r.tap(x.button!!); r.gone(x.short); r.see(goals.getValue(x.key))
                repeat(4) { if (!r.atHome()) r.back() }
                vm.showToday(); r.tap("Hilfe")
            }
            // Von einer Seite aus ist das passende Thema schon offen.
            r.back(); r.tap("Rezepte"); r.tap("Hilfe"); r.see("Tippe auf das Plus und gib einen Namen ein.")
            r.back(); r.tap("Körper"); r.tap("Sport"); r.tap("Hilfe"); r.see("Bei „Später“ erinnert dich die App am Abend.")
        }
        step("Neue Version") {
            val u = a.updates
            r.tap("Einstellungen"); r.tap("Nach Updates suchen"); r.see("Du hast die neueste Version.")
            u.offline = true; r.tap("Nach Updates suchen"); r.see("GitHub ist gerade nicht erreichbar"); u.offline = false
            val url = "https://github.com/${Updates.REPO}/releases/download/v1.0.200/Tealspoon.apk"
            u.next = Update("1.0.200", 200, listOf("Erste Neuigkeit", "Zweite Neuigkeit"), url, 21_000_000)
            r.tap("Nach Updates suchen"); r.see("Neue Version 1.0.200"); r.see("Zweite Neuigkeit"); r.back()
            r.see("Neue Version 1.0.200"); r.see("21 MB"); r.tap("Später"); r.gone("Neue Version")
            a.repo.prefs.updateHiddenUntil = 0; a.opened = null; r.tap("Herunterladen"); r.until("falsche Adresse: ${a.opened}") { a.opened == url }
            // Bei jedem Öffnen wird nachgesehen, aber nicht zweimal kurz hintereinander. „Später“ gilt nur für diese eine Version.
            r.tap("Später"); r.gone("Neue Version"); vm.lookForUpdate(); delay(300); val before = u.asked
            vm.lookForUpdate(); delay(300); if (u.asked != before) throw RobotError("fragt zweimal kurz hintereinander")
            u.next = u.next.copy(version = "1.0.201", code = 201); a.repo.prefs.updateCheckedAt -= 61_000
            vm.lookForUpdate(); r.see("Neue Version 1.0.201"); if (u.asked != before + 1) throw RobotError("fragt beim Öffnen nicht nach")
            u.next = Update("1.0.5", 5, emptyList(), "", 1); vm.searchUpdate(); r.gone("Neue Version")
        }
        step("Automatisches Backup") {
            val prefs = a.repo.prefs
            val file = File(a.cacheDir, "auto.zip").apply { delete() }
            var title = ""
            // Es gibt Einträge von vor zwei Wochen, aber noch kein Backup.
            prefs.backupAt = 0; dao.insert(DiaryEntry(day = t - 20, meal = 0, name = "Alt", amount = 1.0, unit = "g", kcal = 1.0, protein = 0.0))
            r.see("Sichere deine Daten"); r.tap("Später", part = false); r.gone("Sichere deine Daten"); prefs.backupHiddenUntil = 0
            r.tap("Einrichten"); r.see("Automatisches Backup")
            a.answer = { Intent().setData(Uri.fromFile(File(a.cacheDir, "gibt/es/nicht.zip"))) }
            r.tap("Ort wählen"); r.see("Dateiauswahl deines Handys"); r.tap("Weiter"); r.see("Dort lässt sich nicht automatisch speichern"); if (prefs.backupUri != null) throw RobotError("falscher Ort gemerkt")
            a.answer = { title = it.getStringExtra(Intent.EXTRA_TITLE).orEmpty(); Intent().setData(Uri.fromFile(file)) }
            r.tap("Ort wählen"); r.tap("Weiter"); r.see("Zuletzt gesichert heute um"); r.see("Geht das Handy verloren")
            if (title != "Tealspoon-Backup.zip" || file.length() < 100) throw RobotError("Datei fehlt: $title, ${file.length()}")
            // Ohne Änderung bleibt die Datei, wie sie ist. Mit Änderung wird sie neu geschrieben.
            val auto = AutoBackup(a, a.repo)
            r.see("Zuletzt gesichert"); delay(1_500); auto.run()  // Der Erfolg für das erste Backup kommt noch mit hinein.
            file.setLastModified(1_000_000_000); if (!auto.run() || file.lastModified() != 1_000_000_000L) throw RobotError("ohne Änderung neu geschrieben")
            dao.insert(DiaryEntry(day = t - 20, meal = 0, name = "Neu", amount = 1.0, unit = "g", kcal = 1.0, protein = 0.0))
            if (!auto.run() || file.lastModified() == 1_000_000_000L) throw RobotError("Änderung nicht gesichert")
            r.tap("Jetzt sichern"); r.see("Gesichert.")
            val names = ZipInputStream(file.inputStream()).use { z -> generateSequence { z.nextEntry?.name }.toList() }
            if ("data.json" !in names) throw RobotError("Backup unvollständig: $names")
            // Die Datei ist weg: erst ein Hinweis in den Einstellungen, nach einer Woche auch auf der Startseite.
            prefs.backupUri = Uri.fromFile(File(a.cacheDir, "gibt/es/nicht.zip")).toString()
            r.tap("Jetzt sichern"); r.see("ließ sich die Datei nicht schreiben"); prefs.backupAt = System.currentTimeMillis() - 8 * 86_400_000L
            r.back(); r.see("Das Backup klappt gerade nicht"); r.tap("Ansehen"); r.tap("Ausschalten"); r.see("Ort wählen"); if (prefs.backupUri != null) throw RobotError("nicht ausgeschaltet")
            prefs.backupAt = System.currentTimeMillis(); file.delete()
            dao.allDiary().filter { it.day == t - 20 && it.name in listOf("Alt", "Neu") }.forEach { dao.delete(it) }
        }
        step("Einstellungen, Lizenzen, Quellen") {
            r.tap("Einstellungen"); r.tap("Lizenzen und Datenquellen"); r.see("Koslowsky"); r.tap("MIT License"); r.see("Permission is hereby granted")
            r.tap("Tabelle schließen"); r.tap("marktguru Deutschland GmbH"); r.until("Quelle öffnet sich nicht") { a.opened == "https://www.marktguru.de" }
            r.back(); r.tap("So wird gerechnet"); r.see("Gegenprobe mit deinen Werten")
            r.back(); r.tap("4 Wochen"); r.until("Abstand nicht gespeichert") { dao.profileNow()?.checkWeeks == 4 }
        }
        step("Ein ganzes Jahr Einträge") {
            val some = dao.allDiary().filter { it.day == t - 1 }
            withContext(Dispatchers.Default) { dao.insertDiary((10L..375L).flatMap { d -> (some + some).map { it.copy(id = 0, day = t - d) } }) }
            val start = System.currentTimeMillis()
            r.tap("Monat"); r.tap("Vorheriger Monat"); r.see("Tage notiert", 10_000); r.tap("Vorheriger Monat"); r.see("Tage notiert")
            val ms = System.currentTimeMillis() - start
            if (ms > 8_000) throw RobotError("zu langsam: $ms ms")
            r.until("Erfolge nicht nachgerechnet", 15_000) { dao.allUnlocked().any { it.id == "days365" } }
        }
        step("Backup und Tabelle speichern, Backup einspielen") {
            val file = File(a.cacheDir, "selbsttest.zip")
            val table = File(a.cacheDir, "selbsttest.csv")
            val wrong = File(a.cacheDir, "falsch.zip").apply { writeText("kein Backup") }
            var title = ""
            r.tap("Einstellungen")
            a.answer = { title = it.getStringExtra(Intent.EXTRA_TITLE).orEmpty(); Intent().setData(Uri.fromFile(file)) }
            r.tap("Backup speichern"); r.see("Backup gespeichert."); if (title != "Tealspoon-Backup-${LocalDate.now()}.zip") throw RobotError("Dateiname $title")
            val before = dao.allDiary()
            a.answer = { Intent().setData(Uri.fromFile(table)) }
            r.tap("Tagebuch für Excel speichern"); r.see("Tagebuch gespeichert."); if (table.readLines().size != before.size + 1) throw RobotError("Tabelle unvollständig")
            a.answer = { Intent().setData(Uri.fromFile(wrong)) }
            r.tap("Backup einspielen"); r.tap("Datei wählen"); r.see("Diese Datei ist kein Tealspoon-Backup"); if (dao.allDiary() != before) throw RobotError("falsche Datei hat Daten verändert")
            before.take(20).forEach { dao.delete(it) }
            a.answer = { Intent().setData(Uri.fromFile(file)) }
            r.tap("Backup einspielen"); r.tap("Datei wählen"); r.see("Backup eingespielt."); if (dao.allDiary() != before) throw RobotError("Tagebuch weicht ab")
            // Neues Handy: das Backup schon bei der Einrichtung einspielen.
            vm.setup.value = true; r.see("Willkommen bei Tealspoon")
            a.answer = { Intent().setData(Uri.fromFile(wrong)) }; r.tap("Backup einspielen"); r.see("kein Tealspoon-Backup")
            a.answer = { Intent().setData(Uri.fromFile(file)) }; r.tap("Backup einspielen"); r.until("Einrichtung noch offen") { !vm.setup.value }
            listOf(file, table, wrong).forEach { it.delete() }
        }
        step("Einrichtung überspringen") { vm.setup.value = true; r.see("Willkommen bei Tealspoon"); r.tap("Überspringen"); r.see("Kleiner Rundgang"); r.tap("Überspringen"); r.see("kcal übrig") }
    }
}
