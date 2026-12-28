package app.tealspoon.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tealspoon.MainVm
import app.tealspoon.core.BackupRule
import app.tealspoon.data.DAY_MS
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clock = DateTimeFormatter.ofPattern("H:mm", Locale.GERMANY)

/** "heute um 14:20", "gestern um 9:05" oder "am 3.1.2027". */
private fun whenText(ms: Long): String {
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return when (t.toLocalDate()) {
        LocalDate.now() -> "heute um ${t.format(clock)}"
        LocalDate.now().minusDays(1) -> "gestern um ${t.format(clock)}"
        else -> "am ${dateText(ms)}"
    }
}

/** Erinnerung auf der Startseite: noch nie oder lange nicht gesichert, oder das automatische Backup klappt nicht. */
@Composable
fun BackupCard(vm: MainVm, go: (String) -> Unit) = Panel {
    val p = vm.prefs
    if (p.backupUri != null) {
        Heading("Das Backup klappt gerade nicht")
        Gap(4.dp)
        Txt("Zuletzt gesichert ${whenText(p.backupAt)}. Vielleicht wurde die Datei verschoben oder gelöscht.", T.body, C.Body)
    } else {
        Heading("Sichere deine Daten")
        Gap(4.dp)
        Txt("Dein Tagebuch liegt nur auf diesem Handy. Mit dem automatischen Backup liegt immer eine aktuelle Kopie in deiner Cloud, zum Beispiel in Google Drive.", T.body, C.Body)
    }
    Gap(12.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MainButton(if (p.backupUri != null) "Ansehen" else "Einrichten", { go("settings") }, Modifier.weight(1f))
        LineButton("Später", { p.backupHiddenUntil = System.currentTimeMillis() + 14 * DAY_MS }, Modifier.weight(1f), color = C.Outline)
    }
}

/** Einmal einen Ort wählen, danach sichert die App von selbst. */
@Composable
fun AutoBackupPart(vm: MainVm) {
    val changes by vm.prefs.changes.collectAsStateWithLifecycle()
    val busy by vm.saving.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.startAutoBackup(uri) { ok -> message = if (ok) null else "Dort lässt sich nicht automatisch speichern. Wähle einen anderen Ort." }
    }
    Column(Modifier.spot("backup"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("Automatisches Backup")
        key(changes) {
            val p = vm.prefs
            val uri = p.backupUri
            if (uri == null) {
                Txt("Alle Daten liegen nur auf diesem Gerät. Wähle einmal einen Ort in deiner Cloud. Danach sichert die App von selbst, im WLAN jeden Tag, an dem sich etwas geändert hat.", T.body, C.Body)
                MainButton(if (busy) "Sichert …" else "Ort wählen", { message = null; asking = true }, Modifier.fillMaxWidth(), enabled = !busy)
            } else {
                val cloud = BackupRule.cloud(Uri.parse(uri).authority)
                if (p.backupFailedAt > 0) Hint("Beim letzten Versuch ließ sich die Datei nicht schreiben. Tippe auf „Jetzt sichern“ oder schalte das Backup aus und wähle den Ort neu.", warn = true)
                Txt("Speicherort: ${cloud ?: "dieses Handy"}\nZuletzt gesichert ${whenText(p.backupAt)}", T.body, C.Body)
                if (cloud == null) Hint("Geht das Handy verloren, ist auch diese Datei weg. Besser ist ein Ort in der Cloud.", warn = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LineButton(if (busy) "Sichert …" else "Jetzt sichern", { message = null; vm.runAutoBackup { ok -> message = if (ok) "Gesichert." else null } }, Modifier.weight(1f), enabled = !busy)
                    LineButton("Ausschalten", { message = null; vm.stopAutoBackup() }, Modifier.weight(1f), color = C.Outline, enabled = !busy)
                }
            }
        }
        message?.let { Hint(it) }
    }
    if (asking) AskSheet(
        "Wohin mit dem Backup?",
        "Gleich öffnet sich die Dateiauswahl deines Handys. Tippe dort links oben auf das Menü, wähle Google Drive oder eine andere Cloud und dann „Speichern“. Die App sieht nur diese eine Datei.",
        "Weiter", { asking = false },
    ) { asking = false; pick.launch("Tealspoon-Backup.zip") }
}
