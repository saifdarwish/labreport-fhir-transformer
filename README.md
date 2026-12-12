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

Weitere Hinweise zur Verwendung folgen mit den nächsten Entwicklungsschritten.
