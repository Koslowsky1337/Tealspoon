#!/usr/bin/env python3
"""Macht aus der Excel-Datei des Bundeslebensmittelschlüssels 4.0 die kompakte Liste für die App.

Aufruf:  python3 tools/bls_to_tsv.py BLS_4_0_Daten_2025_DE.xlsx app/src/main/assets/bls.tsv
Quelle:  Max Rubner-Institut (2025): Bundeslebensmittelschlüssel (BLS), Version 4.0. Karlsruhe.

Spalten: Code, Name, kcal, Eiweiß, Fett, gesättigt, Kohlenhydrate, Zucker, Ballaststoffe, Salz (pro 100 g)
'-' heißt keine Angabe und bleibt leer. Spuren und Werte unter der Nachweisgrenze werden 0.
"""
import sys
import openpyxl

WANT = ["ENERCC", "PROT625", "FAT", "FASAT", "CHO", "SUGAR", "FIBT", "NACL"]

def cell(v, digits):
    if isinstance(v, (int, float)):
        s = f"{v:.{digits}f}"
        return s.rstrip("0").rstrip(".") if "." in s else s
    t = str(v).strip()
    if t == "TR" or t.startswith("<LO"):
        return "0"
    if t in ("-", "", "None"):
        return ""
    raise ValueError(f"unerwarteter Wert: {t!r}")

rows = openpyxl.load_workbook(sys.argv[1], read_only=True).active.iter_rows(values_only=True)
head = [str(c) for c in next(rows)]
col = {w: next(i for i, h in enumerate(head) if h.split()[0] == w and "Datenherkunft" not in h and "Referenz" not in h) for w in WANT}
n = 0
with open(sys.argv[2], "w", encoding="utf-8", newline="\n") as out:
    for r in rows:
        values = [cell(r[col[w]], 0 if w == "ENERCC" else 3 if w == "NACL" else 2) for w in WANT]
        if not values[0] or not values[1]:
            print("ohne Energie oder Eiweiß übersprungen:", r[0], r[1])
            continue
        out.write("\t".join([r[0], " ".join(str(r[1]).split())] + values) + "\n")
        n += 1
print(n, "Lebensmittel")
