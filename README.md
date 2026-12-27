# Tealspoon

Ernährungs-Tracker für Android. Produkte scannen, Rezepte zusammenstellen, Essen planen, Einkaufsliste teilen, Kalorien und Nährstoffe im Blick behalten. Alle Daten bleiben auf dem Gerät. Ins Internet gehen nur Barcode-Abfragen und Produktbilder bei Open Food Facts.

## Installieren

1. Auf dem Handy unter **Releases** die neueste Version öffnen und die APK laden.
2. Datei öffnen und die Installation aus dieser Quelle erlauben.

`Tealspoon-Test.apk` ist zum Ausprobieren und hat unter **Einstellungen** (Zahnrad) einen Testbereich mit Selbsttest, Checkliste, Beispieldaten und Protokoll. Der Selbsttest bedient die App mit Beispieldaten in einem eigenen Fenster. Ab Version 0.1.4 lassen sich Testversionen übereinander installieren. Sicher ist das nicht: Baut GitHub länger als eine Woche nichts, kann sich die Testsignatur ändern. Vorher deshalb immer ein Backup speichern. Für den Alltag ist `Tealspoon.apk` gedacht. Die entsteht, sobald der eigene Signaturschlüssel eingerichtet ist.

## Signaturschlüssel einrichten (einmalig)

1. **Actions → Signaturschlüssel erzeugen → Run workflow**
2. Den fertigen Lauf öffnen und unten **signaturschluessel** herunterladen (nur einen Tag verfügbar).
3. **Settings → Secrets and variables → Actions → New repository secret**, zwei Stück anlegen:
   - `KEYSTORE_BASE64` mit dem Inhalt von `KEYSTORE_BASE64.txt`
   - `KEYSTORE_PASSWORD` mit dem Inhalt von `KEYSTORE_PASSWORD.txt`
4. Den Download an einem sicheren Ort aufbewahren, zum Beispiel im Passwortmanager. Geht der Schlüssel verloren, lassen sich installierte Apps nicht mehr aktualisieren. Nie ins Repo legen.
5. **Actions → APK bauen → Run workflow**

## Aufbau

| Ordner | Inhalt |
| --- | --- |
| `app/src/main/kotlin/app/tealspoon/core` | Berechnungen ohne Android-Abhängigkeit, vollständig getestet |
| `app/src/main/kotlin/app/tealspoon/data` | Datenbank, Open Food Facts, Lebensmittelliste, Backup, Hintergrundprüfung |
| `app/src/main/kotlin/app/tealspoon/ui` | Oberfläche |
| `app/src/main/assets/bls.tsv` | Lebensmittel aus dem Bundeslebensmittelschlüssel, erzeugt mit `tools/bls_to_tsv.py` |
| `app/src/main/assets/food_icons.tsv` | Lebensmittelbilder, erzeugt mit `tools/food_icons.py` |
| `app/src/debug` | Testbereich und Selbsttest, nur in der Test-App |
| `docs/BERECHNUNGEN.md` | Formeln, Quellen und Grenzen |

Bauen: `./gradlew testDebugUnitTest assembleDebug`

## Daten und Lizenzen

- Gescannte Produkte: [Open Food Facts](https://world.openfoodfacts.org), Daten unter ODbL, Bilder unter CC BY-SA. Höchstens 15 Produktabfragen pro Minute. Wird die Datenbank der App weitergegeben, gelten die Bedingungen der ODbL.
- Allgemeine Lebensmittel: Max Rubner-Institut (2025): Bundeslebensmittelschlüssel (BLS), Version 4.0. Karlsruhe. Frei nutzbar, auch für Apps.
- Schrift: Barlow, SIL Open Font License (`docs/OFL-Barlow.txt`).
- Lebensmittelbilder: [Fluent Emoji](https://github.com/microsoft/fluentui-emoji), Microsoft Corporation, MIT License.

© 2026 Koslowsky
