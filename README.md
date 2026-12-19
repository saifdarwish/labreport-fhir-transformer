# Laborbefund FHIR Transformer

Dieses Programm wandelt Laborbefunde aus einem Laborinformationssystem (LIS) in ein
einheitliches, europaweit vorgesehenes Format um und prüft das Ergebnis.

Entstanden im Rahmen einer Bachelorarbeit an der Universität Wien (Fakultät für
Informatik), betreut an der Medizinischen Universität Wien.

## Worum geht es?

Laborsysteme speichern Befunde in eigenen, herstellerspezifischen Formaten. Für den
europäischen Gesundheitsdatenraum (EHDS) sollen Laborbefunde künftig in einem
gemeinsamen Format ausgetauscht werden. Der führende Kandidat dafür ist der
"HL7 Europe Laboratory Report Implementation Guide", der auf dem Standard HL7 FHIR
aufbaut.

Der Transformer liest einen Befund im Format des Laborsystems, überträgt ihn in ein
neutrales Zwischenmodell und erzeugt daraus ein FHIR-Dokument nach diesem Leitfaden.
Anschließend wird das Dokument mit dem offiziellen HL7-Validator geprüft. Zusätzlich
protokolliert das Programm für jedes Feld, ob es vollständig, nur teilweise oder gar
nicht übertragen werden konnte. Diese Auswertung bildet die Grundlage der Arbeit.

```
Befund-XML (Laborsystem)
        |
        v
  Eingangsadapter          ein Adapter pro Quellformat
        |
        v
  Zwischenmodell           angelehnt an das EHDS-Logikmodell (Xt-EHR)
        |
        v
  FHIR-Erzeugung           Codes nach LOINC, Einheiten nach UCUM
        |
        v
  Validierung              HL7 FHIR Validator gegen den EU Laboratory Report IG
```

## Hinweis zu den Eingangsformaten

Die beiden unterstützten Eingangsformate sind herstellereigen und für eine bestimmte
Installation konfiguriert. Die Adapter sind daher eine Fallstudie für diese
Installation und keine allgemeine Schnittstelle zu den jeweiligen Produkten.
Übertragbar sind das Zwischenmodell, die Abbildungsregeln und die Auswertung.

Das Repository enthält ausschließlich synthetische bzw. anonymisierte Testdaten.

## Aufbau des Repositorys

| Ordner | Inhalt |
|---|---|
| `labfhir-core` | Zwischenmodell, Abbildung auf LOINC und UCUM, FHIR-Erzeugung, Validierung |
| `labfhir-adapter-lx` | Eingangsadapter für das Befund-XML des neuen Laborsystems |
| `labfhir-adapter-molis` | Eingangsadapter für das Befund-XML des bisherigen Laborsystems |
| `labfhir-app` | Kommandozeile und Desktop-Oberfläche |
| `docs` | Entwurfsdokumentation (Diagramme) |
| `eval` | Stapellauf für die Auswertung und Ergebnisse mit den synthetischen Testbefunden |

## Verwendete Standards und Versionen

| Bestandteil | Version |
|---|---|
| HL7 FHIR | R4 (4.0.1) |
| HL7 Europe Laboratory Report IG | 2.1.0 |
| Xt-EHR Logical Models | 1.0.0 |
| LOINC | 2.83 |
| UCUM | 2.2 |
| HL7 FHIR Validator | 7.0.5 |
| HAPI FHIR | 8.12.1 |

Die Versionen sind für die Dauer der Arbeit festgelegt.

## Bauen und Ausführen

Voraussetzungen: Java 21 und Maven 3.9.

```
mvn verify
```

Danach liegt das ausführbare Programm unter `labfhir-app/target/labfhir-app-0.1.0-SNAPSHOT-all.jar`.

### Installationspaket

Das Skript `paket/paket.sh` baut einen Ordner `LabFHIR/`, der ohne installiertes Java läuft:
Oberfläche (`LabFHIR.exe`), Kommandozeile (`labfhir-cli.exe`), eingebaute Java-Laufzeit und
der HL7-Validator. Benötigt werden ein JDK 21 und die Datei `validator_cli.jar`:

```
JAVA_HOME=<jdk-21> VALIDATOR=<pfad>/validator_cli.jar paket/paket.sh
```

Im Paket findet die Oberfläche den Validator selbst; auf der Kommandozeile genügt `--validate`:

```
LabFHIR/labfhir-cli.exe convert -i befund.xml -o bundle.json --validate
```

### Desktop-Oberfläche

Ohne Argumente gestartet öffnet sich die Oberfläche:

```
java -jar labfhir-app/target/labfhir-app-0.1.0-SNAPSHOT-all.jar
```

Einen Befund öffnen (Strg+O) oder in das Fenster ziehen. Oben zeigen drei Kennzeichen,
wie viele Ergebnisse gefunden wurden, wie vollständig die Übertragung war und ob das
Bundle gültig ist. Die Reiter enthalten:

- **Ergebnisse:** Tabelle der Werte; darunter alle Details zum gewählten Ergebnis
  (Codes, Einheit, Messzeitpunkt, Abweichungen bei der Übertragung, Meldungen des Validators)
- **Protokoll:** jede Angabe mit Status (vollständig, mit Verlust, nicht abgebildet, verworfen),
  auf Wunsch nur die Abweichungen
- **Validierung:** Meldungen des HL7-Validators (F5), gleiche Meldungen zusammengefasst
- **FHIR-Bundle (JSON)** und **Befund (XML)** mit Hervorhebung und Zeilennummern

Bundle (Strg+S) und HTML-Bericht (Strg+Umschalt+S) lassen sich speichern. Für die
Validierung wird beim ersten Mal nach dem Pfad zu `validator_cli.jar` gefragt, außer im
Installationspaket, das den Validator mitbringt.

### Kommandozeile

Einen Befund umwandeln (das Quellformat wird automatisch erkannt):

```
java -jar labfhir-app/target/labfhir-app-0.1.0-SNAPSHOT-all.jar convert \
    --in labfhir-app/src/test/resources/lx/lx_bga_venoes_synthetisch.xml \
    --out bundle.json
```

Das Programm schreibt das FHIR-Bundle und gibt das Transformations-Protokoll aus:
welche Angaben vollständig, mit Verlust oder gar nicht übertragen wurden.

Mit Prüfung durch den offiziellen HL7-Validator (dieser muss separat heruntergeladen
werden: `validator_cli.jar`, Version 7.0.5):

```
java -jar labfhir-app/target/labfhir-app-0.1.0-SNAPSHOT-all.jar convert \
    --in <befund.xml> --out bundle.json --report bericht.html \
    --validator <pfad>/validator_cli.jar
```

Ohne weitere Angabe prüft der Validator nur die Struktur. Mit `--tx https://tx.fhir.org`
werden zusätzlich die Codes gegen einen Terminologieserver geprüft.

Die Tests enthalten eine Prüfung mit dem Validator, die nur läuft, wenn sein Pfad
angegeben wird:

```
mvn verify -Dlabfhir.validator=<pfad>/validator_cli.jar
```

## Abbildungstabellen

| Datei | Inhalt |
|---|---|
| `labfhir-adapter-lx/src/main/resources/lx/codes-testkorpus.csv` | lokale Testcodes und Material auf LOINC, mit Angabe der Äquivalenz |
| `labfhir-core/src/main/resources/labfhir/units.csv` | lokale Einheiten auf UCUM |
| `labfhir-core/src/main/resources/labfhir/specimen-types.csv` | lokale Materialcodes auf SNOMED CT |
| `labfhir-core/src/main/resources/labfhir/sections.csv` | Befundgruppen auf LOINC-Sektionscodes |

Das Repository enthält nur die Codes der Testbefunde.

## Auswertung wiederholen

Das Skript `eval/stapellauf.sh` wandelt alle Befunde eines Ordners um und schreibt je
Befund das Bundle, einen HTML-Bericht, die Programmausgabe und am Ende eine
Zusammenfassung als CSV (Anzahl der Ergebnisse, Angaben je Status, Fehler und
Warnungen des Validators).

```
mvn package
VALIDATOR=<pfad>/validator_cli.jar eval/stapellauf.sh
```

Ohne Angabe eines Ordners werden die synthetischen Testbefunde verwendet; das
Ergebnis dieses Laufs liegt in `eval/ergebnisse-synthetisch.csv`. Die Ausgaben
landen in `eval/ausgabe/` und werden nicht versioniert.

## Lizenz

Der Quellcode steht unter der MIT-Lizenz (siehe `LICENSE`). Für die enthaltenen
Codes aus LOINC, SNOMED CT, UCUM und ELGA gelten deren eigene Bedingungen
(siehe `NOTICE`).
