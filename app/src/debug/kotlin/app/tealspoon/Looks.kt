package app.tealspoon

import app.tealspoon.core.Pal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Öffnet jede Seite auf einem nachgestellten Bildschirm. Nichts darf abgeschnitten sein, und jeder Knopf muss erreichbar bleiben. */
object Looks {
    suspend fun walk(a: TourActivity, r: Robot): String = withContext(Dispatchers.Main) {
        val vm = a.vm
        val problems = mutableListOf<String>()
        // Auf dem Emulator bleibt jede Seite kurz stehen, damit ein Bild davon entsteht.
        val slow = runCatching { Runtime.getRuntime().exec(arrayOf("getprop", "debug.tealspoon.bilder")).inputStream.bufferedReader().readText().trim() == "1" }.getOrDefault(false)
        var pages = 0

        suspend fun page(name: String, vararg buttons: String, open: suspend () -> Unit) {
            pages++
            try {
                open()
                buttons.forEach { r.reach(it) }
                delay(250)
                r.cramped().forEach { problems += "$name: $it" }
            } catch (e: RobotError) {
                problems += "$name: ${e.message}"
            }
            if (slow) { DebugTools.log("SEITE ${TourActivity.look?.name}, $name"); delay(3_500) }
        }
        suspend fun close() = r.tap("Tabelle schließen")
        suspend fun home() {
            repeat(6) { if (!r.atHome()) r.back() }
            vm.showToday()
            delay(150)
        }

        page("Willkommen", "Einrichten", "Backup einspielen", "Überspringen") {}
        page("Einrichtung, Formel", "Weiblich", "Männlich") { r.tap("Einrichten") }
        page("Einrichtung, Geburtstag") { r.tap("Männlich"); r.cursor("Tag"); r.keys("14051990"); r.reach("Weiter") }
        page("Einrichtung, Größe") { r.enter(); r.cursor("Größe"); r.write("Größe", "178"); r.write("Gewicht", "82"); r.reach("Weiter") }
        page("Einrichtung, Alltag", Pal.HEAVY.title) { r.tap("Weiter") }
        page("Einrichtung, Körperfett", "Weiß ich nicht") { r.tap(Pal.MIXED.title); r.tap("Mit Maßband") }
        page("Einrichtung, Ziel", "Halten") { r.tap("Weiß ich nicht") }
        page("Einrichtung, fertig", "Los geht's") { r.tap("Halten") }
        vm.finishSetup()
        delay(500)
        withContext(Dispatchers.Default) { Demo.fill(a.repo) }
        vm.saveProfile { it.copy(confirmedAt = today() - 30) }
        delay(5_500)  // Der Hinweis auf neue Erfolge verschwindet.

        page("Heute", "Stimmt noch", "Neues Gewicht", "Ja", "Nein", "Später", "Diesen Tag kopieren", "Einkaufsliste", "Hilfe") { r.see("Stimmen deine Angaben noch?") }
        page("Eintrag ändern", "Änderung speichern", "Eintrag löschen", "Nur geplant") { r.tap("Banane") }
        page("Tag kopieren", "Tage wählen") { close(); r.tap("Diesen Tag kopieren") }
        page("Sportart") { close(); r.tap("Ja"); r.see("Welche Sportart?") }
        page("Sport", "Sport speichern") { r.tap("Joggen, eigenes Tempo") }
        page("Nährstoffe") { close(); r.tap("Nährstoffe:", part = true); r.see("Am meisten aus") }
        home()
        page("Morgen", "Einkaufsliste") { r.tap("Nächster Tag"); r.see("kcal geplant") }
        page("Lebensmittel wählen", "Selbst anlegen") { r.tap("Snacks"); r.write("Apfel, Reis, Skyr", "tomaten"); r.see("Tomate") }
        page("Menge und Mahlzeit", "Einplanen", "Snacks") { r.tap("Tomate") }
        home()
        page("Woche", "Einkaufsliste") { r.tap("Woche"); r.see("Aktive Minuten") }
        page("Einkaufsliste", "Liste teilen", "Kopieren") { r.tap("Einkaufsliste"); r.see("Obst und Gemüse") }
        page("Angebote", "Suchen") { r.tap("Angebote für Rote Linsen"); r.see("Anderer Begriff") }
        home()
        page("Monat") { r.tap("Monat"); r.see("Tage notiert") }
        page("Erfolge") { r.tap("Erfolge"); r.see("von") }
        home()
        page("Produkte", "Prüfen 1", "Ohne Barcode") { r.tap("Produkte"); r.see("Rote Linsen") }
        page("Neue Werte prüfen", "Neue Werte übernehmen", "Bisherige Werte behalten") { r.tap("Vollkornspaghetti") }
        page("Produkt", "Angebote", "Eintragen", "Bild ändern", "Produkt löschen") { r.back(); r.tap("Rote Linsen"); r.see("Nährwerte") }
        page("Produkt eintragen", "Heute eintragen") { r.tap("Eintragen") }
        page("Bild ändern", "Foto aufnehmen", "Aus der Galerie wählen") { close(); r.tap("Bild ändern") }
        page("Produkt löschen", "Löschen", "Abbrechen") { close(); r.tap("Produkt löschen") }
        page("Produkt bearbeiten", "Speichern", "Werte pro 100 ml") { close(); r.tap("Werte bearbeiten"); r.see("Ballaststoffe") }
        home()
        page("Rezepte") { r.tap("Rezepte"); r.see("Linsen-Bolognese") }
        page("Rezept", "Eintragen", "Gewicht nach dem Kochen", "Zutaten hinzufügen", "Eine Portion mehr") { r.tap("Linsen-Bolognese"); r.see("Zubereitung") }
        page("Zubereitung", "Speichern") { r.tap("Bearbeiten") }
        page("Mengen", "Fertig") { close(); r.tap("Mengen ändern"); r.see("Wie viel kommt ins ganze Rezept?") }
        page("Zutaten sammeln", "Weiter mit 6 Zutaten") { r.back(); r.tap("Zutaten hinzufügen"); r.see("Zutaten sammeln") }
        home()
        page("Körper", "Zunehmen", "So wird gerechnet") { r.tap("Körper"); r.see("Grundumsatz") }
        page("Geburtsdatum", "Speichern") { r.tap("Geburtsdatum"); r.cursor("Tag") }
        page("Alltag", Pal.HEAVY.title) { close(); r.tap("Alltag ohne Sport") }
        page("Eiweiß", "2,0 g pro kg") { close(); r.tap("Eiweiß") }
        page("Körperfett", "Speichern", "Angabe entfernen") { close(); r.tap("Körperfett (freiwillig)"); r.tap("Mit Maßband"); r.see("Hals") }
        page("Gewicht", "Gewicht eintragen") { close(); r.tap("Gewicht"); r.see("Aktuell") }
        page("Zielgewicht", "Speichern", "Kein Zielgewicht") { r.tap("Zielgewicht"); r.cursor("Zielgewicht") }
        page("Sportkalender") { close(); r.tap("Sport"); r.see("Sporttag") }
        page("Einstellungen", "Backup speichern", "4 Wochen", "Jetzt alle prüfen", "Lizenzen und Datenquellen") { r.tap("Einstellungen und Backup") }
        page("Hilfe") { r.back(); r.tap("Hilfe"); r.see("So geht's") }
        listOf("Einkaufsliste" to "Einkaufsliste öffnen", "Angebote" to null, "Backup und Tabelle" to "Einstellungen öffnen").forEach { (t, b) ->
            page("Hilfe, $t") { r.tap(t); b?.let { r.reach(it) } }
        }
        page("Lizenzen") { r.back(); r.tap("Einstellungen und Backup"); r.tap("Lizenzen und Datenquellen"); r.see("Software und Schrift") }
        page("So wird gerechnet") { r.back(); r.tap("So wird gerechnet"); r.see("Gegenprobe") }

        problems.forEach { DebugTools.log("ENG $it") }
        if (problems.isEmpty()) "ok $pages Seiten" else "${problems.size} Stellen: ${problems.take(4).joinToString("; ")}"
    }
}
