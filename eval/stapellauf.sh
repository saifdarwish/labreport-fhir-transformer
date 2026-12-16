#!/usr/bin/env bash
# Stapellauf: wandelt alle Befunde eines Ordners um, prüft sie optional mit dem
# HL7-Validator und schreibt eine Zusammenfassung als CSV.
#
# Aufruf:  eval/stapellauf.sh [EINGANGSORDNER] [AUSGABEORDNER]
# Ohne Angabe werden die synthetischen Testbefunde verwendet.
# Mit gesetzter Umgebungsvariable VALIDATOR=<pfad>/validator_cli.jar wird jedes
# Bundle validiert (offline, ohne Terminologieserver; mit TX=https://tx.fhir.org
# zusätzlich gegen den Terminologieserver).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
IN="${1:-$ROOT/labfhir-app/src/test/resources/lx}"
OUT="${2:-$ROOT/eval/ausgabe}"
JAR="$ROOT/labfhir-app/target/labfhir-app-0.1.0-SNAPSHOT-all.jar"
[ -f "$JAR" ] || { echo "Programm fehlt, zuerst 'mvn package' ausführen" >&2; exit 1; }
mkdir -p "$OUT"

SUMMARY="$OUT/zusammenfassung.csv"
echo "datei;ergebnisse;vollstaendig;mit_verlust;nicht_abgebildet;verworfen;fehler;warnungen" > "$SUMMARY"

for f in "$IN"/*.xml; do
  name="$(basename "$f" .xml)"
  args=(convert --in "$f" --out "$OUT/$name.json" --report "$OUT/$name.html")
  [ -n "${VALIDATOR:-}" ] && args+=(--validator "$VALIDATOR")
  [ -n "${TX:-}" ] && args+=(--tx "$TX")
  java -jar "$JAR" "${args[@]}" > "$OUT/$name.log" 2>&1 || true

  count() { grep -o "$1=[0-9]*" "$OUT/$name.log" | head -1 | cut -d= -f2 || true; }
  results="$(grep -o '[0-9]* Ergebnisse' "$OUT/$name.log" | head -1 | cut -d' ' -f1 || true)"
  errors="$(grep -o 'Validierung: [0-9]* Fehler' "$OUT/$name.log" | grep -o '[0-9]*' || true)"
  warnings="$(grep -o '[0-9]* Warnungen' "$OUT/$name.log" | head -1 | cut -d' ' -f1 || true)"
  echo "$name;${results:-};$(count MAPPED);$(count LOSSY);$(count UNMAPPED);$(count DROPPED);${errors:-};${warnings:-}" >> "$SUMMARY"
  echo "$name umgewandelt"
done

echo "Zusammenfassung: $SUMMARY"
