# Wie Tealspoon rechnet

Alle Formeln stehen in `core/Science.kt` und sind in `ScienceTest.kt` geprüft. Sie gelten für gesunde Erwachsene. Unter 18 Jahren zeigt die App kein Tagesziel. In Schwangerschaft, Stillzeit und bei Krankheiten gelten andere Werte.

| Was | Formel | Quelle |
| --- | --- | --- |
| BMI | kg / m² | WHO-Einteilung, wie in der S3-Leitlinie Adipositas, AWMF 050-001 (2024) |
| Taille zu Größe | Taille / Größe; 0,4 bis 0,49 im grünen Bereich, ab 0,5 erhöht, ab 0,6 stark erhöht; nur bei BMI unter 35 | NICE NG246 (2025); Lancet-Kommission Adipositas, Lancet Diabetes Endocrinol 2025;13:221-262 |
| Grundumsatz ohne Körperfett | 10·kg + 6,25·cm − 5·Alter + 5 (Männer) oder − 161 (Frauen) | Mifflin, St Jeor u. a., Am J Clin Nutr 1990;51:241-247. Auswahl nach Frankenfield u. a., J Am Diet Assoc 2005;105:775-789 |
| Grundumsatz mit Körperfett | 370 + 21,6 · fettfreie Masse | Cunningham, Am J Clin Nutr 1991;54:963-969 |
| Körperfett aus Umfängen | Körperdichte aus Hals, Bauch/Taille, Hüfte, Größe; dann 495/Dichte − 450 | Hodgdon, Beckett, NHRC 84-11 und 84-29 (1984); Siri (1961) |
| Alltagsbedarf | Grundumsatz · PAL (1,2 / 1,4 / 1,6 / 1,8 / 2,2) | Deutsche Gesellschaft für Ernährung, Referenzwerte Energie |
| Sport | (MET − 1) · kg · Stunden | 2024 Adult Compendium of Physical Activities, Herrmann u. a., J Sport Health Sci 2024;13:6-12 |
| Eiweiß | 0,8 g/kg, ab 65 Jahren 1,0 g/kg; ab 5 h Training pro Woche 1,2 bis 2,0 g/kg | DGE, FAQ Protein (2021); DGE-Positionspapier Proteinzufuhr im Sport (2020) |
| Eiweiß beim Abnehmen (auf Wunsch) | 1,3 g/kg tatsächliches Gewicht, höchstens Gewicht bei BMI 30 | Clin Nutr ESPEN 2024;63:417-426 |
| Bezugsgewicht Eiweiß | ab BMI 25: Gewicht bei BMI 22 | DGE, FAQ Protein (2021) |
| Abnehmen | − 500 kcal, wahlweise − 300 kcal | S3-Leitlinie Adipositas: 500 bis 600 kcal oder individuell |
| Nährwertprüfung | 4·Eiweiß + 4·Kohlenhydrate + 9·Fett + 2·Ballaststoffe | EU-Verordnung 1169/2011, Anhang XIV |
| Verbrauch aus eigenen Einträgen | gegessene kcal − Gewichtsänderung · 7.700 kcal/kg | Hall, Int J Obes 2008;32:573-576; Sanghvi u. a., Am J Clin Nutr 2015;102:353-358 |
| Aktive Minuten | 3 bis unter 6 MET einfach, ab 6 MET doppelt; Ziel 150 pro Woche | WHO guidelines on physical activity and sedentary behaviour (2020) |
| Nährstoffe | Fett ≤ 30 %, gesättigt ≤ 10 %, Kohlenhydrate etwa 50 % der Energie; Ballaststoffe ≥ 30 g; Salz ≤ 6 g | DGE/ÖGE-Referenzwerte, 3. Auflage (2025); WHO (2023) |
| Gewichtstrend | lineare Regression über 42 Tage | eigene Messwerte |

## Entscheidungen, die keine Studienwerte sind

- **Nie unter den Grundumsatz.** Vorsichtsgrenze der App.
- **Kein Defizit unter BMI 18,5, nur 300 kcal unter BMI 25.** Vorsichtsgrenze der App.
- **+ 300 kcal beim Zunehmen.** Der nötige Überschuss ist nicht geklärt (Slater u. a., Front Nutr 2019;6:131).
- **PAL 2,2 für schwere Arbeit.** Mitte der DGE-Spanne 2,0 bis 2,4. Bei den übrigen Stufen gilt der untere Wert.

## Genauigkeit

- Mifflin-St Jeor lag in Vergleichsstudien bei rund 70 bis 80 % der Menschen höchstens 10 % neben der Messung.
- Die Umfangmethode hat bei Männern einen Standardfehler von 3,5 Prozentpunkten.
- MET-Werte sind Durchschnittswerte für 19 bis 59 Jahre. Einzelne Menschen können deutlich abweichen.

## Aktualität, geprüft am 28. Dezember 2026

| Thema | Ergebnis |
| --- | --- |
| BMI | Einteilung unverändert gültig. Seit 2025 empfehlen Fachleute, ihn immer um ein Maß für Bauchfett zu ergänzen. Deshalb gibt es jetzt Taille zu Größe. |
| Grundumsatz | Mifflin-St Jeor bleibt die am besten bestätigte Formel ohne Labor, auch in Vergleichen von 2024 und 2025. |
| Gesamtbedarf | Neu sind Gleichungen der US-Akademien von 2023 aus Messungen mit doppelt markiertem Wasser. Sie rechnen Sport mit ein und passen deshalb nicht zum täglichen Eintragen. Die App zeigt sie als Gegenprobe. Für übliche Maße liegen beide höchstens 15 % auseinander (Test `ourNeedAgreesWithTheNewEquations`). |
| Eiweiß | Die DGE hat 0,8 g/kg im Januar 2026 bestätigt. Die USA empfehlen seitdem 1,2 bis 1,6 g/kg. Beim Abnehmen bietet die App jetzt 1,3 g/kg an. |
| Sport | Das Compendium von 2024 ist die aktuelle Ausgabe. Ob der Körper einen Teil des Sportverbrauchs wieder einspart, ist umstritten (Careau u. a., Curr Biol 2021: im Schnitt 28 %; andere Studien finden keinen Effekt). Die App rechnet deshalb voll an und erklärt den Punkt. |
| Referenzwerte | 3. Auflage der DGE/ÖGE von September 2025. Die Kapitel Energie (2015), Protein (2017), Fett und Kohlenhydrate (2000), Ballaststoffe (2021) und Natrium (2016) gelten weiter. |
