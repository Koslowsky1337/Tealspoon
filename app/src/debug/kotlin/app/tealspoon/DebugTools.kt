package app.tealspoon

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import app.tealspoon.data.OffResult
import app.tealspoon.data.OpenFoodFacts
import app.tealspoon.data.Source
import app.tealspoon.data.SportAnswer
import app.tealspoon.data.SportReminder
import app.tealspoon.ui.AskSheet
import app.tealspoon.ui.C
import app.tealspoon.ui.Heading
import app.tealspoon.ui.Hint
import app.tealspoon.ui.I
import app.tealspoon.ui.LineButton
import app.tealspoon.ui.MainButton
import app.tealspoon.ui.T
import app.tealspoon.ui.Txt
import app.tealspoon.ui.rememberNotificationPermission
import java.io.File
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Hält Abstürze und die Startdauer fest, damit sie sich mit "Protokoll teilen" verschicken lassen. */
object DebugTools {
    private var startMs = 0L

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
    }

    private fun crashFile(context: Context) = File(context.filesDir, "letzter-absturz.txt")

    fun report(context: Context, checks: String): String {
        val log = runCatching { Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "300", "-v", "time")).inputStream.bufferedReader().readText() }.getOrDefault("nicht lesbar")
        val crash = crashFile(context).takeIf { it.exists() }?.readText() ?: "keiner"
        return "Tealspoon ${BuildConfig.VERSION_NAME} (Test)\n${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n" +
            "Startdauer: $startMs ms\n\nSelbsttest:\n${checks.ifEmpty { "nicht gestartet" }}\n\nLetzter Absturz:\n$crash\n\nProtokoll:\n$log"
    }

    suspend fun selfTest(context: Context, vm: MainVm): String = withContext(Dispatchers.Default) {
        val lines = mutableListOf<String>()
        fun line(ok: Boolean, text: String) { lines += (if (ok) "OK: " else "FEHLER: ") + text }
        fun near(a: Double, b: Double) = abs(a - b) < 0.1

        line(near(Science.bmi(82.0, 178.0), 25.9) && near(Science.restingMifflin(Sex.MALE, 82.0, 178.0, 34), 1767.5) && near(Science.restingCunningham(82.0, 20.0), 1787.0), "Berechnungen")
        line(vm.repo.bls.search("tomaten").firstOrNull()?.name == "Tomate roh", "Lebensmittelliste und Suche")
        val api = OpenFoodFacts("Tealspoon/${BuildConfig.VERSION_NAME} (https://github.com/Koslowsky1337/Tealspoon)")
        val found = api.product("4000540000108")
        line(found is OffResult.Found && found.product.nutrition != null, "Produktabfrage im Internet" + if (found is OffResult.Found) "" else " ($found)")
        line((found as? OffResult.Found)?.product?.imageUrl?.let { api.image(it) } != null, "Produktbild laden")
        val backup = Demo.roundtrip(context.applicationContext)
        line(backup == "ok", "Backup speichern und einspielen" + if (backup == "ok") "" else " ($backup)")
        line(startMs in 1..5000, "Startdauer $startMs ms")
        lines.joinToString("\n")
    }
}

@Composable
fun DebugSection(vm: MainVm) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val permission = rememberNotificationPermission()
    var checks by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var wipe by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("Testbereich")
        Txt("Nur in der Test-App. Die Beispieldaten sind erfunden.", T.body, C.Body)
        MainButton(if (busy) "Selbsttest läuft" else "Selbsttest starten", {
            busy = true
            scope.launch { checks = runCatching { DebugTools.selfTest(context, vm) }.getOrElse { "FEHLER: $it" }; busy = false }
        }, Modifier.fillMaxWidth(), enabled = !busy)
        checks.lines().filter { it.isNotEmpty() }.forEach { l -> Hint(l.substringAfter(": "), warn = l.startsWith("FEHLER"), icon = if (l.startsWith("OK")) I.Check else I.Warn) }

        LineButton("Beispieldaten laden", {
            scope.launch {
                note = withContext(Dispatchers.Default) {
                    val dao = vm.repo.dao
                    if (dao.allProducts().isEmpty() && dao.allDiary().isEmpty() && dao.allWeights().isEmpty()) { Demo.fill(vm.repo); "Beispieldaten geladen." }
                    else "Es sind schon Daten vorhanden. Lösche sie zuerst, dann lassen sich die Beispiele laden."
                }
            }
        }, Modifier.fillMaxWidth())
        LineButton("Quartalsprüfung simulieren", {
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
        LineButton("Sport-Erinnerung in 10 Sekunden", {
            permission()
            vm.answerSport(today(), SportAnswer.LATER)
            scope.launch {
                kotlinx.coroutines.delay(1_000)
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "sport", ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<SportReminder>().setInitialDelay(10, TimeUnit.SECONDS).setInputData(workDataOf("day" to today())).build(),
                )
                note = "Die Sportfrage steht auf „Später“. Die Benachrichtigung kommt gleich, auch wenn du die App verlässt."
            }
        }, Modifier.fillMaxWidth())
        if (note.isNotEmpty()) Hint(note)
        LineButton("Protokoll teilen", {
            scope.launch {
                val text = withContext(Dispatchers.IO) { DebugTools.report(context, checks) }
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Tealspoon Protokoll").putExtra(Intent.EXTRA_TEXT, text.takeLast(90_000))
                context.startActivity(Intent.createChooser(send, "Protokoll teilen"))
            }
        }, Modifier.fillMaxWidth(), color = C.Outline)
        LineButton("Alle Daten löschen", { wipe = true }, Modifier.fillMaxWidth(), color = C.Warn)
    }
    if (wipe) AskSheet("Alle Daten löschen?", "Produkte, Rezepte, Tagebuch, Gewicht und Sport in der Test-App sind danach weg.", "Löschen", { wipe = false }) {
        wipe = false
        scope.launch {
            withContext(Dispatchers.IO) { vm.repo.db.clearAllTables(); vm.repo.imageDir.listFiles()?.forEach { it.delete() } }
            note = "Alles gelöscht."
        }
    }
}
