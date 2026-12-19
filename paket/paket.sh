#!/usr/bin/env bash
# Baut das Installationspaket: einen Ordner LabFHIR/ mit Oberflaeche (LabFHIR.exe),
# Kommandozeile (labfhir-cli.exe), eingebauter Java-Laufzeit und dem HL7 FHIR Validator.
# Auf dem Zielrechner ist keine weitere Software noetig.
#
# Aufruf:  JAVA_HOME=<jdk-21> VALIDATOR=<pfad>/validator_cli.jar paket/paket.sh [AUSGABEORDNER]
# Voraussetzung: 'mvn package' wurde ausgefuehrt. Das Paket entsteht fuer das Betriebssystem,
# auf dem das Skript laeuft.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${1:-$ROOT/paket/ausgabe}"
JAR="$ROOT/labfhir-app/target/labfhir-app-0.1.0-SNAPSHOT-all.jar"
: "${JAVA_HOME:?JAVA_HOME auf ein JDK 21 setzen}"
: "${VALIDATOR:?VALIDATOR auf validator_cli.jar setzen}"
[ -f "$JAR" ] || { echo "Programm fehlt, zuerst 'mvn package' ausführen" >&2; exit 1; }
[ -f "$VALIDATOR" ] || { echo "Validator nicht gefunden: $VALIDATOR" >&2; exit 1; }

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$WORK/in"
cp "$JAR" "$WORK/in/"

# Laufzeit mit allen Modulen, die Konverter und Validator brauchen. Die Programme in bin/
# bleiben erhalten, weil der Validator mit dem java der eingebauten Laufzeit gestartet wird.
"$JAVA_HOME/bin/jlink" \
    --add-modules java.se,jdk.unsupported,jdk.crypto.ec,jdk.crypto.cryptoki,jdk.zipfs,jdk.charsets,jdk.localedata,jdk.javadoc,jdk.net,jdk.management \
    --strip-debug --no-header-files --no-man-pages \
    --output "$WORK/runtime"

printf 'win-console=true\n' > "$WORK/cli.properties"
rm -rf "$OUT/LabFHIR"
mkdir -p "$OUT"
"$JAVA_HOME/bin/jpackage" --type app-image --name LabFHIR --app-version 0.1.0 \
    --input "$WORK/in" --main-jar "$(basename "$JAR")" --main-class at.darwish.labfhir.app.Main \
    --runtime-image "$WORK/runtime" \
    --add-launcher "labfhir-cli=$WORK/cli.properties" \
    --dest "$OUT"

# Validator neben die Startprogramme legen, nicht in den Klassenpfad
mkdir -p "$OUT/LabFHIR/validator"
cp "$VALIDATOR" "$OUT/LabFHIR/validator/validator_cli.jar"
cat > "$OUT/LabFHIR/validator/LIESMICH.txt" <<'TXT'
HL7 FHIR Validator (validator_cli.jar), unveraendert mitgeliefert.
Quelle: https://github.com/hapifhir/org.hl7.fhir.core
Lizenz: Apache License 2.0
TXT
cp "$ROOT/LICENSE" "$ROOT/NOTICE" "$OUT/LabFHIR/"
echo "Paket erstellt: $OUT/LabFHIR"
