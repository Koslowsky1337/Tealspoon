package app.tealspoon

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.tealspoon.core.Nutrition
import app.tealspoon.core.Science
import app.tealspoon.core.Sex
import app.tealspoon.data.OffProduct
import app.tealspoon.data.OffResult
import app.tealspoon.data.OpenFoodFacts
import app.tealspoon.data.Source
import app.tealspoon.data.SportAnswer
import app.tealspoon.data.SportReminder
import app.tealspoon.ui.AskSheet
import app.tealspoon.ui.C
import app.tealspoon.ui.Chip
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
import java.io.File
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
        "Barcode mit der Kamera" to "Eine Packung scannen, Name, Bild und Werte vergleichen.",
        "Eigenes Foto" to "Produkt öffnen, Kamerasymbol, aufnehmen oder aus der Galerie wählen.",
        "Erinnerung antippen" to "Unten auslösen. Tippen öffnet die Sportfrage, „Nein“ antwortet direkt.",
        "Einkaufsliste teilen" to "Für morgen etwas planen, dann Woche und Einkaufsliste öffnen. An Notizen oder einen Chat schicken.",
        "Backup als Datei" to "Oben speichern, einen Eintrag löschen, wieder einspielen.",
        "Tabelle in Excel" to "Oben als CSV speichern und öffnen. Umlaute und Kommas stimmen.",
    )

    /** Meldet jede Prüfung einzeln, damit man sieht, woran gerade gearbeitet wird. */
    suspend fun selfTest(context: Context, vm: MainVm, onStart: (String) -> Unit, onDone: (Check) -> Unit) {
        suspend fun check(name: String, block: suspend () -> String) {
            withContext(Dispatchers.Main) { onStart(name) }
            val r = withContext(Dispatchers.Default) { runCatching { block() }.getOrElse { it.toString().take(160) } }
            val c = Check(name, r == "ok" || r.startsWith("ok "), r.removePrefix("ok").trim())
            log("Selbsttest: ${if (c.ok) "OK" else "FEHLER"} ${c.name} ${c.detail}")
            withContext(Dispatchers.Main) { onDone(c) }
        }
        fun near(a: Double, b: Double) = abs(a - b) < 0.1
        fun ok(b: Boolean, error: String) = if (b) "ok" else error

        check("Berechnungen") {
            ok(near(Science.bmi(82.0, 178.0), 25.9) && near(Science.restingMifflin(Sex.MALE, 82.0, 178.0, 34), 1767.5) && near(Science.restingCunningham(82.0, 20.0), 1787.0), "Ergebnis weicht ab")
        }
        check("Lebensmittelliste und Suche") { ok(vm.repo.bls.search("tomaten").firstOrNull()?.name == "Tomate roh", "falscher Treffer") }
        val api = OpenFoodFacts("Tealspoon/${BuildConfig.VERSION_NAME} (https://github.com/Koslowsky1337/Tealspoon)")
        var product: OffProduct? = null
        check("Produktabfrage im Internet") {
            val r = api.product("4000540000108")
            product = (r as? OffResult.Found)?.product
            ok(product?.nutrition != null, r.toString().take(80))
        }
        check("Produktbild laden") { ok(product?.imageUrl?.let { api.image(it) } != null, "kein Bild") }
        check("Quartalsprüfung") { Demo.quarter(context.applicationContext) }
        check("Backup speichern und einspielen") { Demo.roundtrip(context.applicationContext) }
        check("Update von Version 0.1") { Demo.update(context.applicationContext) }
        check("Essensplan und Einkaufsliste") { Demo.shopping(context.applicationContext) }
        check("Tagebuch als Tabelle") { Demo.csv(context.applicationContext) }
        check("Keine Nutzungsdaten an Google") {
            val service = ComponentName(context, "com.google.android.datatransport.runtime.backends.TransportBackendDiscovery")
            @Suppress("DEPRECATION")
            ok(runCatching { context.packageManager.getServiceInfo(service, 0) }.isFailure, "Übertragung ist noch eingebaut")
        }
        check("Startdauer") { if (startMs in 1..10_000) "ok $startMs ms" else "$startMs ms" }
        check("Protokoll") { ok(report(context, emptyList(), emptyMap()).length > 200, "leer") }
    }
}

@Composable
fun DebugSection(vm: MainVm) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val permission = rememberNotificationPermission()
    val prefs = remember { context.getSharedPreferences("test", Context.MODE_PRIVATE) }
    val checks = remember { mutableStateListOf<Check>() }
    val manual = remember { mutableStateMapOf<String, String>().apply { DebugTools.MANUAL.forEach { (n, _) -> prefs.getString(n, null)?.let { put(n, it) } } } }
    var now by remember { mutableStateOf<String?>(null) }
    var finished by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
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
        Txt("Nur in der Test-App. Der Selbsttest rührt deine Daten nicht an.", T.body, C.Body)

        val passed = checks.count { it.ok }
        if (now != null || checks.isNotEmpty()) LabelCard {
            Txt(if (!finished) "Selbsttest läuft" else if (passed == checks.size) "Alles bestanden" else "${checks.size - passed} von ${checks.size} nicht bestanden", T.mid, C.Ink)
            Txt(if (!finished) "Prüfe: $now" else "$passed von ${checks.size} Prüfungen. Das Protokoll ist bereit zum Teilen.", T.small, C.InkSoft)
        }
        checks.forEach { c -> Hint(c.name + if (c.detail.isEmpty()) "" else ": ${c.detail}", warn = !c.ok, icon = if (c.ok) I.Check else I.Warn) }
        val start = {
            checks.clear()
            finished = false
            now = "Start"
            scope.launch {
                DebugTools.selfTest(context, vm, { now = it }, { checks += it })
                now = null
                finished = true
            }
            Unit
        }
        if (finished) {
            MainButton("Protokoll teilen", { share() }, Modifier.fillMaxWidth())
            LineButton("Selbsttest wiederholen", start, Modifier.fillMaxWidth())
        } else {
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
