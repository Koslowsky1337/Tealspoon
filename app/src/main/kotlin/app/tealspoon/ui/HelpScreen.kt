package app.tealspoon.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tealspoon.MainVm
import app.tealspoon.today

/** Ein Thema der Hilfe. [ordered]: Die Punkte sind Schritte und werden nummeriert. [open] führt direkt zur Seite. */
class HelpTopic(
    val key: String, val icon: ImageVector, val title: String, val short: String, val points: List<String>,
    val ordered: Boolean = false, val note: String? = null, val button: String? = null, val open: (MainVm, (String) -> Unit) -> Unit = { _, _ -> },
)

object Help {
    val topics = listOf(
        HelpTopic(
            "today", I.Today, "Heute", "Essen eintragen und ändern",
            listOf(
                "Die große Zahl oben zeigt, wie viele Kalorien du heute noch übrig hast.",
                "Das Plus bei einer Mahlzeit trägt etwas ein: aus deinem Vorrat, deinen Rezepten oder der Datenbank. Was du oft isst, steht oben, mit der letzten Menge.",
                "„Schnelleintrag“ braucht nur Name und Kalorien, zum Beispiel im Restaurant.",
                "Tippe auf einen Eintrag, um Menge oder Mahlzeit zu ändern oder ihn zu löschen.",
                "Ein Tipp auf die Nährstoffe erklärt sie.",
            ),
            button = "Heute öffnen", open = { vm, go -> vm.showToday(); go("today") },
        ),
        HelpTopic(
            "scan", I.Code, "Scannen", "Packungen erfassen",
            listOf(
                "Tippe unten in der Mitte auf den runden Knopf.",
                "Halte den Barcode in den Rahmen. Name, Bild und Nährwerte kommen aus dem Internet.",
                "Tippe auf „Eintragen“ und wähle die Menge.",
            ),
            ordered = true, note = "Kennt die Datenbank ein Produkt nicht, trägst du die Werte einmal von der Packung ein.",
            button = "Scanner öffnen", open = { _, go -> go("scan") },
        ),
        HelpTopic(
            "plan", I.Clock, "Essen planen", "Für morgen und die Tage danach",
            listOf(
                "Tippe auf der Startseite oben auf den Pfeil nach rechts, bis der Tag stimmt.",
                "Trag mit dem Plus ein, was du essen willst.",
                "An dem Tag hakst du es mit dem Kreis ab. Erst dann zählt es.",
            ),
            ordered = true, note = "„Diesen Tag kopieren“ übernimmt alles auf andere Tage.",
            button = "Morgen planen", open = { vm, go -> vm.view.value = 0; vm.day.value = today() + 1; go("today") },
        ),
        HelpTopic(
            "shopping", I.Check, "Einkaufsliste", "Entsteht von selbst aus deinem Plan",
            listOf(
                "Plane Essen für die nächsten Tage. Rezepte zerlegt die App in ihre Zutaten.",
                "Öffne die Liste auf der Startseite ganz unten oder in der Wochenansicht.",
                "Tippe an, was du schon zu Hause hast.",
                "„Liste teilen“ schickt den Rest in einen Chat oder an deine Notizen.",
            ),
            ordered = true, button = "Einkaufsliste öffnen", open = { _, go -> go("shopping/2") },
        ),
        HelpTopic(
            "week", I.Scale, "Woche und Monat", "Überblick über längere Zeit",
            listOf(
                "Oben auf der Startseite wechselst du zwischen Tag, Woche und Monat.",
                "Tippe auf einen Tag, um ihn zu öffnen.",
                "Die Woche zeigt auch deine aktiven Minuten und den Essensplan.",
            ),
            button = "Woche öffnen", open = { vm, go -> vm.day.value = today(); vm.view.value = 1; go("today") },
        ),
        HelpTopic(
            "products", I.Box, "Produkte", "Dein Vorrat",
            listOf(
                "Hier liegt alles, was du gescannt oder angelegt hast.",
                "Das Plus fügt etwas ohne Barcode hinzu, zum Beispiel Obst oder Brot vom Bäcker.",
                "Im Produkt änderst du Bild und Werte oder löschst es.",
                "Alle 90 Tage prüft die App, ob sich Nährwerte geändert haben. Du entscheidest, ob sie übernommen werden.",
            ),
            button = "Produkte öffnen", open = { vm, go -> vm.productFilter.value = 0; go("products") },
        ),
        HelpTopic(
            "offers", I.Tag, "Angebote", "Was ist gerade günstig?",
            listOf(
                "Öffne ein Produkt und tippe auf „Angebote“. Auf der Einkaufsliste ist es das Schild neben der Menge.",
                "Wähle einen Suchbegriff. Die Seite marktguru.de öffnet sich im Browser.",
                "Stell dort einmal deinen Ort ein, über die Stecknadel oben rechts. Die Seite merkt ihn sich.",
            ),
            ordered = true, note = "Tealspoon gibt nur den Suchbegriff weiter, nicht deinen Standort.",
        ),
        HelpTopic(
            "recipes", I.Pot, "Rezepte", "Einmal anlegen, immer wieder eintragen",
            listOf(
                "Tippe auf das Plus und gib einen Namen ein.",
                "Sammle die Zutaten: antippen, suchen oder Packungen nacheinander scannen.",
                "Trag die Mengen fürs ganze Rezept ein und stell die Zahl der Portionen ein.",
                "Wenn du magst, schreibst du die Zubereitung dazu.",
            ),
            ordered = true, note = "Wiegst du das fertige Gericht, stimmen auch die Werte pro 100 g.",
            button = "Rezepte öffnen", open = { _, go -> go("recipes") },
        ),
        HelpTopic(
            "share", I.Share, "Rezepte teilen", "Mit Familie und Freunden",
            listOf(
                "Öffne ein Rezept und tippe oben auf „Rezept teilen“.",
                "Wähle „Als Rezeptdatei schicken“ und dann den Chat.",
                "Wer die Datei bekommt, tippt sie an und übernimmt das Rezept mit allen Zutaten.",
            ),
            ordered = true, note = "Öffnet sich die Datei nicht, speichere sie und tippe unter „Rezepte“ ganz unten auf „Rezept aus Datei übernehmen“.",
        ),
        HelpTopic(
            "body", I.Person, "Körper", "Bedarf, Ziel und Gewicht",
            listOf(
                "Aus deinen Angaben berechnet die App deinen Tagesbedarf. Die Formeln stehen unter „So wird gerechnet“.",
                "Unter „Gewicht“ trägst du Messungen ein und siehst deinen Verlauf.",
                "Alle paar Wochen fragt die App, ob deine Angaben noch stimmen.",
            ),
            button = "Körper öffnen", open = { _, go -> go("body/0") },
        ),
        HelpTopic(
            "sport", I.Run, "Sport", "Bewegung eintragen",
            listOf(
                "Beantworte auf der Startseite die Frage nach dem Sport. Bei „Später“ erinnert dich die App am Abend.",
                "Die App schätzt die Kalorien. Hast du einen gemessenen Wert, trag ihn ein.",
                "Im Kalender unter „Körper“ trägst du vergangene Tage nach.",
            ),
            button = "Kalender öffnen", open = { _, go -> go("body/2") },
        ),
        HelpTopic(
            "backup", I.Settings, "Backup und Tabelle", "Daten sichern oder in Excel öffnen",
            listOf(
                "Alle Daten liegen nur auf diesem Handy. Richte deshalb das automatische Backup ein.",
                "Dafür wählst du einmal einen Ort, zum Beispiel Google Drive. Danach sichert die App jeden Tag, an dem sich etwas geändert hat.",
                "Auf einem neuen Handy spielst du es gleich bei der Einrichtung ein.",
                "„Tagebuch für Excel speichern“ macht aus deinen Einträgen eine Tabelle.",
            ),
            button = "Einstellungen öffnen", open = { _, go -> go("settings") },
        ),
        HelpTopic(
            "achievements", I.Trophy, "Erfolge", "Schalten sich von selbst frei",
            listOf("Du sammelst sie beim Benutzen. Alle stehen hinter dem Pokal auf der Startseite."),
            button = "Erfolge öffnen", open = { _, go -> go("achievements") },
        ),
        HelpTopic(
            "update", I.Clock, "Neue Versionen", "Die App aktuell halten",
            listOf(
                "Einmal am Tag sieht die App nach, ob es eine neue Version gibt. Dann steht auf der Startseite ein Hinweis.",
                "„Herunterladen und installieren“ erledigt den Rest. Deine Daten bleiben erhalten.",
                "Beim ersten Mal fragt Android, ob Tealspoon Apps installieren darf. Erlaube es und geh zurück in die App.",
            ),
            button = "Einstellungen öffnen", open = { _, go -> go("settings") },
        ),
    )
}

/** Erklärt jeden Bereich der App. topic: dieses Thema ist schon aufgeklappt, wenn man von der passenden Seite kommt. */
@Composable
fun HelpScreen(vm: MainVm, topic: String?, back: () -> Unit, go: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(topic) }
    val list = rememberLazyListState(Help.topics.indexOfFirst { it.key == topic } + 1)  // davor steht der Rundgang
    Column(Modifier.fillMaxSize()) {
        TopLine("So geht's", back)
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), list) {
            item(key = "guide") {
                Column(Modifier.padding(top = 4.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Txt("Der Rundgang zeigt dir alles in etwa zwei Minuten. Darunter kannst du einzelne Themen nachlesen.", T.body, C.Body)
                    MainButton("Rundgang starten", { vm.startGuide(); go("today") }, Modifier.fillMaxWidth())
                }
                Rule()
            }
            items(Help.topics, key = { it.key }) { t ->
                val on = open == t.key
                Column(Modifier.padding(bottom = if (on) 18.dp else 0.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable(onClickLabel = if (on) "Erklärung schließen" else "Erklärung öffnen") { open = if (on) null else t.key }.padding(vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(t.icon, null, tint = C.Teal, modifier = Modifier.size(24.dp))
                        Column(Modifier.weight(1f)) { Txt(t.title, T.strong); Txt(t.short, T.small, C.Soft) }
                        Icon(I.Next, null, tint = C.Soft, modifier = Modifier.size(20.dp).rotate(if (on) 90f else 0f))
                    }
                    if (on) Column(Modifier.padding(top = 2.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        t.points.forEachIndexed { i, p ->
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Txt(if (t.ordered) "${i + 1}" else "•", if (t.ordered) T.num else T.strong, C.Teal, Modifier.widthIn(min = 24.dp), TextAlign.Center)
                                Txt(p, T.body, C.Body, Modifier.weight(1f))
                            }
                        }
                        t.note?.let { Hint(it, Modifier.padding(start = 2.dp)) }
                        t.button?.let { LineButton(it, { t.open(vm, go) }, Modifier.fillMaxWidth()) }
                    }
                }
                Rule()
            }
        }
    }
}
