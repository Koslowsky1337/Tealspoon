# Wie Tealspoon rechnet

Alle Formeln stehen in `core/Science.kt` und sind in `ScienceTest.kt` geprüft. Sie gelten für gesunde Erwachsene. Unter 18 Jahren zeigt die App kein Tagesziel. In Schwangerschaft, Stillzeit und bei Krankheiten gelten andere Werte.

| Was | Formel | Quelle |
| --- | --- | --- |
| BMI | kg / m² | WHO-Einteilung, wie in der S3-Leitlinie Adipositas, AWMF 050-001 (2024) |
| Grundumsatz ohne Körperfett | 10·kg + 6,25·cm − 5·Alter + 5 (Männer) oder − 161 (Frauen) | Mifflin, St Jeor u. a., Am J Clin Nutr 1990;51:241-247. Auswahl nach Frankenfield u. a., J Am Diet Assoc 2005;105:775-789 |
| Grundumsatz mit Körperfett | 370 + 21,6 · fettfreie Masse | Cunningham, Am J Clin Nutr 1991;54:963-969 |
| Körperfett aus Umfängen | Körperdichte aus Hals, Bauch/Taille, Hüfte, Größe; dann 495/Dichte − 450 | Hodgdon, Beckett, NHRC 84-11 und 84-29 (1984); Siri (1961) |
| Alltagsbedarf | Grundumsatz · PAL (1,2 / 1,4 / 1,6 / 1,8 / 2,2) | Deutsche Gesellschaft für Ernährung, Referenzwerte Energie |
| Sport | (MET − 1) · kg · Stunden | 2024 Adult Compendium of Physical Activities, Herrmann u. a., J Sport Health Sci 2024;13:6-12 |
| Eiweiß | 0,8 g/kg, ab 65 Jahren 1,0 g/kg; ab 5 h Training pro Woche 1,2 bis 2,0 g/kg | DGE, FAQ Protein (2021); DGE-Positionspapier Proteinzufuhr im Sport (2020) |
| Bezugsgewicht Eiweiß | ab BMI 25: Gewicht bei BMI 22 | DGE, FAQ Protein (2021) |
| Abnehmen | − 500 kcal, wahlweise − 300 kcal | S3-Leitlinie Adipositas: 500 bis 600 kcal oder individuell |
| Nährwertprüfung | 4·Eiweiß + 4·Kohlenhydrate + 9·Fett + 2·Ballaststoffe | EU-Verordnung 1169/2011, Anhang XIV |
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
