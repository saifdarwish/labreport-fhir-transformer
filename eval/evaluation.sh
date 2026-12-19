#!/usr/bin/env bash
# Evaluation nach festem Messprotokoll: wandelt alle Befunde des Testkorpus um und
# validiert sie in drei Laeufen: ohne Terminologieserver, mit Terminologieserver und
# ein zweites Mal mit Terminologieserver (Stabilitaet der Antworten). Jeder Lauf mit
# Terminologieserver beginnt mit einem leeren Zwischenspeicher.
#
# Aufruf:  VALIDATOR=<pfad>/validator_cli.jar eval/evaluation.sh AUSGABEORDNER [KORPUSORDNER...]
# Ohne Korpusordner werden die synthetischen Testbefunde und die Grenzfaelle verwendet.
# Anschliessend: python eval/auswertung.py AUSGABEORDNER
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${1:?Ausgabeordner fehlt}"
shift || true
if [ "$#" -eq 0 ]; then
  set -- "$ROOT/labfhir-app/src/test/resources/lx" "$ROOT/labfhir-app/src/test/resources/molis" "$ROOT/eval/grenzfaelle"
fi
: "${VALIDATOR:?VALIDATOR=<pfad>/validator_cli.jar setzen}"
TXSERVER="${TXSERVER:-https://tx.fhir.org}"
mkdir -p "$OUT"

{
  echo "Messprotokoll"
  echo "Beginn: $(date '+%Y-%m-%d %H:%M:%S %z')"
  echo "Programmstand: $(git -C "$ROOT" rev-parse --short HEAD 2>/dev/null || echo unbekannt)$(git -C "$ROOT" diff --quiet 2>/dev/null || echo ' (mit lokalen Aenderungen)')"
  echo "Java: $(java -version 2>&1 | head -1)"
  echo "Validator: $(basename "$VALIDATOR"), $(java -jar "$VALIDATOR" -version 2>/dev/null | grep -o 'Version [0-9.]*' | head -1 || true)"
  echo "Optionen: -version 4.0.1 -ig hl7.fhir.eu.laboratory#2.1.0 -tx n/a bzw. $TXSERVER, -txCache <leerer Ordner je Lauf>"
  echo "Korpus:"
  for d in "$@"; do echo "  $(basename "$(dirname "$d")")/$(basename "$d"): $(ls "$d"/*.xml | wc -l) Dateien"; done
} > "$OUT/messprotokoll.txt"

run() {
  local mode="$1"
  for d in "$@"; do
    [ "$d" = "$mode" ] && continue
    local group
    group="$(basename "$(dirname "$d")")_$(basename "$d")"
    case "$mode" in
      offline) VALIDATOR="$VALIDATOR" bash "$ROOT/eval/stapellauf.sh" "$d" "$OUT/$mode/$group" ;;
      *)       VALIDATOR="$VALIDATOR" TX="$TXSERVER" TXCACHE="$OUT/$mode/tx-cache" \
                 bash "$ROOT/eval/stapellauf.sh" "$d" "$OUT/$mode/$group" ;;
    esac
  done
}

run offline "$@"
for mode in tx tx-wiederholung; do
  rm -rf "$OUT/$mode/tx-cache"; mkdir -p "$OUT/$mode/tx-cache"
  run "$mode" "$@"
done
echo "Ende: $(date '+%Y-%m-%d %H:%M:%S %z')" >> "$OUT/messprotokoll.txt"
echo "Fertig: $OUT"
