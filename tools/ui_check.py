#!/usr/bin/env python3
"""Prüft die Test-App auf einem Android-Emulator, ein Feature nach dem anderen.

Jedes Feature startet mit einer frischen App, ein Fehler zieht die anderen nicht mit.
Aufruf: python3 tools/ui_check.py app-debug.apk ausgabeordner [feature ...]"""
import json
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APK, OUT = sys.argv[1], sys.argv[2]
PKG = os.environ.get("UI_PKG", "app.tealspoon.test")
os.makedirs(OUT, exist_ok=True)
problems = []
current = ""


class Missing(Exception):
    pass


def adb(*a, binary=False):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=60)
    except subprocess.TimeoutExpired:
        return b"" if binary else ""
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def nodes():
    for _ in range(4):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        text = adb("shell", "cat", "/sdcard/ui.xml")
        try:
            return list(ET.fromstring(text[text.index("<"):]).iter("node"))
        except (ValueError, ET.ParseError):
            time.sleep(1)
    return []


def find(label, exact=True, wait=12, last=False):
    end = time.time() + wait
    while time.time() < end:
        hits = []
        seen = nodes()
        if any(n.get("text") == "Wait" for n in seen):  # Systemmeldung, nicht unsere App
            w = next(n for n in seen if n.get("text") == "Wait")
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", w.get("bounds")))
            adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
            end += 8
            time.sleep(3)
            continue
        for n in seen:
            for v in (n.get("text"), n.get("content-desc")):
                if v and (v == label if exact else label in v):
                    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                    if x2 > x1 and y2 > y1:
                        hits.append(((x1 + x2) // 2, (y1 + y2) // 2))
        if hits:
            return hits[-1 if last else 0]
        time.sleep(0.6)
    return None


def tap(label, exact=True, wait=12, last=False):
    p = find(label, exact, wait, last)
    if not p:
        shot("fehlt-" + re.sub(r"\W+", "_", label))
        raise Missing(f"nicht gefunden: {label}")
    adb("shell", "input", "tap", str(p[0]), str(p[1]))
    time.sleep(1.0)


def see(label, exact=False, wait=12):
    if not find(label, exact, wait):
        shot("fehlt-" + re.sub(r"\W+", "_", label))
        raise Missing(f"nicht zu sehen: {label}")


def write(text):
    adb("shell", "input", "text", text.replace(" ", "%s"))
    time.sleep(0.6)


def keys(text):
    """Tippt auf der Bildschirmtastatur, wie ein Mensch. > ist die Eingabetaste. Lage der Tasten: Ziffernblock auf dem Pixel 6."""
    x, y = (140, 432, 720, 972), (1686, 1850, 2014, 2178)
    pad = {str(n): (x[(n - 1) % 3], y[(n - 1) // 3]) for n in range(1, 10)} | {"0": (x[1], y[3]), ">": (x[3], y[3]), "<": (x[3], y[2])}
    for c in text:
        adb("shell", "input", "tap", *map(str, pad[c]))
        time.sleep(0.25)
    time.sleep(0.6)


def shot(name):
    time.sleep(0.7)
    with open(f"{OUT}/{current}-{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))
    print("Bild", name)


def back():
    adb("shell", "input", "keyevent", "4")
    time.sleep(0.8)


def scroll(d=1100):
    adb("shell", "input", "swipe", "540", "1700", "540", str(1700 - d), "400")
    time.sleep(0.8)


def start(activity="MainActivity"):
    adb("shell", "am", "start", "-n", f"{PKG}/app.tealspoon.{activity}")
    time.sleep(2.5)


def fresh(demo):
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "pm", "clear", PKG)
    time.sleep(4)  # Android räumt die alte Aufgabe verzögert ab und beendet sonst die gerade gestartete App
    for p in ("CAMERA", "POST_NOTIFICATIONS"):
        adb("shell", "pm", "grant", PKG, "android.permission." + p)
    adb("logcat", "-c")
    start("DemoActivity" if demo else "MainActivity")
    time.sleep(5 if demo else 1)


def close_hint():
    """Der Hinweis auf neue Erfolge liegt kurz über der Kopfzeile."""
    time.sleep(5)


def app_crashed():
    """uiautomator stürzt gelegentlich selbst ab. Hier zählt nur unsere App."""
    return f"Process: {PKG}" in adb("logcat", "-d", "-v", "brief", "-s", "AndroidRuntime")


# ---------- Features ----------

def bedarf():
    fresh(demo=False)
    tap("Überspringen")
    see("Kleiner Rundgang")
    tap("Überspringen")
    shot("1-start")
    tap("Angaben eintragen")
    tap("Weiblich")
    tap("Größe")
    time.sleep(1.5)
    write("168")
    tap("Speichern")
    tap("Gewicht", last=True)
    time.sleep(1.5)
    write("64,5")
    tap("Speichern")
    tap("Geburtsdatum")
    tap("Tag")
    write("14")
    tap("Monat")
    write("5")
    tap("Jahr")
    write("1990")
    shot("2-datum")
    tap("Speichern")
    see("Tagesziel")
    see("Normalgewicht")
    shot("4-ergebnis")
    tap("Körperfett (freiwillig)")
    tap("Mit Maßband")
    tap("Hals")
    write("33")
    tap("Taille")
    write("74")
    tap("Hüfte")
    write("99")
    see("% Körperfett")
    shot("5-koerperfett")
    adb("shell", "input", "swipe", "540", "1100", "540", "500", "300")  # der Knopf liegt sonst unter der Tastatur
    time.sleep(1)
    tap("Speichern")
    see("Mit deinem Körperfettanteil gerechnet")
    scroll()
    shot("6-ziele")


def scannen():
    fresh(demo=True)
    tap("Produkt scannen")
    time.sleep(3)
    shot("1-kamera")
    tap("Barcode")
    write("4000540000108")
    shot("2-zahl")
    tap("Suchen")
    see("Nährwerte", wait=30)
    time.sleep(5)
    shot("3-produkt-mit-bild")
    tap("Eintragen")
    shot("4-menge")
    tap("Heute eintragen")
    see("kcal übrig")
    shot("5-heute")


def ohne_barcode():
    fresh(demo=True)
    tap("Produkte", last=True)
    shot("1-vorrat")
    tap("Produkt ohne Barcode hinzufügen")
    tap("Apfel, Reis, Skyr", exact=False)
    write("tomaten")
    see("Tomate")
    shot("2-suche")
    tap("Tomate")
    see("Wie wiegst du es?")
    shot("form")
    tap("roh")
    see("Nährwerte")
    shot("3-tomate")


def tagebuch():
    fresh(demo=True)
    shot("1-heute")
    scroll()
    shot("2-mahlzeiten")
    tap("Haferflocken")
    see("Änderung speichern")
    shot("3-aendern")
    tap("Änderung speichern")


def rezepte():
    fresh(demo=True)
    tap("Rezepte", last=True)
    shot("1-liste")
    tap("Linsen-Bolognese")
    see("Zutaten")
    shot("2-rezept")
    tap("100 g fertig")
    shot("3-pro-100g")
    tap("Eintragen")
    shot("4-eintragen")


def rezept_neu():
    """Zutaten sammeln, nacheinander scannen, Mengen, Schritte."""
    fresh(demo=True)
    close_hint()
    tap("Rezepte", last=True)
    tap("Neues Rezept")
    tap("Name")
    write("Pfannkuchen")
    tap("Anlegen")
    see("Zutaten sammeln")
    shot("1-sammeln")
    tap("Mehl, Milch, Tomate …")
    write("mehl")
    time.sleep(1.5)
    tap("Weizenmehl, Type 405")
    see("Weiter mit einer Zutat")
    shot("2-datenbank")
    back()
    tap("Nacheinander scannen")
    time.sleep(2)
    for code in ("4000540000108", "4000417025005", "3017620422003"):
        tap("Barcode")
        write(code)
        tap("Dazu")
        time.sleep(4)
    see("Fertig, 3 Zutaten")
    shot("3-scannen")
    tap("Fertig, 3 Zutaten")
    see("Wie viel kommt ins ganze Rezept?")
    shot("4-mengen")
    tap("Menge")
    write("250")
    shot("5-menge")
    back()
    tap("Fertig,", exact=False)
    see("fehlt die Menge")
    shot("6-rezept")
    scroll()
    tap("Schritte aufschreiben (freiwillig)")
    write("Alles verruehren und ausbacken")
    tap("Speichern")
    time.sleep(1)
    see("Alles verruehren")
    shot("7-schritte")


def pruefung():
    fresh(demo=True)
    tap("Produkte", last=True)
    tap("Prüfen 1")
    tap("Vollkornspaghetti")
    see("Wenn du die neuen Werte nimmst")
    shot("1-vergleich")
    tap("Neue Werte übernehmen")
    tap("Name oder Marke")
    write("vollkorn")
    see("354", exact=True)
    shot("2-uebernommen")


def gewicht():
    fresh(demo=True)
    tap("Körper", last=True)
    shot("1-bedarf")
    tap("Gewicht")
    see("Zielgewicht")
    shot("2-verlauf")
    tap("Gewicht eintragen")
    shot("3-eingabe")


def sport():
    fresh(demo=True)
    tap("Ja")
    shot("1-auswahl")
    tap("Joggen, eigenes Tempo")
    see("Geschätzt aus Sportart", exact=False)
    shot("2-dauer")
    tap("Sport speichern")
    close_hint()
    see("durch Sport im Ziel")
    shot("3-heute")
    tap("Körper", last=True)
    tap("Sport")
    shot("4-kalender")
    scroll()
    shot("5-tag")


def sport_nein_spaeter():
    fresh(demo=True)
    tap("Später")
    see("Du wolltest es später eintragen")  # ob noch eine Erinnerung kommt, hängt von der Uhrzeit ab
    shot("1-spaeter")
    tap("Nein")
    see("Kein Sport")
    shot("2-nein")


def erfolge():
    fresh(demo=True)
    shot("0-hinweis")  # nur kurz sichtbar, deshalb ein Bild statt einer Suche
    close_hint()
    tap("Erfolge")
    see("Dranbleiben")
    shot("1-oben")
    scroll()
    shot("2-unten")


def backup():
    fresh(demo=True)
    tap("Körper", last=True)
    tap("Einstellungen und Backup")
    see("Backup speichern")
    shot("1-einstellungen")
    tap("Backup speichern")
    time.sleep(3)
    shot("2-ordner")
    tap("SAVE" if find("SAVE", wait=4) else "Speichern")
    see("Backup gespeichert")
    shot("3-gespeichert")
    # Einspielen prüft der Selbsttest der App, der Dateiwähler von Android lässt sich hier nicht verlässlich bedienen.


def reach(label, tries=8):
    """Scrollt, bis etwas zu sehen ist."""
    for _ in range(tries):
        if find(label, wait=2):
            return
        scroll(900)
    raise Missing(f"nicht erreicht: {label}")


def testbereich():
    fresh(demo=True)
    tap("Körper", last=True)
    tap("Einstellungen und Backup")
    reach("Selbsttest starten")
    pictures = os.environ.get("UI_BILDER") == "1"
    adb("shell", "setprop", "debug.tealspoon.bilder", "1" if pictures else "0")
    tap("Selbsttest starten")
    time.sleep(3)
    shot("1-laeuft")
    # Während des Rundgangs nicht mit uiautomator dazwischenfunken, das Ergebnis steht im Protokoll.
    lines = []
    pages = []
    end = time.time() + 1300
    while time.time() < end:
        time.sleep(.3 if pictures else 4)
        log = adb("logcat", "-d", "-s", "Tealspoon")
        for page in re.findall(r"SEITE (.*)", log):
            if page not in pages:
                pages.append(page)
                shot(f"seite-{len(pages):03d}-" + re.sub(r"\W+", "_", page.strip()))
        lines = re.findall(r"Selbsttest: (OK|FEHLER) (.*)", log)
        if any(n.startswith("Protokoll") for _, n in lines):
            break
    for state, n in lines:
        print("SELBSTTEST", state, n.strip(), flush=True)
    for problem in re.findall(r"ENG (.*)", adb("logcat", "-d", "-s", "Tealspoon")):
        print("ENG", problem.strip(), flush=True)
    ok = find("Protokoll ist bereit", exact=False)
    shot("2-ergebnis")
    if not ok:
        raise Missing("Selbsttest wird nicht fertig")
    see("Alles bestanden")
    tap("Protokoll teilen")
    time.sleep(3)
    shot("3-teilen")


def erinnerung():
    fresh(demo=True)
    tap("Körper", last=True)
    tap("Einstellungen und Backup")
    reach("Sport-Erinnerung in 10 Sekunden")
    tap("Sport-Erinnerung in 10 Sekunden")
    time.sleep(16)
    adb("shell", "cmd", "statusbar", "expand-notifications")
    time.sleep(3)
    shot("1-benachrichtigung")
    tap("Hast du heute Sport gemacht?")
    see("Nein, heute nicht")
    shot("2-frage")
    tap("Ja, eintragen")
    see("Welche Sportart?")
    shot("3-sportart")


def nachricht_nein():
    """Direkt aus der Benachrichtigung mit Nein antworten, ohne die App zu öffnen."""
    fresh(demo=True)
    tap("Körper", last=True)
    tap("Einstellungen und Backup")
    reach("Sport-Erinnerung in 10 Sekunden")
    tap("Sport-Erinnerung in 10 Sekunden")
    adb("shell", "input", "keyevent", "3")
    time.sleep(16)
    adb("shell", "cmd", "statusbar", "expand-notifications")
    time.sleep(3)
    if not find("Nein", wait=3):  # eingeklappt
        tap("Hast du heute Sport gemacht?")
    else:
        tap("Nein")
    shot("1-beantwortet")
    adb("shell", "cmd", "statusbar", "collapse")
    start()
    back()
    tap("Heute", last=True)
    reach("Kein Sport")
    shot("2-kein-sport")


def drehen():
    """Beim Drehen und nach einem Neustart durch Android darf nichts Eingetipptes verloren gehen."""
    def turn(n):
        adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
        adb("shell", "settings", "put", "system", "user_rotation", str(n))
        time.sleep(4)
    fresh(demo=True)
    close_hint()
    tap("Produkte", last=True)
    tap("Produkt ohne Barcode hinzufügen")
    tap("Selbst anlegen")
    tap("Name")
    write("Drehkuchen")
    try:
        turn(1)
        shot("1-formular")
        see("Drehkuchen")
        turn(0)
        see("Drehkuchen")
        for _ in range(4):
            if not find("Rezepte", wait=2):
                back()
        shot("1b-produkte")
        tap("Heute", last=True)
        time.sleep(1)
        turn(1)
        shot("2-quer")
        tap("Produkt scannen")
        time.sleep(3)
        shot("3-scanner")
    finally:
        turn(0)
    adb("shell", "input", "keyevent", "3")
    time.sleep(2)
    adb("shell", "am", "kill", PKG)
    time.sleep(1)
    start()
    see("kcal übrig")
    shot("4-neustart")


def quellen():
    fresh(demo=True)
    tap("Körper", last=True)
    tap("Einstellungen und Backup")
    reach("So wird gerechnet")
    tap("So wird gerechnet")
    see("Grundumsatz ohne Körperfettanteil")
    shot("1-quellen")


def einrichtung():
    fresh(demo=False)
    see("Willkommen bei Tealspoon")
    shot("1-willkommen")
    tap("Einrichten")
    shot("2-formel")
    tap("Männlich")
    time.sleep(2)
    keys("14")
    shot("3-monat")  # Der Cursor muss jetzt schon im Monat stehen.
    keys("51990")
    shot("3-geburt")
    keys(">")
    see("Wie groß und wie schwer bist du?")
    time.sleep(1.5)
    keys("178>")
    shot("4-gewicht")
    keys("82")
    shot("4-groesse")
    keys(">")
    shot("5-alltag")
    tap("Sitzen, stehen und gehen")
    shot("6-koerperfett")
    tap("Weiß ich nicht")
    shot("7-ziel")
    tap("Langsam abnehmen")
    see("Tagesziel")
    shot("8-fertig")
    tap("Los geht's")
    see("Kleiner Rundgang")
    shot("rundgang-00")
    tap("Rundgang starten")
    for n in range(1, 20):
        time.sleep(1.2)
        shot(f"rundgang-{n:02d}")
        if find("Fertig", wait=1):
            break
        tap("Weiter")
    tap("Fertig")
    see("kcal übrig")
    shot("9-heute")


def woche():
    fresh(demo=True)
    close_hint()
    shot("1-heute")
    scroll()
    shot("2-geplant")
    scroll(-1100)
    scroll(-1100)
    tap("Woche")
    see("kcal am Tag")
    shot("3-woche")
    scroll()
    see("Essensplan")
    shot("4-bewegung")
    tap("Einkaufsliste", last=True)
    see("Obst und Gemüse")
    shot("5-liste")
    tap("Banane")
    shot("6-schon-da")
    tap("Kopieren")
    tap("Liste teilen")
    time.sleep(2)
    shot("7-teilen")
    back()
    back()
    scroll(-1100)
    scroll(-1100)
    tap("Monat")
    see("Tage notiert")
    shot("8-monat")


def angebote():
    fresh(demo=True)
    close_hint()
    tap("Produkte", last=True)
    tap("Rote Linsen")
    see("Eintragen")
    shot("1-produkt")
    tap("Angebote")
    see("alle Marken")
    see("Feldgut Linsen")
    shot("2-auswahl")
    tap("Linsen")
    time.sleep(6)
    shot("3-browser")
    top = adb("shell", "dumpsys", "activity", "activities")
    print("BROWSER", re.findall(r"(?:topResumedActivity|mResumedActivity).*", top)[:2], "marktguru" in top, flush=True)
    if "marktguru" not in top:
        raise Missing("marktguru nicht geöffnet")
    back()
    time.sleep(1)
    see("schon angesehen")
    shot("4-zurueck")
    back()
    back()
    tap("Heute", last=True)
    tap("Woche")
    scroll()
    tap("Einkaufsliste", last=True)
    see("Obst und Gemüse")
    shot("5-liste")
    tap("Angebote für Banane")
    see("Bananen")
    shot("6-banane")


def planen():
    fresh(demo=True)
    close_hint()
    tap("Nächster Tag")
    see("kcal geplant")
    shot("1-morgen")
    scroll()
    tap("Snacks")
    see("Snacks planen")
    tap("Proteinriegel Haselnuss")
    tap("Einplanen")
    time.sleep(1)
    reach("Diesen Tag kopieren")
    scroll(300)
    tap("Diesen Tag kopieren")
    shot("2-kopieren")


def naehrstoffe():
    fresh(demo=True)
    close_hint()
    for _ in range(3):
        scroll()
    shot("1-kurz-erklaert")
    for _ in range(3):
        scroll(-1100)
    tap("Nährstoffe:", exact=False)
    see("Am meisten aus")
    shot("2-oben")
    scroll()
    shot("3-unten")


def lizenzen():
    fresh(demo=True)
    tap("Einstellungen")
    shot("1-einstellungen")
    scroll()
    shot("2-ueber")
    tap("Lizenzen und Datenquellen")
    see("Koslowsky")
    shot("3-lizenzen")
    scroll()
    scroll()
    tap("SIL Open Font License 1.1")
    see("The Barlow Project Authors")
    shot("4-text")


def update():
    """Nach der Einrichtung die neue Version darüber installieren. Alles muss noch da sein."""
    def version():
        return re.search(r"versionName=(\S+)", adb("shell", "dumpsys", "package", PKG)).group(1)
    old = version()
    r = subprocess.run(["adb", "install", "-r", os.environ["UI_NEW_APK"]], capture_output=True, text=True, timeout=180)
    print("INSTALL", (r.stdout + r.stderr).strip()[-200:], flush=True)
    if "Success" not in r.stdout:
        raise Missing("Update abgelehnt: " + (r.stdout + r.stderr).strip()[-160:])
    print("VERSION", old, "->", version(), flush=True)
    if version() == old:
        raise Missing("Version unverändert")
    start()
    see("kcal übrig")
    shot("1-nach-dem-update")
    tap("Körper", last=True)
    see("2.512 kcal" if time.strftime("%Y%m%d") < "20270514" else "Tagesziel")  # ab dem Geburtstag im Mai rechnet die App mit einem Jahr mehr
    scroll()
    see("178 cm")
    see("82,0 kg")
    shot("2-angaben-noch-da")


def wischen():
    """Echte Wischgeste von Android: halten, abbrechen, loslassen. Während des Haltens entsteht ein Bild."""
    adb("shell", "cmd", "overlay", "enable", "com.android.internal.systemui.navbar.gestural")
    time.sleep(4)

    def finger(*moves):
        adb("shell", " && ".join(f"input motionevent {m}" for m in moves))

    def hold(name, edge="links"):
        a, b, c, d = (2, 130, 330, 560) if edge == "links" else (1078, 950, 750, 520)
        finger(f"DOWN {a} 1100", f"MOVE {b} 1100", f"MOVE {c} 1100", f"MOVE {d} 1100")
        time.sleep(1.2)
        shot(name)
        return a, b, c, d

    fresh(demo=True)
    close_hint()
    try:
        steps = [("1-produkte", ["Produkte"], "Name oder Marke"), ("2-produkt", ["Rote Linsen"], "Nährwerte")]
        for name, taps, there in steps:
            for x in taps:
                tap(x, last=True)
            see(there)
            a, b, c, d = hold(name + "-gehalten")
            finger(f"MOVE {c} 1100", f"MOVE {b} 1100", f"MOVE {a + 8} 1100", f"UP {a + 8} 1100")
            time.sleep(1)
            shot(name + "-abgebrochen")
            see(there)
        d = hold("3-produkt-rechts", "rechts")[3]
        finger(f"UP {d} 1100")
        time.sleep(1)
        see("Name oder Marke")
        shot("4-zurueck")
        tap("Rezepte", last=True)
        tap("Linsen-Bolognese")
        tap("Eintragen")
        time.sleep(1.5)
        d = hold("5-blatt-gehalten")[3]
        finger(f"UP {d} 1100")
        time.sleep(1.5)
        see("Zutaten")
        shot("6-blatt-zu")
    finally:
        adb("shell", "cmd", "overlay", "disable", "com.android.internal.systemui.navbar.gestural")
        time.sleep(3)


def update_laden():
    """Die App findet die neueste stabile Version auf GitHub und gibt sie an den Browser weiter."""
    fresh(demo=False)
    tap("Überspringen")
    tap("Überspringen")
    see("Neue Version", wait=30)
    shot("1-hinweis")
    tap("Herunterladen")
    time.sleep(5)
    shot("2-browser")
    top = adb("shell", "dumpsys", "activity", "activities")
    opened = [l.strip() for l in top.splitlines() if "Intent {" in l and "dat=https://github.com" in l]
    print("BROWSER", opened[:1], flush=True)
    if not opened:
        raise Missing("Der Browser öffnet sich nicht")
    if "REQUEST_INSTALL_PACKAGES" in adb("shell", "dumpsys", "package", PKG):
        raise Missing("Die App verlangt wieder die Berechtigung, Apps zu installieren")


def rezept_datei():
    """Ein geteiltes Rezept: Datei im Download-Ordner öffnen, ansehen, übernehmen."""
    fresh(demo=True)
    close_hint()
    recipe = {"tealspoon": 1, "name": "Omas Pfannkuchen", "portions": 3, "items": [
        {"amount": 250, "name": "Mehl vom Hof", "nutrition": {"kcal": 348, "protein": 10}},
        {"amount": 500, "name": "Milch vom Hof", "unit": "ml", "nutrition": {"kcal": 66, "protein": 3.4}}]}
    with open("/tmp/rezept.json", "w") as f:
        json.dump(recipe, f)
    adb("push", "/tmp/rezept.json", "/sdcard/Download/Rezept.json")
    tap("Rezepte")
    tap("Rezept aus Datei übernehmen")
    time.sleep(3)
    shot("1-auswahl")
    # Neuere Versionen beginnen bei "Zuletzt verwendet". Der Download-Ordner steht im Menü links oben.
    if not find("Rezept.json", wait=6):
        tap("Show roots")
        tap("Downloads", last=True)
        shot("1b-downloads")
    tap("Rezept.json", wait=15)
    see("Rezept übernehmen")
    shot("2-ansehen")
    tap("Rezept übernehmen")
    see("Zutaten hinzufügen")
    shot("3-uebernommen")
    # So kommt die Datei aus einem Chat: Eine andere App gibt sie weiter.
    adb("shell", "content", "insert", "--uri", "content://media/external/file", "--bind", "_display_name:s:Chat.json", "--bind", "mime_type:s:application/json", "--bind", "relative_path:s:Download/")
    for action in ("VIEW", "SEND"):
        found = adb("shell", "cmd", "package", "query-activities", "--brief", "-a", f"android.intent.action.{action}", "-t", "application/json", *(["-d", "content://chat/1"] if action == "VIEW" else []))
        print("EMPFANG", action, PKG in found, flush=True)
        if PKG not in found:
            raise Missing(f"{action} nicht angemeldet")
    tap("Rezept teilen")
    shot("4-teilen")
    tap("Als Rezeptdatei schicken")
    time.sleep(3)
    shot("5-auswahl")


FEATURES = [einrichtung, woche, planen, angebote, naehrstoffe, lizenzen, bedarf, scannen, ohne_barcode, tagebuch, rezepte, rezept_neu, pruefung, gewicht, sport, sport_nein_spaeter, erfolge, backup, quellen, testbereich, erinnerung, nachricht_nein, drehen, wischen, rezept_datei, update_laden] + ([update] if "UI_NEW_APK" in os.environ else [])

print(adb("install", "-r", "-g", APK))
# Der Emulator ist nach dem Start noch träge. Aufwärmen, und Hinweise des Systems ("System UI reagiert nicht") abschalten.
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
for _ in range(12):
    load = adb("shell", "cat", "/proc/loadavg").split()
    print("Auslastung", load[:1], flush=True)
    if load and float(load[0]) < 4:
        break
    time.sleep(10)
start()
time.sleep(8)
wanted = sys.argv[3:]
report = []
for f in FEATURES:
    if wanted and f.__name__ not in wanted:
        continue
    current = f.__name__
    try:
        f()
        result = "ok"
    except Missing as e:
        result = str(e)
    crash = [l for l in adb("logcat", "-d", "-v", "brief").splitlines() if (l.startswith("E/AndroidRuntime") and app_crashed()) or ("ANR in" in l and PKG in l)]
    if crash:
        result = "ABSTURZ: " + " | ".join(l.split("): ", 1)[-1] for l in crash[:12])
    if result != "ok":  # alles, was beim Suchen der Ursache hilft
        with open(f"{OUT}/{current}-log.txt", "w") as out:
            out.write(adb("logcat", "-d", "-v", "time", "-b", "main,system,crash,events"))
            out.write("\n\n" + adb("shell", "dumpsys", "activity", "activities")[:6000])
            out.write("\n\n" + adb("shell", "cat", "/proc/loadavg") + adb("shell", "cat", "/proc/meminfo")[:400])
    report.append(f"{current}: {result}")
    print("ERGEBNIS", report[-1], flush=True)
with open(f"{OUT}/bericht.txt", "w") as out:
    out.write("\n".join(report))
sys.exit(0 if all(r.endswith(": ok") for r in report) else 1)
