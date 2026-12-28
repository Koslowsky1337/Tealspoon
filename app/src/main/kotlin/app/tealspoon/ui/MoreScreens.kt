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
import app.tealspoon.core.Science
import app.tealspoon.today
import java.time.LocalDate

private fun groupIcon(group: String): ImageVector = when (group) {
    "Dranbleiben" -> I.Flame
    "Vorrat" -> I.Box
    "Küche" -> I.Pot
    "Planung" -> I.Today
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
                            val state = if (date != null) dateText(date) else if (a.goal > 1) "$value von ${a.goal}" else ""
                            val beside = roomy()
                            Column(Modifier.weight(1f)) {
                                Txt(a.title, T.strong)
                                Txt(a.text, T.small, C.Soft)
                                if (!beside && state.isNotEmpty()) Txt(state, T.small, if (date != null) C.Teal else C.Soft)
                                if (date == null && a.goal > 1) { Gap(7.dp); Bar(value / a.goal.toFloat(), C.Leaf, height = 6.dp) }
                            }
                            if (beside) Txt(state, T.small, if (date != null) C.Teal else C.Soft)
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
    val body by vm.body.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf<String?>(null) }
    var restore by remember { mutableStateOf(false) }
    val update by vm.update.collectAsStateWithLifecycle()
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
            AutoBackupPart(vm)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Backup und Tabelle")
                LineButton("Backup speichern", { message = null; save.launch("Tealspoon-Backup-${LocalDate.now()}.zip") }, Modifier.fillMaxWidth())
                LineButton("Backup einspielen", { message = null; restore = true }, Modifier.fillMaxWidth())
                LineButton("Tagebuch für Excel speichern", { message = null; csv.launch("Tealspoon-Tagebuch-${LocalDate.now()}.csv") }, Modifier.fillMaxWidth(), color = C.Outline)
                message?.let { Hint(it) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Deine Angaben")
                Txt("So oft fragt die App, ob Gewicht, Alltag und Ziel noch stimmen.", T.body, C.Body)
                val weeks = listOf(2, 3, 4)
                Segments(weeks.map { "$it Wochen" }, weeks.indexOf(body.profile.checkWeeks), { i -> vm.saveProfile { it.copy(checkWeeks = weeks[i]) } })
                LineButton("Angaben ändern", { go("body/0") }, Modifier.fillMaxWidth())
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Produkte prüfen")
                Txt("Alle 90 Tage vergleicht die App jedes gescannte Produkt mit der Datenbank, im WLAN und im Hintergrund.", T.body, C.Body)
                LineButton(if (check.running) "Prüfe ${check.done + 1} von ${check.total.coerceAtLeast(1)}" else "Jetzt alle prüfen", { vm.checkNow() }, Modifier.fillMaxWidth(), enabled = !check.running)
                if (check.running) Txt("Das dauert etwa 5 Sekunden pro Produkt. Lass die App solange offen.", T.small, C.Soft)
                check.message?.let { Hint(it) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading(update.found?.let { "Neue Version ${it.version}" } ?: "Neue Versionen")
                UpdatePart(vm, update)
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Über Tealspoon")
                LineButton("So geht's", { go("help") }, Modifier.fillMaxWidth())
                LineButton("So wird gerechnet", { go("science") }, Modifier.fillMaxWidth(), color = C.Outline)
                LineButton("Lizenzen und Datenquellen", { go("licenses") }, Modifier.fillMaxWidth(), color = C.Outline)
                Txt("Tealspoon hilft beim Mitzählen und Lernen. Die App ist kein Medizinprodukt und ersetzt keinen ärztlichen Rat.", T.small, C.Soft)
                Txt("Version ${BuildConfig.VERSION_NAME}\n$COPYRIGHT", T.small, C.Soft)
            }
            DebugSection(vm)
        }
    }
    if (restore) AskSheet("Backup einspielen?", "Das Backup ersetzt alles, was jetzt in der App steht.", "Datei wählen", { restore = false }) { restore = false; load.launch(arrayOf("application/zip", "application/octet-stream")) }
}

private data class Src(val title: String, val text: String, val source: String, val url: String)

private val sources = listOf(
    Src("BMI", "Gewicht in kg geteilt durch die Größe in m zum Quadrat. Einteilung der WHO für Erwachsene. Er dient zur groben Orientierung und unterscheidet nicht zwischen Muskeln und Fett.", "S3-Leitlinie Adipositas, AWMF 050-001, 2024", "https://register.awmf.org/de/leitlinien/detail/050-001"),
    Src("Taille zu Größe", "Taillenumfang geteilt durch Größe. 0,4 bis 0,49 ist im grünen Bereich, ab 0,5 steigt das Risiko, ab 0,6 deutlich. Gilt bei einem BMI unter 35. Fachleute empfehlen seit 2025, den BMI immer um so ein Maß zu ergänzen.", "NICE NG246, 2025; Lancet-Kommission Adipositas, 2025", "https://pubmed.ncbi.nlm.nih.gov/39824205/"),
    Src("Grundumsatz ohne Körperfettanteil", "Männer: 10 × kg + 6,25 × cm − 5 × Alter + 5. Frauen: dasselbe mit − 161 statt + 5. In einer Übersichtsarbeit von 2005 die zuverlässigste von vier verbreiteten Formeln. Neuere Vergleiche bis 2025 bestätigen das.", "Mifflin, St Jeor u. a., Am J Clin Nutr 1990; Frankenfield u. a., J Am Diet Assoc 2005", "https://pubmed.ncbi.nlm.nih.gov/2305711/"),
    Src("Grundumsatz mit Körperfettanteil", "370 + 21,6 × fettfreie Masse in kg.", "Cunningham, Am J Clin Nutr 1991", "https://doi.org/10.1093/ajcn/54.6.963"),
    Src("Körperfett mit Maßband", "Aus Hals, Bauch oder Taille, Hüfte und Größe. Standardfehler bei Männern 3,5 Prozentpunkte.", "Hodgdon und Beckett, Naval Health Research Center, 1984", "https://apps.dtic.mil/sti/pdfs/ADA143890.pdf"),
    Src("Bedarf im Alltag", "Grundumsatz mal PAL-Wert: 1,2 fast nur liegen, 1,4 sitzen, 1,6 sitzen und gehen, 1,8 stehen und gehen, 2,2 schwere Arbeit. Sport zählt die App extra, damit nichts doppelt zählt.", "Deutsche Gesellschaft für Ernährung, Referenzwerte Energie", "https://www.dge.de/gesunde-ernaehrung/faq/energiezufuhr/"),
    Src("Sport", "(MET − 1) × kg × Stunden. Der abgezogene Teil ist der Ruheverbrauch, der schon im Bedarf steckt. Die MET-Werte gelten für 19 bis 59 Jahre und sind Durchschnittswerte.", "2024 Adult Compendium of Physical Activities, Herrmann u. a., J Sport Health Sci 2024", "https://pacompendium.com/"),
    Src("Aktive Minuten", "Empfohlen sind 150 bis 300 Minuten mäßige oder 75 bis 150 Minuten anstrengende Ausdauer pro Woche, dazu Krafttraining an mindestens zwei Tagen. Mäßig heißt 3 bis unter 6 MET, ab 6 MET zählt die App doppelt.", "WHO guidelines on physical activity and sedentary behaviour, 2020", "https://www.who.int/publications/i/item/9789240015128"),
    Src("Eiweiß", "0,8 g pro kg, ab 65 Jahren 1,0 g. Bei Übergewicht zählt das Gewicht, das einem BMI von 22 entspricht. Für Training ab 5 Stunden pro Woche 1,2 bis 2,0 g. Die DGE hat den Wert im Januar 2026 bestätigt, die USA empfehlen seitdem 1,2 bis 1,6 g.", "Deutsche Gesellschaft für Ernährung, FAQ Protein 2021 und Positionspapier Proteinzufuhr im Sport 2020", "https://www.dge.de/fileadmin/dok/gesunde-ernaehrung/faq/DGE-FAQ-Protein-2021.pdf"),
    Src("Eiweiß beim Abnehmen", "Auf Wunsch 1,3 g pro kg tatsächliches Gewicht. Eine Auswertung kontrollierter Studien fand ab dieser Menge Vorteile für die Muskeln und unter 1,0 g mehr Muskelverlust. Über BMI 30 rechnet die App mit dem Gewicht bei BMI 30.", "Clinical Nutrition ESPEN 63, 2024", "https://pubmed.ncbi.nlm.nih.gov/39002131/"),
    Src("Verbrauch aus deinen Einträgen", "Gegessene Kalorien minus Energie der Gewichtsänderung, mit 7.700 kcal pro kg. Erscheint unter Körper, sobald es in den letzten vier Wochen 21 Tage mit Einträgen und vier Messungen über mindestens drei Wochen gibt. Das Prinzip ist an Messungen geprüft, setzt aber vollständige Einträge voraus.", "Hall, Int J Obes 2008; Sanghvi u. a., Am J Clin Nutr 2015", "https://doi.org/10.3945/ajcn.115.111070"),
    Src("Nährstoffe", "Fett höchstens 30 %, gesättigte Fette höchstens 10 % und Kohlenhydrate etwa 50 % der Energie, mindestens 30 g Ballaststoffe, höchstens 6 g Salz.", "DGE/ÖGE-Referenzwerte, 3. Auflage 2025; WHO 2023", "https://www.dge.de/gesunde-ernaehrung/faq/referenzwerte/"),
    Src("Abnehmen", "500 kcal unter dem Bedarf. Die Leitlinie nennt 500 bis 600 kcal oder ein persönlich festgelegtes Defizit. Nie unter dem Grundumsatz: Das ist eine Vorsichtsgrenze der App, kein Studienwert.", "S3-Leitlinie Adipositas, AWMF 050-001, 2024", "https://register.awmf.org/de/leitlinien/detail/050-001"),
    Src("Prüfung der Nährwerte", "Brennwert = 4 × Eiweiß + 4 × Kohlenhydrate + 9 × Fett + 2 × Ballaststoffe. Weicht die Packung stark ab, zeigt die App einen Hinweis.", "EU-Verordnung 1169/2011, Anhang XIV", "https://eur-lex.europa.eu/legal-content/DE/TXT/?uri=CELEX:32011R1169"),
    Src("Gewichtsverlauf", "Ausgleichsgerade durch deine eigenen Messungen der letzten sechs Wochen. Keine Faustformel wie 7.000 kcal pro Kilo.", "Methode der kleinsten Quadrate", ""),
)

private val data = listOf(
    Src("Gescannte Produkte", "Daten unter der Open Database License, Bilder unter CC BY-SA. Freiwillige pflegen die Angaben, Fehler sind möglich.", "Open Food Facts", "https://world.openfoodfacts.org"),
    Src("Allgemeine Lebensmittel", "Rund 3.000 Zutaten und fertige Produkte mit den Nährwerten aus dem Original. Gerichte und Doppeltes haben wir weggelassen und die Namen vereinfacht. Fotos gibt es dort nicht, die App zeigt passende Bildchen.", "Bundeslebensmittelschlüssel 4.0, Max Rubner-Institut, 2025", "https://blsdb.de"),
    Src("Angebote", "Der Knopf „Angebote“ öffnet eine fremde Seite im Browser und übergibt nur den Suchbegriff. Tealspoon arbeitet nicht mit ihr zusammen und bekommt nichts dafür.", "marktguru Deutschland GmbH", "https://www.marktguru.de"),
    Src("Neue Versionen", "Bei jedem Öffnen fragt die App bei GitHub nach, ob es eine neue Version gibt. GitHub sieht dabei wie bei jedem Aufruf die IP-Adresse, aber keine Daten aus der App.", "Tealspoon auf GitHub", "https://github.com/Koslowsky1337/Tealspoon/releases"),
)

@Composable
fun ScienceScreen(vm: MainVm, back: () -> Unit) {
    val body by vm.body.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopLine("So wird gerechnet", back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Txt("Alle Werte sind Schätzungen für gesunde Erwachsene. Der tatsächliche Grundumsatz weicht bei etwa jedem vierten Menschen um mehr als 10 % ab. In Schwangerschaft und Stillzeit und bei Krankheiten gelten andere Werte, frag dann bitte deine Ärztin oder deinen Arzt.", T.body, C.Body)
            val plan = body.planFor(today())
            val sex = body.profile.sex
            val age = body.ageOn(today())
            val height = body.profile.heightCm
            val kg = body.currentKg
            if (plan != null && plan.adult && sex != null && age != null && height != null && kg != null) {
                val other = Science.totalNationalAcademies(sex, age, height, kg, body.profile.pal.factor)
                val percent = (other / plan.everyday - 1) * 100
                LabelCard {
                    Txt("Gegenprobe mit deinen Werten", T.h2, C.Ink)
                    Gap(4.dp)
                    Txt("Tealspoon: ${fmt(plan.everyday)} kcal im Alltag. US-Formel von 2023: ${fmt(other)} kcal, " + (if (kotlin.math.abs(percent) < 1) "praktisch gleich." else "${fmt(kotlin.math.abs(percent))} % ${if (percent > 0) "mehr" else "weniger"}.") +
                        " Unterschiede bis etwa 15 % sind bei solchen Formeln normal. Am meisten sagt dir dein Gewichtsverlauf.", T.body, C.Ink)
                }
            }
            sources.forEach { Source(it) }
        }
    }
}

const val COPYRIGHT = "© 2026 Koslowsky"

private const val APACHE = "licenses/apache-2.0.txt"
private const val OFL = "licenses/ofl-barlow.txt"

/** Name, Rechteinhaber, Lizenz und ihr mitgelieferter Text. */
private data class Part(val name: String, val owner: String, val license: String, val file: String? = null, val url: String? = null)

private val parts = listOf(
    Part("AndroidX: Jetpack Compose, Room, WorkManager, CameraX, Navigation, Lifecycle", "The Android Open Source Project", "Apache License 2.0", APACHE),
    Part("Kotlin, kotlinx.coroutines, kotlinx.serialization", "JetBrains s.r.o. und Mitwirkende", "Apache License 2.0", APACHE),
    Part("Guava ListenableFuture", "The Guava Authors", "Apache License 2.0", APACHE),
    Part("ML Kit Barcode Scanning", "Google. Die Erkennung läuft nur auf dem Gerät.", "ML Kit Terms of Service", url = "https://developers.google.com/ml-kit/terms"),
    Part("Fluent Emoji, die Lebensmittelbilder", "Microsoft Corporation", "MIT License", "licenses/fluent-emoji-mit.txt"),
    Part("Barlow", "The Barlow Project Authors", "SIL Open Font License 1.1", OFL),
)

@Composable
fun LicensesScreen(back: () -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf<Part?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopLine("Lizenzen", back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            LabelCard {
                Txt("Tealspoon", T.mid, C.Ink)
                Txt("$COPYRIGHT\nVersion ${BuildConfig.VERSION_NAME}", T.body, C.Ink)
            }
            Heading("Daten", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
            data.forEach { Source(it) }
            Heading("Software und Schrift", T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
            Column {
                Rule()
                parts.forEach { p ->
                    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Lizenz öffnen") {
                        if (p.file != null) open = p else runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, p.url!!.toUri())) }
                    }.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Txt(p.name, T.strong)
                        Txt(p.owner, T.small, C.Soft)
                        Txt(p.license, T.small, C.Teal)
                    }
                    Rule()
                }
            }
        }
    }
    open?.let { p ->
        val text = remember(p) { context.assets.open(p.file!!).bufferedReader().use { it.readText() } }
        Sheet({ open = null }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Heading(p.license, T.h1.copy(fontSize = T.mid.fontSize, lineHeight = T.mid.lineHeight))
                Txt(p.name, T.body, C.Body)
                Txt(text, T.small, C.Soft)
            }
        }
    }
}

@Composable
private fun Source(s: Src) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Heading(s.title)
        Txt(s.text, T.body, C.Body)
        if (s.url.isEmpty()) Txt(s.source, T.small, C.Soft)
        else SourceLink(s.source, s.url)
    }
}
