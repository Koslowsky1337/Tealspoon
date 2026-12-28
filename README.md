# Tealspoon

Ernährungs-Tracker für Android. Produkte scannen, Rezepte zusammenstellen, Essen planen, Einkaufsliste teilen, Kalorien und Nährstoffe im Blick behalten. Alle Daten bleiben auf dem Gerät. Ins Internet gehen nur Barcode-Abfragen und Produktbilder bei Open Food Facts und bei jedem Öffnen die Frage an GitHub, ob es eine neue Version gibt. Der Knopf „Angebote“ öffnet zusätzlich marktguru.de im Browser, übergeben wird dabei nur der Suchbegriff.

## Installieren

1. Auf dem Handy unter **Releases** die neueste Version öffnen und die APK laden.
2. Datei öffnen und die Installation aus dieser Quelle erlauben.

- **`Tealspoon.apk`** ist für den Alltag. Neue Versionen lassen sich immer darüber installieren. Bei jedem Bau wird das gegen die letzte Version geprüft, sonst erscheint sie nicht. Es gibt sie, sobald der eigene Signaturschlüssel hinterlegt ist.
- **`Tealspoon-Test.apk`** ist zum Ausprobieren. Unter **Einstellungen** (Zahnrad) hat sie einen Testbereich mit Selbsttest, Checkliste, Beispieldaten und Protokoll. Der Selbsttest bedient jeden Bereich der App mit Beispieldaten in einem eigenen Fenster und stellt zum Schluss kleine Bildschirme und große Schrift nach. Ohne eigenen Signaturschlüssel kann sich ihre Signatur ändern, dann steht ein Hinweis beim Release.

Ab Version 1.1 meldet die App neue Versionen selbst. Der Knopf „Herunterladen“ lädt sie über den Browser. Angeboten werden nur stabile Versionen. Selbst installieren darf die App bewusst nicht, denn vor Apps mit dieser Berechtigung warnt Play Protect eher.

Beide Apps lassen sich nebeneinander installieren, jede hat ihre eigenen Daten. Mit einem Backup kommen die Daten von der einen in die andere.

## Signaturschlüssel einrichten (einmalig)

Android nimmt ein Update nur an, wenn es mit demselben Schlüssel unterschrieben ist wie die installierte App.

Dieses Repo ist öffentlich. Der Schlüssel entsteht deshalb auf dem eigenen Gerät und nicht über GitHub Actions, denn dort könnten andere den Download sehen.

1. Seite zusammensetzen: `npm install node-forge@1.5.0`, dann `node tools/schluessel/bauen.mjs node_modules/node-forge/dist/forge.min.js Tealspoon-Schluessel.html`
2. `Tealspoon-Schluessel.html` in Chrome öffnen, Schlüssel erzeugen und die Sicherung im Passwortmanager ablegen. Die Seite sendet nichts.
3. **Settings → Secrets and variables → Actions → New repository secret**: Name `SIGNATUR`, Inhalt der kopierte Text.
4. Beim nächsten Bau entsteht zusätzlich `Tealspoon.apk`.

Geht der Schlüssel verloren, sind keine Updates mehr möglich, nur noch eine Neuinstallation. Nie ins Repo legen und niemandem schicken.

## Neue Version veröffentlichen

1. In `NEU.md` die Neuigkeiten eintragen, eine pro Zeile mit `- ` am Anfang. Die App zeigt sie beim Update an.
2. Jeder Push auf `main` baut eine Vorabversion. Sie steht unter **Releases**, die App bietet sie aber noch niemandem an.
3. **Actions → Als stabil veröffentlichen → Run workflow** mit der Versionsnummer. Ab dann bekommen alle den Hinweis.

## Aufbau

| Ordner | Inhalt |
| --- | --- |
| `app/src/main/kotlin/app/tealspoon/core` | Berechnungen ohne Android-Abhängigkeit, vollständig getestet |
| `app/src/main/kotlin/app/tealspoon/data` | Datenbank, Open Food Facts, Lebensmittelliste, Backup, Hintergrundprüfung |
| `app/src/main/kotlin/app/tealspoon/ui` | Oberfläche |
| `app/src/main/assets/bls.tsv` | Zutaten und fertige Produkte aus dem Bundeslebensmittelschlüssel, erzeugt mit `tools/bls_to_tsv.py` und `tools/bls_aufraeumen.py` |
| `app/src/main/assets/food_icons.tsv` | Lebensmittelbilder, erzeugt mit `tools/food_icons.py` |
| `app/src/debug` | Testbereich und Selbsttest, nur in der Test-App |
| `docs/BERECHNUNGEN.md` | Formeln, Quellen und Grenzen |

Bauen: `./gradlew testDebugUnitTest assembleDebug`

## Daten und Lizenzen

- Gescannte Produkte: [Open Food Facts](https://world.openfoodfacts.org), Daten unter ODbL, Bilder unter CC BY-SA. Höchstens 15 Produktabfragen pro Minute. Wird die Datenbank der App weitergegeben, gelten die Bedingungen der ODbL.
- Allgemeine Lebensmittel: Max Rubner-Institut (2025): Bundeslebensmittelschlüssel (BLS), Version 4.0. Karlsruhe. Frei nutzbar, auch für Apps. Die Nährwerte sind unverändert. Gerichte und Doppeltes fehlen, Namen sind vereinfacht, Zubereitungen zusammengefasst.
- Schrift: Barlow, SIL Open Font License (`docs/OFL-Barlow.txt`).
- Lebensmittelbilder: [Fluent Emoji](https://github.com/microsoft/fluentui-emoji), Microsoft Corporation, MIT License.

© 2026 Koslowsky
