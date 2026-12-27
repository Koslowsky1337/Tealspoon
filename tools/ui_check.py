#!/usr/bin/env python3
"""Klickt sich auf einem Android-Emulator durch die Test-App, macht Screenshots und meldet Abstürze.
Aufruf: python3 tools/ui_check.py app-debug.apk ausgabeordner"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APK, OUT = sys.argv[1], sys.argv[2]
PKG = "app.tealspoon.test"
os.makedirs(OUT, exist_ok=True)
problems = []


def adb(*a, binary=False):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=120)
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
        for n in nodes():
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
        problems.append(f"nicht gefunden: {label}")
        print("::warning::nicht gefunden:", label)
        shot("fehlt-" + re.sub(r"\W+", "_", label))
        return False
    adb("shell", "input", "tap", str(p[0]), str(p[1]))
    time.sleep(1.0)
    return True


def see(label, exact=False, wait=12):
    if not find(label, exact, wait):
        problems.append(f"nicht zu sehen: {label}")
        print("::warning::nicht zu sehen:", label)
        shot("fehlt-" + re.sub(r"\W+", "_", label))


def write(text):
    adb("shell", "input", "text", text.replace(" ", "%s"))
    time.sleep(0.6)


def shot(name):
    time.sleep(0.7)
    with open(f"{OUT}/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))
    print("Bild", name)


def back():
    adb("shell", "input", "keyevent", "4")
    time.sleep(0.8)


def scroll(d=1100):
    adb("shell", "input", "swipe", "540", "1700", "540", str(1700 - d), "400")
    time.sleep(0.8)


def start(activity="MainActivity"):
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/app.tealspoon.{activity}")
    time.sleep(2.5)


print(adb("install", "-r", "-g", APK))
adb("logcat", "-c")

# --- Teil 1: neue Nutzerin, alles von Hand ---
start()
shot("01-leer")
tap("Angaben eintragen")
tap("Weiblich")
tap("Größe")
write("168")
tap("Speichern")
tap("Gewicht", exact=True)
if find("Speichern", wait=3) is None:  # Reiter statt Zeile getroffen
    tap("Gewicht eintragen")
write("64,5")
tap("Speichern")
tap("Bedarf")
tap("Geburtsdatum")
shot("02-geburtsdatum")
tap("Datum", exact=False, wait=4)
write("14051990")
shot("02b-geburtsdatum")
tap("Übernehmen")
see("Tagesziel")
shot("03-bedarf-neu")
tap("Produkt scannen")
time.sleep(3)
shot("04-scanner")
tap("Barcode")
write("4000540000108")
adb("shell", "input", "keyevent", "66")
tap("Suchen")
see("Nährwerte", wait=25)
time.sleep(4)
shot("05-gescannt")
tap("Eintragen")
time.sleep(1)
shot("06-menge")
tap("Heute eintragen")
time.sleep(1)
shot("07-heute-erster-eintrag")

# --- Teil 2: gefüllte App ---
adb("shell", "pm", "clear", PKG)
adb("shell", "pm", "grant", PKG, "android.permission.CAMERA")
adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")
start("DemoActivity")
time.sleep(6)
shot("10-heute")
tap("Ja")
shot("11-sportarten")
tap("Joggen, eigenes Tempo")
shot("12-sport")
tap("Sport speichern")
time.sleep(5)
shot("13-heute-mit-sport")
scroll()
shot("14-heute-unten")
tap("Produkte", last=True)
shot("15-produkte")
tap("Prüfen 1")
tap("Vollkornspaghetti")
shot("16-pruefung")
tap("Neue Werte übernehmen")
time.sleep(5)
tap("Produkt ohne Barcode hinzufügen")
tap("Apfel, Reis, Skyr", exact=False)
write("ei")
time.sleep(1.5)
shot("17-suche")
back()
back()
tap("Rezepte", last=True)
shot("18-rezepte")
tap("Linsen-Bolognese")
shot("19-rezept")
tap("Eintragen")
shot("20-rezept-eintragen")
back()
back()
tap("Körper", last=True)
shot("21-bedarf")
scroll()
shot("22-bedarf-unten")
scroll(-1100)
tap("Gewicht")
shot("23-gewicht")
tap("Sport")
shot("24-sport")
scroll()
shot("25-sport-unten")
tap("Heute", last=True)
scroll(-1100)
tap("Erfolge")
shot("26-erfolge")
back()
tap("Körper", last=True)
tap("Einstellungen und Backup")
shot("27-einstellungen")
tap("So wird gerechnet")
shot("28-quellen")

log = adb("logcat", "-d", "-v", "brief")
crash = [l for l in log.splitlines() if l.startswith("E/AndroidRuntime")]
with open(f"{OUT}/bericht.txt", "w") as f:
    f.write("\n".join(problems + crash))
print("\n".join(crash[:60]))
print("Probleme:", problems)
sys.exit(1 if crash else 0)
