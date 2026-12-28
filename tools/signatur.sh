# Wird mit "." eingelesen. Macht aus dem Secret SIGNATUR die Schlüsseldatei für Gradle. Ohne Secret passiert nichts.
if [ -n "${SIGNATUR:-}" ]; then
  signatur="$(printf '%s' "$SIGNATUR" | tr -d '[:space:]')"
  case "$signatur" in
    *:*) ;;
    *) echo "::error::Das Secret SIGNATUR ist unvollständig. Bitte den ganzen Inhalt von SIGNATUR.txt einfügen."; exit 1 ;;
  esac
  vorn="${signatur%%:*}"
  export TEALSPOON_KEYSTORE_PASSWORD="$vorn"
  export TEALSPOON_KEYSTORE_FILE="${RUNNER_TEMP:-/tmp}/release.jks"
  echo "::add-mask::$TEALSPOON_KEYSTORE_PASSWORD"
  printf '%s' "${signatur#*:}" | base64 -d > "$TEALSPOON_KEYSTORE_FILE" || { echo "::error::Das Secret SIGNATUR ist beschädigt. Bitte SIGNATUR.txt neu einfügen."; exit 1; }
  keytool -list -keystore "$TEALSPOON_KEYSTORE_FILE" -alias tealspoon -storepass:env TEALSPOON_KEYSTORE_PASSWORD > /dev/null || { echo "::error::Schlüssel und Passwort im Secret SIGNATUR passen nicht zusammen."; exit 1; }
  unset signatur vorn
fi
