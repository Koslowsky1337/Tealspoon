package app.tealspoon

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.tealspoon.core.FoodIcons
import app.tealspoon.core.Nutrition
import app.tealspoon.core.Offers
import app.tealspoon.core.Science
import app.tealspoon.core.Sex
import app.tealspoon.data.Bls
import app.tealspoon.data.Notify
import app.tealspoon.data.OffProduct
import app.tealspoon.data.OffResult
import app.tealspoon.data.Open
import app.tealspoon.data.OpenFoodFacts
import app.tealspoon.data.Source
import app.tealspoon.data.SportAnswer
import app.tealspoon.data.SportReminder
import app.tealspoon.ui.AskSheet
import app.tealspoon.ui.C
import app.tealspoon.ui.Chip
import app.tealspoon.ui.FoodPictures
import app.tealspoon.ui.Heading
import app.tealspoon.ui.Hint
import app.tealspoon.ui.I
import app.tealspoon.ui.LabelCard
import app.tealspoon.ui.LineButton
import app.tealspoon.ui.MainButton
import app.tealspoon.ui.Rule
import app.tealspoon.ui.T
import app.tealspoon.ui.Txt
import app.tealspoon.ui.rememberNotificationPermission
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.io.File
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class Check(val name: String, val ok: Boolean, val detail: String = "")

/** Hält Ereignisse, Abstürze und die Startdauer fest, damit sie sich mit "Protokoll teilen" verschicken lassen. */
object DebugTools {
    private var startMs = 0L
    private val events = ArrayDeque<String>()

    fun install(app: Application) {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { crashFile(app).writeText("${LocalDateTime.now()}, ${thread.name}\n${error.stackTraceToString()}") }
            before?.uncaughtException(thread, error)
        }
    }

    /** Vom Start des Prozesses bis zum ersten Bild. */
    fun started() {
        if (startMs == 0L) startMs = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
        log("App gestartet")
    }

    @Synchronized
    fun log(text: String) {
        Log.i("Tealspoon", text)
        events.addLast("${LocalTime.now().truncatedTo(ChronoUnit.SECONDS)} $text")
        while (events.size > 100) events.removeFirst()
    }

    @Synchronized
    private fun eventText() = events.joinToString("\n")

    private fun crashFile(context: Context) = File(context.filesDir, "letzter-absturz.txt")

    fun report(context: Context, checks: List<Check>, manual: Map<String, String>): String {
        // Nur Warnungen und eigene Meldungen. Die Kamera allein schreibt sonst Hunderte Zeilen.
        val log = runCatching {
            Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "150", "-v", "time", "*:W", "Tealspoon:I", "WM-WorkerWrapper:I")).inputStream.bufferedReader().readText()
        }.getOrDefault("nicht lesbar")
        val crash = crashFile(context).takeIf { it.exists() }?.readText() ?: "keiner"
        return buildString {
            appendLine("Tealspoon ${BuildConfig.VERSION_NAME} (Test)")
            appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
            appendLine("Startdauer: $startMs ms")
            appendLine("\nSelbsttest: " + if (checks.isEmpty()) "nicht gestartet" else "${checks.count { it.ok }} von ${checks.size} bestanden")
            checks.forEach { appendLine((if (it.ok) "OK: " else "FEHLER: ") + it.name + if (it.detail.isEmpty()) "" else " (${it.detail})") }
            appendLine("\nVon Hand:")
            MANUAL.forEach { appendLine("${manual[it.first] ?: "offen"}: ${it.first}") }
            appendLine("\nLetzter Absturz:\n$crash")
            appendLine("\nEreignisse:\n${eventText()}")
            appendLine("\nWarnungen:\n$log")
        }
    }

    val MANUAL = listOf(
        "Automatisches Backup in der Cloud" to "Oben auf dieser Seite „Ort wählen“ und Google Drive nehmen. Danach „Jetzt sichern“: Steht dort „Gesichert.“, und ist die Datei in Google Drive aktuell?",
        "Rezept im Chat" to "Rezept öffnen, oben teilen, „Als Rezeptdatei schicken“. Die Datei im Chat antippen: Bietet Tealspoon das Rezept zum Übernehmen an?",
        "Neue Version installieren" to "Sobald oben eine neue Version steht: „Herunterladen“ antippen und die Datei im Browser öffnen. Sind danach alle Daten noch da?",
        "Packungen mit der Kamera" to "Rezepte, Plus, „Nacheinander scannen“: drei Packungen hintereinander. Springt die Kamera schnell genug weiter?",
        "Eigenes Foto" to "Produkt öffnen, Bildsymbol, aufnehmen oder aus der Galerie wählen.",
        "Angebote im Browser" to "Produkt öffnen, Angebote, Begriff antippen. Zurück führt wieder in die Auswahl.",
        "Erinnerung antippen" to "Unten auslösen und die App verlassen. Tippen öffnet die Sportfrage, „Nein“ antwortet direkt.",
        "Einkaufsliste im Chat" to "Für morgen etwas eintragen, dann ganz unten Einkaufsliste, Liste teilen. An Notizen oder einen Chat schicken.",
        "Tabelle in Excel" to "Oben auf dieser Seite „Tagebuch für Excel speichern“ und die Datei öffnen. Umlaute und Kommas stimmen.",
    )

    /** Meldet jede Prüfung einzeln, damit man sieht, woran gerade gearbeitet wird. */
    suspend fun selfTest(context: Context, onStart: (String) -> Unit, onDone: (Check) -> Unit) {
        suspend fun check(name: String, block: suspend () -> String) {
            withContext(Dispatchers.Main) { onStart(name) }
            val r = withContext(Dispatchers.Default) { runCatching { block() }.getOrElse { (if (it is RobotError) it.message.orEmpty() else it.toString()).take(300) } }
            val c = Check(name, r == "ok" || r.startsWith("ok "), r.removePrefix("ok").trim())
            log("Selbsttest: ${if (c.ok) "OK" else "FEHLER"} ${c.name} ${c.detail}")
            withContext(Dispatchers.Main) { onDone(c) }
        }
        fun near(a: Double, b: Double) = abs(a - b) < 0.1
        fun ok(b: Boolean, error: String) = if (b) "ok" else error

        check("Berechnungen") {
            ok(near(Science.bmi(82.0, 178.0), 25.9) && near(Science.restingMifflin(Sex.MALE, 82.0, 178.0, 34), 1767.5) && near(Science.restingCunningham(82.0, 20.0), 1787.0), "Ergebnis weicht ab")
        }
        check("Lebensmittelliste und Suche") { val list = Bls(context); ok(list.search("tomaten").firstOrNull()?.name == "Tomate" && list.search("reis gekocht").firstOrNull()?.states == listOf("roh", "gekocht") && list.search("kartoffelsalat").isEmpty(), "falscher Treffer") }
        val api = OpenFoodFacts(AGENT)
        var product: OffProduct? = null
        check("Produktabfrage im Internet") {
            val r = api.product("4000540000108")
            product = (r as? OffResult.Found)?.product
            ok(product?.nutrition != null, r.toString().take(80))
        }
        check("Produktbild laden") {
            var found = false
            for (i in 1..3) { found = product?.imageUrl?.let { api.image(it) } != null; if (found) break; delay(3_000) }
            ok(found, "kein Bild")
        }
        check("Barcode erkennen") { ok(readBarcode("4000540000108") == "4000540000108", "nicht erkannt") }
        check("Lebensmittelbilder") {
            val missing = FoodIcons.names.filter { FoodPictures.get(context, it) == null }
            if (missing.isEmpty()) "ok ${FoodIcons.names.size} Bilder" else "fehlt: $missing"
        }
        check("Quartalsprüfung") { Demo.quarter(context.applicationContext) }
        check("Backup speichern und einspielen") { Demo.roundtrip(context.applicationContext) }
        check("Update von Version 0.1") { Demo.update(context.applicationContext) }
        check("Essensplan und Einkaufsliste") { Demo.shopping(context.applicationContext) }
        check("Suchbegriffe für Angebote") {
            val t = product?.let { p -> Offers.terms(p.name, p.brand, p.hints).map { it.text } }.orEmpty()
            if ("Haferflocken" in t) "ok ${t.joinToString()}" else "aus dem Barcode wurde $t"
        }
        check("Angebotsseite antwortet") {
            withContext(Dispatchers.IO) {
                val c = java.net.URL(Offers.url("Haferflocken")).openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 10_000; c.readTimeout = 10_000
                try { ok(c.responseCode == 200, "Antwort ${c.responseCode}") }
                catch (e: javax.net.ssl.SSLException) { if (Build.VERSION.SDK_INT < 29) "ok übersprungen, die Seite braucht den Browser" else throw e }  // Alte Android-Versionen können deren Verschlüsselung nur im Browser.
                finally { c.disconnect() }
            }
        }
        check("Tagebuch als Tabelle") { Demo.csv(context.applicationContext) }
        check("Prüfung im Hintergrund geplant") {
            val state = withContext(Dispatchers.IO) { WorkManager.getInstance(context).getWorkInfosForUniqueWork("check").get() }.map { it.state }
            ok(state.any { !it.isFinished }, "nicht geplant: $state")
        }
        check("Benachrichtigung") {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) "ok übersprungen, in Android nicht erlaubt"
            else {
                Notify.show(context, 99, "Selbsttest", "Verschwindet gleich wieder.", Open.SPORT)
                delay(800)
                val there = manager.activeNotifications.any { it.id == 99 }
                manager.cancel(99)
                ok(there, "nicht angezeigt")
            }
        }
        check("Keine Nutzungsdaten an Google") {
            val service = ComponentName(context, "com.google.android.datatransport.runtime.backends.TransportBackendDiscovery")
            @Suppress("DEPRECATION")
            ok(runCatching { context.packageManager.getServiceInfo(service, 0) }.isFailure, "Übertragung ist noch eingebaut")
        }
        check("Startdauer") { if (startMs in 1..10_000) "ok $startMs ms" else "$startMs ms" }
        Tour.run(context, ::check)
        check("Speicher") { "ok ${(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1_048_576} MB belegt" }
        check("Protokoll") { ok(report(context, emptyList(), emptyMap()).length > 200, "leer") }
    }
}

/** Erzeugt einen EAN-13 als Bild und liest ihn mit derselben Erkennung wie der Scanner. */
private suspend fun readBarcode(code: String): String? {
    val left = listOf("0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011")
    val parity = listOf("LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG", "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL")[code[0] - '0']
    fun flip(s: String) = s.map { if (it == '0') '1' else '0' }.joinToString("")
    val bits = "101" + (1..6).joinToString("") { i -> left[code[i] - '0'].let { if (parity[i - 1] == 'L') it else flip(it).reversed() } } + "01010" + (7..12).joinToString("") { flip(left[code[it] - '0']) } + "101"
    val bmp = Bitmap.createBitmap(1200, 600, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp).apply { drawColor(Color.WHITE) }
    val paint = Paint().apply { color = Color.BLACK }
    bits.forEachIndexed { i, b -> if (b == '1') canvas.drawRect(220f + i * 8, 120f, 228f + i * 8, 480f, paint) }
    val scanner = BarcodeScanning.getClient()
    return try {
        suspendCancellableCoroutine { c ->
            scanner.process(InputImage.fromBitmap(bmp, 0)).addOnSuccessListener { l -> c.resume(l.firstOrNull()?.rawValue) }.addOnFailureListener { e -> c.resumeWithException(e) }
        }
    } finally {
        scanner.close()
    }
}

/** Läuft unabhängig vom Bildschirm weiter, weil der Rundgang ein eigenes Fenster öffnet. */
object SelfTest {
    val checks = mutableStateListOf<Check>()
    var now by mutableStateOf<String?>(null)
    var finished by mutableStateOf(false)
    private val scope = MainScope()

    fun start(context: Context) {
        if (now != null) return
        checks.clear()
        finished = false
        now = "Start"
        val app = context.applicationContext
        scope.launch {
            DebugTools.selfTest(app, { now = it }, { checks += it })
            now = null
            finished = true
        }
    }
}

@Composable
fun DebugSection(vm: MainVm) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val permission = rememberNotificationPermission()
    val prefs = remember { context.getSharedPreferences("test", Context.MODE_PRIVATE) }
    val checks = SelfTest.checks
    val now = SelfTest.now
    val finished = SelfTest.finished
    val manual = remember { mutableStateMapOf<String, String>().apply { DebugTools.MANUAL.forEach { (n, _) -> prefs.getString(n, null)?.let { put(n, it) } } } }
    var note by remember { mutableStateOf("") }
    var details by remember { mutableStateOf(false) }
    var wipe by remember { mutableStateOf(false) }

    fun share() {
        scope.launch {
            val text = withContext(Dispatchers.IO) { DebugTools.report(context, checks.toList(), manual.toMap()) }
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Tealspoon Protokoll").putExtra(Intent.EXTRA_TEXT, text.take(90_000))
            context.startActivity(Intent.createChooser(send, "Protokoll teilen"))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("Testbereich")
        Txt("Nur in der Test-App. Der Selbsttest bedient die App etwa sechs Minuten lang selbst, mit Beispieldaten in einem eigenen Fenster. Zum Schluss stellt er kleine Bildschirme und große Schrift nach. Deine Daten rührt er nicht an. Bitte solange nicht tippen.", T.body, C.Body)

        val passed = checks.count { it.ok }
        // Nach dem Rundgang rollt das Ergebnis samt Teilen-Knopf von selbst ins Bild.
        val result = remember { BringIntoViewRequester() }
        LaunchedEffect(finished) { if (finished) { delay(400); result.bringIntoView(Rect(0f, 0f, 1f, 1_400f)) } }
        if (now != null || checks.isNotEmpty()) LabelCard(Modifier.bringIntoViewRequester(result)) {
            Txt(if (!finished) "Selbsttest läuft" else if (passed == checks.size) "Alles bestanden" else "${checks.size - passed} von ${checks.size} nicht bestanden", T.mid, C.Ink)
            Txt(if (!finished) "Prüfe: $now" else "$passed von ${checks.size} Prüfungen. Das Protokoll ist bereit zum Teilen.", T.small, C.InkSoft)
        }
        val row: @Composable (Check) -> Unit = { c -> Hint(c.name + if (c.detail.isEmpty()) "" else ": ${c.detail}", warn = !c.ok, icon = if (c.ok) I.Check else I.Warn) }
        // Fehlt die Erlaubnis für Kamera oder Hinweise, fragt Android jetzt danach. Ohne sie bleiben die Prüfungen dazu aus.
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { SelfTest.start(context) }
        val start = {
            val missing = (listOf(Manifest.permission.CAMERA) + if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList())
                .filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
            if (missing.isEmpty()) SelfTest.start(context) else ask.launch(missing.toTypedArray())
        }
        if (finished) {
            // Der Teilen-Knopf steht direkt unter dem Ergebnis. Fehler sind immer zu sehen, der Rest auf Wunsch.
            MainButton("Protokoll teilen", { share() }, Modifier.fillMaxWidth())
            checks.filter { !it.ok }.forEach { row(it) }
            LineButton(if (details) "Einzelheiten ausblenden" else "Einzelheiten anzeigen", { details = !details }, Modifier.fillMaxWidth(), color = C.Outline)
            if (details) checks.filter { it.ok }.forEach { row(it) }
            LineButton("Selbsttest wiederholen", start, Modifier.fillMaxWidth())
        } else {
            checks.forEach { row(it) }
            MainButton(if (now != null) "Selbsttest läuft" else "Selbsttest starten", start, Modifier.fillMaxWidth(), enabled = now == null)
            LineButton("Protokoll teilen", { share() }, Modifier.fillMaxWidth(), color = C.Outline, enabled = now == null)
        }

        Heading("Von Hand testen", modifier = Modifier.padding(top = 12.dp))
        DebugTools.MANUAL.forEach { (name, how) ->
            Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Txt(name, T.strong)
                Txt(how, T.small, C.Soft)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("klappt" to "Klappt", "PROBLEM" to "Problem").forEach { (value, label) ->
                        Chip(label, manual[name] == value, {
                            if (manual[name] == value) { manual.remove(name); prefs.edit().remove(name).apply() }
                            else { manual[name] = value; prefs.edit().putString(name, value).apply() }
                        })
                    }
                }
            }
            Rule()
        }

        Heading("Auslösen", modifier = Modifier.padding(top = 12.dp))
        LineButton("Sport-Erinnerung in 10 Sekunden", {
            permission()
            vm.answerSport(today(), SportAnswer.LATER)
            scope.launch {
                delay(1_000)
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "sport", ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<SportReminder>().setInitialDelay(10, TimeUnit.SECONDS).setInputData(workDataOf("day" to today())).build(),
                )
                note = "Die Benachrichtigung kommt gleich, auch wenn du die App verlässt."
            }
        }, Modifier.fillMaxWidth())
        LineButton("Einrichtung noch einmal zeigen", { vm.setup.value = true }, Modifier.fillMaxWidth())
        LineButton("Nachfrage zu deinen Angaben zeigen", {
            vm.saveProfile { it.copy(confirmedAt = today() - it.checkWeeks * 7) }
            note = if (vm.body.value.complete) "Die Nachfrage steht jetzt oben auf der Seite Heute." else "Trag zuerst unter Körper alle Angaben ein."
        }, Modifier.fillMaxWidth())
        LineButton("Quartalsprüfung an einem Produkt zeigen", {
            scope.launch {
                note = withContext(Dispatchers.Default) {
                    val p = vm.repo.dao.allProducts().firstOrNull { it.source == Source.OFF && it.pending == null && !it.archived }
                    if (p == null) "Scanne zuerst ein Produkt oder lade die Beispieldaten."
                    else {
                        val new: Nutrition = p.nutrition.copy(kcal = p.nutrition.kcal + 12, protein = p.nutrition.protein + 1.5)
                        vm.repo.dao.update(p.copy(pending = Json.encodeToString(new), checkedAt = System.currentTimeMillis()))
                        "„${p.name}“ ist jetzt unter Produkte als geändert markiert."
                    }
                }
            }
        }, Modifier.fillMaxWidth())
        LineButton("Beispieldaten laden", {
            scope.launch {
                note = withContext(Dispatchers.Default) {
                    val dao = vm.repo.dao
                    if (dao.allProducts().isEmpty() && dao.allDiary().isEmpty() && dao.allWeights().isEmpty()) { Demo.fill(vm.repo); "Beispieldaten geladen. Sie sind erfunden." }
                    else "Es sind schon Daten vorhanden. Lösche sie zuerst, dann lassen sich die Beispiele laden."
                }
            }
        }, Modifier.fillMaxWidth())
        LineButton("Alle Daten löschen", { wipe = true }, Modifier.fillMaxWidth(), color = C.Warn)
        if (note.isNotEmpty()) Hint(note)
    }
    if (wipe) AskSheet("Alle Daten löschen?", "Produkte, Rezepte, Tagebuch, Gewicht und Sport in der Test-App sind danach weg.", "Löschen", { wipe = false }) {
        wipe = false
        scope.launch {
            withContext(Dispatchers.IO) { vm.repo.db.clearAllTables(); vm.repo.imageDir.listFiles()?.forEach { it.delete() } }
            note = "Alles gelöscht."
        }
    }
}
