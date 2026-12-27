#!/usr/bin/env python3
"""Wandelt die benötigten Fluent Emoji (flat, MIT-Lizenz, Microsoft) in eine kompakte Textdatei für die App um.

Quelle: npm-Paket @iconify-json/fluent-emoji-flat. Aufruf: python3 tools/food_icons.py icons.json namen.txt ausgabe.tsv
Zeile: Name, dann je Form "Farbe|Deckkraft|evenodd oder nonzero|Pfad", getrennt durch Tabulatoren. Raster 32 x 32."""
import json
import math
import re
import sys
import xml.etree.ElementTree as ET

icons = json.load(open(sys.argv[1]))["icons"]
names = open(sys.argv[2]).read().split()


def ellipse(cx, cy, rx, ry, turn=0.0):
    dx, dy = rx * math.cos(turn), rx * math.sin(turn)
    deg = math.degrees(turn)
    return f"M{cx - dx:.3f} {cy - dy:.3f}A{rx} {ry} {deg:.2f} 1 0 {cx + dx:.3f} {cy + dy:.3f}A{rx} {ry} {deg:.2f} 1 0 {cx - dx:.3f} {cy - dy:.3f}Z"


def rect(x, y, w, h, r):
    r = min(r, w / 2, h / 2)
    return (f"M{x + r} {y}H{x + w - r}A{r} {r} 0 0 1 {x + w} {y + r}V{y + h - r}A{r} {r} 0 0 1 {x + w - r} {y + h}H{x + r}A{r} {r} 0 0 1 {x} {y + h - r}V{y + r}A{r} {r} 0 0 1 {x + r} {y}Z"
            if r else f"M{x} {y}H{x + w}V{y + h}H{x}Z")


def walk(e, fill, alpha, defs, out):
    tag = e.tag.split("}")[-1]
    if tag == "defs":
        return
    fill = e.get("fill", fill)
    alpha *= float(e.get("opacity", 1)) * float(e.get("fill-opacity", 1))
    f = lambda k, d=0.0: float(e.get(k, d))
    d = None
    if tag == "use":
        return walk(defs[(e.get("href") or e.get("{http://www.w3.org/1999/xlink}href"))[1:]], fill, alpha, defs, out)
    if e.get("stroke") or (e.get("transform") and tag != "ellipse"):
        raise ValueError("nicht unterstützt: " + ET.tostring(e).decode()[:120])
    if tag == "path":
        d = e.get("d")
    elif tag == "circle":
        d = ellipse(f("cx"), f("cy"), f("r"), f("r"))
    elif tag == "ellipse":
        cx, cy, turn = f("cx"), f("cy"), 0.0
        if e.get("transform"):
            m = re.fullmatch(r"rotate\((\S+) (\S+) (\S+)\)", e.get("transform"))
            if not m or abs(float(m[2]) - cx) > .01 or abs(float(m[3]) - cy) > .01:
                raise ValueError(e.get("transform"))
            turn = math.radians(float(m[1]))
        d = ellipse(cx, cy, f("rx"), f("ry"), turn)
    elif tag == "rect":
        d = rect(f("x"), f("y"), f("width"), f("height"), f("rx"))
    if d and fill != "none":
        c = fill.lstrip("#")
        c = "".join(x * 2 for x in c) if len(c) == 3 else c
        assert re.fullmatch("[0-9a-f]{6}", c), fill
        out.append(f"{c}|{alpha:g}|{e.get('fill-rule', 'nonzero')}|{d}")
    for child in e:
        walk(child, fill, alpha, defs, out)


with open(sys.argv[3], "w") as f:
    for n in names:
        try:
            root = ET.fromstring(f'<svg xmlns="http://www.w3.org/2000/svg">{icons[n]["body"]}</svg>')
            out = []
            walk(root, "#000", 1.0, {e.get("id"): e for e in root.iter() if e.get("id")}, out)
            f.write("\t".join([n, *out]) + "\n")
        except (KeyError, ValueError) as err:
            print("ausgelassen:", n, err)
