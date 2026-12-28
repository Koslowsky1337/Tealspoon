package app.tealspoon

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.room.Room
import app.tealspoon.core.Achievements
import app.tealspoon.core.Offers
import app.tealspoon.core.Science
import app.tealspoon.data.AppDb
import app.tealspoon.data.Open
import app.tealspoon.data.OpenFoodFacts
import app.tealspoon.data.Repo
import app.tealspoon.data.SportAnswer
import app.tealspoon.ui.TealspoonTheme
import app.tealspoon.ui.WEEKDAYS
import app.tealspoon.ui.fmt
import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Die echte App-Oberfläche mit einer Datenbank im Arbeitsspeicher. Der Selbsttest bedient sie, die eigenen Daten bleiben unberührt. */
class TourActivity : ComponentActivity() {
    lateinit var repo: Repo
    lateinit var vm: MainVm

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        applyOverrideConfiguration(Configuration().apply { setLocale(Locale.GERMANY) })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val db = Room.inMemoryDatabaseBuilder(applicationContext, AppDb::class.java).build()
        repo = Repo(applicationContext, db, OpenFoodFacts("Tealspoon/${BuildConfig.VERSION_NAME} (https://github.com/Koslowsky1337/Tealspoon)"), "images-tour")
        vm = MainVm(application, repo)
        setContent { TealspoonTheme { Root(vm) } }
        ready?.complete(this)
    }

    /** Statt den Browser zu öffnen, merkt sich der Rundgang nur die Adresse. */
    var opened: String? = null

    override fun startActivity(intent: Intent, options: Bundle?) {
        if (intent.action == Intent.ACTION_VIEW) opened = intent.dataString else super.startActivity(intent, options)
    }

    override fun onDestroy() {
        super.onDestroy()
        File(filesDir, "images-tour").deleteRecursively()
        ready = null
    }

    companion object {
        var ready: CompletableDeferred<TourActivity>? = null
    }
}

class RobotError(text: String) : Exception(text)

/** Findet Texte und Knöpfe wie ein Vorleseprogramm und tippt sie an. */
@RequiresApi(29)
class Robot(private val activity: TourActivity) {
    private fun owner(c: Context?): Activity? = when (c) { is Activity -> c; is ContextWrapper -> owner(c.baseContext); else -> null }

    private fun roots(v: View): List<ViewRootForTest> =
        (if (v is ViewRootForTest && owner(v.context) === activity) listOf(v) else emptyList()) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { roots(g.getChildAt(it)) } } ?: emptyList())

    /** Zuletzt geöffnete Fenster zuerst, damit ein offenes Blatt vor der Seite dahinter kommt. */
    private fun nodes(): List<SemanticsNode> = WindowInspector.getGlobalWindowViews().asReversed().flatMap { roots(it) }.flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }

    private fun texts(n: SemanticsNode): List<String> =
        n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + listOfNotNull(n.config.getOrNull(SemanticsProperties.EditableText)?.text)

    private suspend fun find(what: String, ms: Long, test: (SemanticsNode) -> Boolean): SemanticsNode {
        val end = System.currentTimeMillis() + ms
        while (true) {
            nodes().firstOrNull(test)?.let { return it }
            if (System.currentTimeMillis() > end) {
                val seen = nodes().flatMap { texts(it) }.distinct().take(12).joinToString(" / ") { it.take(24) }
                throw RobotError("„$what“ fehlt. Zu sehen: $seen")
            }
            delay(60)
        }
    }

    private fun matches(n: SemanticsNode, label: String, part: Boolean) = texts(n).any { if (part) label in it else it == label }

    suspend fun tap(label: String, part: Boolean = false) {
        val n = find(label, 6_000) { it.config.contains(SemanticsActions.OnClick) && matches(it, label, part) }
        if (n.config.contains(SemanticsProperties.Disabled)) throw RobotError("„$label“ ist gesperrt")
        n.config[SemanticsActions.OnClick].action?.invoke()
        delay(350)
    }

    suspend fun see(label: String, ms: Long = 6_000) { find(label, ms) { matches(it, label, true) } }

    suspend fun write(label: String, text: String) {
        val n = find(label, 6_000) { it.config.contains(SemanticsActions.SetText) && matches(it, label, true) }
        n.config[SemanticsActions.SetText].action?.invoke(AnnotatedString(text))
        delay(150)
    }

    private fun focused(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Focused) == true && n.config.contains(SemanticsActions.InsertTextAtCursor)

    /** Wartet, bis der Cursor in diesem Feld steht. */
    suspend fun cursor(label: String) {
        try {
            find(label, 3_000) { focused(it) && matches(it, label, true) }
        } catch (_: RobotError) {
            throw RobotError("Cursor nicht in „$label“, sondern in „${nodes().firstOrNull(::focused)?.let { texts(it).joinToString(" ") } ?: "keinem Feld"}“")
        }
        delay(80)
    }

    /** Tippt Zeichen für Zeichen dort, wo der Cursor gerade steht. So zeigt sich, ob er von selbst weiterspringt. */
    suspend fun keys(text: String) = text.forEach { c ->
        find("Eingabefeld mit Cursor", 3_000, ::focused).config[SemanticsActions.InsertTextAtCursor].action?.invoke(AnnotatedString("$c"))
        delay(90)
    }

    /** Die Eingabetaste der Tastatur. */
    suspend fun enter() {
        find("Eingabefeld mit Cursor", 3_000, ::focused).config[SemanticsActions.OnImeAction].action?.invoke()
        delay(250)
    }

    suspend fun back() {
        activity.onBackPressedDispatcher.onBackPressed()
        delay(350)
    }

    suspend fun until(what: String, ms: Long = 6_000, test: suspend () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!test()) {
            if (System.currentTimeMillis() > end) throw RobotError(what)
            delay(60)
        }
    }
}

/** Der Rundgang: bedient jeden Bereich einmal und vergleicht mit dem, was danach in der Datenbank steht. */
object Tour {
    suspend fun run(context: Context, check: suspend (String, suspend () -> String) -> Unit) {
        if (Build.VERSION.SDK_INT < 29) return check("App bedienen") { "ok übersprungen, braucht Android 10" }
        val ready = CompletableDeferred<TourActivity>()
        TourActivity.ready = ready
        withContext(Dispatchers.Main) { context.startActivity(Intent(context, TourActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        val a = runCatching { withTimeout(15_000) { ready.await() } }.getOrNull() ?: return check("App bedienen") { "Testfenster öffnet sich nicht" }
        try {
            steps(a, Robot(a), check)
        } finally {
            withContext(Dispatchers.Main) { a.finish() }
            delay(500)
        }
    }

    @RequiresApi(29)
    private suspend fun steps(a: TourActivity, r: Robot, check: suspend (String, suspend () -> String) -> Unit) {
        val vm = a.vm
        val dao = a.repo.dao
        val t = today()

        /** Ein Schritt läuft im Hauptfaden wie echte Eingaben. Danach geht es immer von der Startseite weiter. */
        suspend fun step(name: String, block: suspend () -> Unit) = check("App: $name") {
            withContext(Dispatchers.Main) {
                val start = System.currentTimeMillis()
                try {
                    withTimeout(60_000) { block() }
                    "ok ${(System.currentTimeMillis() - start) / 100 / 10.0} s"
                } finally {
                    repeat(6) { if (vm.setup.value || r.runCatching { see("Nächster Tag", 200) }.isSuccess) return@repeat; r.back() }
                    vm.showToday()
                    delay(200)
                }
            }
        }

        step("Einrichtung") {
            r.see("Willkommen bei Tealspoon")
            r.tap("Einrichten"); r.tap("Männlich")
            r.cursor("Tag"); r.keys("1451990"); r.see("05"); r.enter()
            r.cursor("Größe"); r.keys("178"); r.enter(); r.cursor("Gewicht"); r.keys("82"); r.enter()
            r.tap("Sitzen, stehen und gehen"); r.tap("Weiß ich nicht"); r.tap("Langsam abnehmen")
            val plan = vm.body.value.planFor(t) ?: throw RobotError("kein Tagesziel berechnet")
            val expected = (10 * 82.0 + 6.25 * 178 - 5 * vm.body.value.ageOn(t)!! + 5) * 1.6 - 300
            if (abs(plan.target - expected) > .01) throw RobotError("Tagesziel ${plan.target} statt $expected")
            r.see("${fmt(expected)} kcal")
            r.tap("Los geht's"); r.see("kcal übrig")
        }
        if (vm.setup.value) withContext(Dispatchers.Main) { vm.finishSetup(); delay(500) }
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
        step("Produkt selbst anlegen") {
            r.tap("Produkte"); r.tap("Produkt ohne Barcode hinzufügen"); r.tap("Selbst anlegen")
            r.write("Name", "Testkuchen"); r.write("Brennwert", "350"); r.write("Eiweiß", "6"); r.write("Fett", "15"); r.write("Kohlenhydrate", "48"); r.tap("Speichern")
            r.see("Nährwerte")
            r.until("Produkt fehlt") { dao.allProducts().any { it.name == "Testkuchen" && it.nutrition.kcal == 350.0 } }
            r.tap("Produkt löschen"); r.tap("Löschen")
            r.until("Produkt nicht gelöscht") { dao.allProducts().none { it.name == "Testkuchen" } }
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
        step("Angebote suchen") {
            r.tap("Woche"); r.tap("Einkaufsliste"); r.tap("Angebote für Rote Linsen"); r.see("Feldgut Linsen"); r.tap("Linsen")
            if (a.opened != Offers.url("Linsen")) throw RobotError("falsche Seite: ${a.opened}")
            r.see("schon angesehen"); r.write("Anderer Begriff", "Linsen rot"); r.tap("Suchen")
            r.until("eigener Begriff nicht gemerkt") { a.opened == Offers.url("Linsen rot") && dao.allProducts().any { it.name == "Rote Linsen" && it.offerTerm == "Linsen rot" } }
            r.tap("Tabelle schließen"); delay(400); r.tap("Angebote für Rote Linsen"); r.see("dein Begriff")
        }
        step("Geänderte Nährwerte prüfen") {
            r.tap("Produkte"); r.tap("Prüfen 1"); r.tap("Vollkornspaghetti", part = true); r.tap("Neue Werte übernehmen")
            r.until("Werte nicht übernommen") { dao.allProducts().first { it.name == "Vollkornspaghetti" }.let { it.pending == null && it.nutrition.kcal == 354.0 } }
        }
        step("Nachfrage nach drei Wochen") {
            vm.saveProfile { it.copy(confirmedAt = t - 21) }
            r.see("Stimmen deine Angaben noch?"); r.tap("Stimmt noch")
            r.until("nicht bestätigt") { dao.profileNow()?.confirmedAt == t }
        }
        step("Erinnerung öffnet die Sportfrage") {
            vm.open.value = Open.SPORT
            r.tap("Nein, heute nicht")
            r.until("Antwort fehlt") { dao.sportDay(t)?.answer == SportAnswer.NO }
        }
        step("Erfolge") {
            r.tap("Erfolge"); r.see("von ${Achievements.all.size}")
            r.until("keine Erfolge freigeschaltet") { dao.allUnlocked().size >= 8 }
        }
        step("Einstellungen, Lizenzen, Quellen") {
            r.tap("Einstellungen"); r.tap("Lizenzen und Datenquellen"); r.see("Koslowsky"); r.tap("MIT License"); r.see("Permission is hereby granted")
            r.back(); r.tap("So wird gerechnet"); r.see("Gegenprobe mit deinen Werten")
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
        step("Backup-Datei schreiben und lesen") {
            val file = File(a.cacheDir, "selbsttest.zip")
            val done = CompletableDeferred<Boolean>()
            vm.writeBackup(Uri.fromFile(file)) { done.complete(it) }
            if (!done.await()) throw RobotError("Schreiben fehlgeschlagen")
            val before = dao.allDiary()
            before.take(20).forEach { dao.delete(it) }
            val read = CompletableDeferred<Boolean>()
            vm.readBackup(Uri.fromFile(file)) { read.complete(it) }
            if (!read.await()) throw RobotError("Lesen fehlgeschlagen")
            if (dao.allDiary() != before) throw RobotError("Tagebuch weicht ab")
            file.delete()
        }
    }
}
