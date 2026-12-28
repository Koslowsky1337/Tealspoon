#!/usr/bin/env bash
# Erzeugt den dauerhaften Signaturschlüssel. Aufruf: tools/neuer_schluessel.sh ordner
# SIGNATUR.txt enthält Passwort und Schlüssel in einer Zeile und kommt so in das GitHub Secret SIGNATUR.
set -euo pipefail
out="$1"
mkdir -p "$out"
PW="$(openssl rand -hex 24)"
export PW
if [ -n "${GITHUB_ACTIONS:-}" ]; then echo "::add-mask::$PW"; fi
keytool -genkeypair -keystore "$out/tealspoon-release.jks" -storetype PKCS12 -alias tealspoon -keyalg RSA -keysize 4096 -validity 20000 -dname "CN=Tealspoon" -storepass:env PW -keypass:env PW
printf '%s:%s' "$PW" "$(base64 -w0 "$out/tealspoon-release.jks")" > "$out/SIGNATUR.txt"
