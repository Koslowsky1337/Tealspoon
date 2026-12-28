#!/usr/bin/env bash
# Prüft, ob sich eine APK über eine andere installieren lässt: gleiche Signatur, höhere Versionsnummer.
#   tools/apk_pruefen.sh signatur app.apk            gibt den Fingerabdruck der Signatur aus
#   tools/apk_pruefen.sh update alt.apk neu.apk      endet mit Fehler, wenn das Update nicht möglich wäre
set -euo pipefail
sdk="$(ls -d "${ANDROID_HOME:?}"/build-tools/* | sort -V | tail -1)"
signatur() { "$sdk/apksigner" verify --print-certs "$1" | sed -n 's/.*certificate SHA-256 digest: //p' | head -1; }
nummer() { "$sdk/aapt2" dump badging "$1" | sed -n "s/^package:.* versionCode='\([0-9]*\)'.*/\1/p"; }
case "$1" in
  signatur) signatur "$2" ;;
  update)
    a="$(signatur "$2")"; b="$(signatur "$3")"
    echo "Signatur alt $a, Version $(nummer "$2")"
    echo "Signatur neu $b, Version $(nummer "$3")"
    [ -n "$a" ] && [ "$a" = "$b" ] || { echo "Die Signaturen unterscheiden sich."; exit 1; }
    [ "$(nummer "$3")" -gt "$(nummer "$2")" ] || { echo "Die neue Versionsnummer ist nicht höher."; exit 1; }
    ;;
esac
