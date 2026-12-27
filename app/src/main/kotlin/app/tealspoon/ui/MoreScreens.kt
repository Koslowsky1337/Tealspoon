package app.tealspoon.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tealspoon.BuildConfig
import app.tealspoon.DebugSection
import app.tealspoon.MainVm
import app.tealspoon.core.Achievements
import java.time.LocalDate

private fun groupIcon(group: String): ImageVector = when (group) {
    "Dranbleiben" -> I.Flame
    "Vorrat" -> I.Box
    "Küche" -> I.Pot
    "Bewegung" -> I.Run
    else -> I.Scale
}

@Composable
fun AchievementsScreen(vm: MainVm, back: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val unlocked by vm.unlocked.collectAsStateWithLifecycle()
    val at = unlocked.associate { it.id to it.at }
    Column(Modifier.fillMaxSize()) {
        TopLine("Erfolge", back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            LabelCard {
                Txt("${at.size} von ${Achievements.all.size}", T.big, C.Ink)
                Gap(8.dp)
                Bar(at.size / Achievements.all.size.toFloat(), C.Ink, track = C.LabelEmpty)
            }
            Achievements.all.groupBy { it.group }.forEach { (group, list) ->
                Column {
                    Heading(group)
                    Gap(6.dp)
                    Rule(C.LineStrong)
                    list.forEach { a ->
                        val date = at[a.id]
                        val value = a.progress(stats).coerceAtMost(a.goal)
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(Modifier.size(46.dp).clip(CircleShape).background(if (date != null) C.Teal else C.Surface), contentAlignment = Alignment.Center) {
                                Icon(groupIcon(group), null, tint = if (date != null) C.Ink else C.Soft, modifier = Modifier.size(24.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Txt(a.title, T.strong)
                                Txt(a.text, T.small, C.Soft)
                                if (date == null && a.goal > 1) { Gap(7.dp); Bar(value / a.goal.toFloat(), C.Leaf, height = 6.dp) }
                            }
                            Txt(if (date != null) dateText(date) else if (a.goal > 1) "$value von ${a.goal}" else "", T.small, if (date != null) C.Teal else C.Soft)
                        }
                        Rule()
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: MainVm, back: () -> Unit, go: (String) -> Unit) {
    val check by vm.check.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf<String?>(null) }
    var restore by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.writeBackup(uri) { message = if (it) "Backup gespeichert." else "Das Backup konnte nicht gespeichert werden. Wähle einen anderen Ordner." }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.readBackup(uri) { message = if (it) "Backup eingespielt." else "Diese Datei ist kein Tealspoon-Backup. Deine Daten sind unverändert." }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.writeCsv(uri) { message = if (it) "Tagebuch gespeichert." else "Die Datei konnte nicht gespeichert werden. Wähle einen anderen Ordner." }
    }
    Column(Modifier.fillMaxSize()) {
        TopLine("Einstellungen", back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(26.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Backup")
                Txt("Alle Daten liegen nur auf diesem Gerät. Speichere ab und zu ein Backup, zum Beispiel in deiner Cloud.", T.body, C.Body)
                MainButton("Backup speichern", { message = null; save.launch("Tealspoon-Backup-${LocalDate.now()}.zip") }, Modifier.fillMaxWidth())
                LineButton("Backup einspielen", { message = null; restore = true }, Modifier.fillMaxWidth())
                LineButton("Tagebuch als Tabelle (CSV)", { message = null; csv.launch("Tealspoon-Tagebuch-${LocalDate.now()}.csv") }, Modifier.fillMaxWidth(), color = C.Outline)
                message?.let { Hint(it) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Produkte prüfen")
                Txt("Alle 90 Tage vergleicht die App jedes gescannte Produkt mit der Datenbank, im WLAN und im Hintergrund.", T.body, C.Body)
                LineButton(if (check.running) "Prüfe ${check.done + 1} von ${check.total.coerceAtLeast(1)}" else "Jetzt alle prüfen", { vm.checkNow() }, Modifier.fillMaxWidth(), enabled = !check.running)
                if (check.running) Txt("Das dauert etwa 5 Sekunden pro Produkt. Lass die App solange offen.", T.small, C.Soft)
                check.message?.let { Hint(it) }
            }
            DebugSection(vm)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Über Tealspoon")
                LineButton("So wird gerechnet", { go("science") }, Modifier.fillMaxWidth(), color = C.Outline)
                Txt("Version ${BuildConfig.VERSION_NAME}", T.small, C.Soft)
            }
        }
    }
    if (restore) AskSheet("Backup einspielen?", "Das Backup ersetzt alles, was jetzt in der App steht.", "Datei wählen", { restore = false }) { restore = false; load.launch(arrayOf("application/zip", "application/octet-stream")) }
}

private data class Src(val title: String, val text: String, val source: String, val url: String)

private val sources = listOf(
    Src("BMI", "Gewicht in kg geteilt durch die Größe in m zum Quadrat. Einteilung der WHO für Erwachsene.", "S3-Leitlinie Adipositas, AWMF 050-001, 2024", "https://register.awmf.org/de/leitlinien/detail/050-001"),
    Src("Grundumsatz ohne Körperfettanteil", "Männer: 10 × kg + 6,25 × cm − 5 × Alter + 5. Frauen: dasselbe mit − 161 statt + 5. In einer Übersichtsarbeit von 2005 die zuverlässigste von vier verbreiteten Formeln.", "Mifflin, St Jeor u. a., Am J Clin Nutr 1990; Frankenfield u. a., J Am Diet Assoc 2005", "https://pubmed.ncbi.nlm.nih.gov/2305711/"),
    Src("Grundumsatz mit Körperfettanteil", "370 + 21,6 × fettfreie Masse in kg.", "Cunningham, Am J Clin Nutr 1991", "https://doi.org/10.1093/ajcn/54.6.963"),
    Src("Körperfett mit Maßband", "Aus Hals, Bauch oder Taille, Hüfte und Größe. Standardfehler bei Männern 3,5 Prozentpunkte.", "Hodgdon und Beckett, Naval Health Research Center, 1984", "https://apps.dtic.mil/sti/pdfs/ADA143890.pdf"),
    Src("Bedarf im Alltag", "Grundumsatz mal PAL-Wert: 1,2 fast nur liegen, 1,4 sitzen, 1,6 sitzen und gehen, 1,8 stehen und gehen, 2,2 schwere Arbeit. Sport zählt die App extra, damit nichts doppelt zählt.", "Deutsche Gesellschaft für Ernährung, Referenzwerte Energie", "https://www.dge.de/gesunde-ernaehrung/faq/energiezufuhr/"),
    Src("Sport", "(MET − 1) × kg × Stunden. Der abgezogene Teil ist der Ruheverbrauch, der schon im Bedarf steckt. Die MET-Werte gelten für 19 bis 59 Jahre und sind Durchschnittswerte.", "2024 Adult Compendium of Physical Activities, Herrmann u. a., J Sport Health Sci 2024", "https://pacompendium.com/"),
    Src("Eiweiß", "0,8 g pro kg, ab 65 Jahren 1,0 g. Bei Übergewicht zählt das Gewicht, das einem BMI von 22 entspricht. Für Training ab 5 Stunden pro Woche 1,2 bis 2,0 g.", "Deutsche Gesellschaft für Ernährung, FAQ Protein 2021 und Positionspapier Proteinzufuhr im Sport 2020", "https://www.dge.de/fileadmin/dok/gesunde-ernaehrung/faq/DGE-FAQ-Protein-2021.pdf"),
    Src("Abnehmen", "500 kcal unter dem Bedarf. Die Leitlinie nennt 500 bis 600 kcal oder ein persönlich festgelegtes Defizit. Nie unter dem Grundumsatz: Das ist eine Vorsichtsgrenze der App, kein Studienwert.", "S3-Leitlinie Adipositas, AWMF 050-001, 2024", "https://register.awmf.org/de/leitlinien/detail/050-001"),
    Src("Prüfung der Nährwerte", "Brennwert = 4 × Eiweiß + 4 × Kohlenhydrate + 9 × Fett + 2 × Ballaststoffe. Weicht die Packung stark ab, zeigt die App einen Hinweis.", "EU-Verordnung 1169/2011, Anhang XIV", "https://eur-lex.europa.eu/legal-content/DE/TXT/?uri=CELEX:32011R1169"),
    Src("Gewichtsverlauf", "Ausgleichsgerade durch deine eigenen Messungen der letzten sechs Wochen. Keine Faustformel wie 7.000 kcal pro Kilo.", "Methode der kleinsten Quadrate", ""),
)

private val data = listOf(
    Src("Gescannte Produkte", "Daten unter der Open Database License, Bilder unter CC BY-SA. Freiwillige pflegen die Angaben, Fehler sind möglich.", "Open Food Facts", "https://world.openfoodfacts.org"),
    Src("Allgemeine Lebensmittel", "7.140 Lebensmittel und Gerichte. Bilder gibt es dort nicht, die App zeigt Symbole.", "Bundeslebensmittelschlüssel 4.0, Max Rubner-Institut, 2025", "https://blsdb.de"),
    Src("Schrift", "Barlow von Jeremy Tribby, SIL Open Font License.", "The Barlow Project Authors", "https://github.com/jpt/barlow"),
)

@Composable
fun ScienceScreen(back: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopLine("So wird gerechnet", back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Txt("Alle Werte sind Schätzungen für gesunde Erwachsene. Der tatsächliche Grundumsatz weicht bei etwa jedem vierten Menschen um mehr als 10 % ab. In Schwangerschaft und Stillzeit und bei Krankheiten gelten andere Werte, frag dann bitte deine Ärztin oder deinen Arzt.", T.body, C.Body)
            sources.forEach { Source(it) }
            Heading("Daten", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
            data.forEach { Source(it) }
        }
    }
}

@Composable
private fun Source(s: Src) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Heading(s.title)
        Txt(s.text, T.body, C.Body)
        if (s.url.isEmpty()) Txt(s.source, T.small, C.Soft)
        else Txt(s.source, T.small, C.Teal, Modifier.clip(Corner).clickable(onClickLabel = "Quelle öffnen") {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, s.url.toUri())) }
        }.padding(vertical = 6.dp))
    }
}
