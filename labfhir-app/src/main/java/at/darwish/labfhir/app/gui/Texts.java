package at.darwish.labfhir.app.gui;

import at.darwish.labfhir.core.fhir.TransformationLog.Outcome;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.Observation;
import org.hl7.fhir.r4.model.Resource;

import java.math.BigDecimal;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** German display texts for the interface. Kept separate so they can be tested without a window. */
final class Texts {

    private static final Pattern LOCATION = Pattern.compile(
            "^Bundle\\.entry\\[(\\d+)]\\.resource(?:/\\*[A-Za-z]+/[^*]*\\*/)?(.*)$");

    private Texts() {
    }

    static String outcome(Outcome o) {
        return switch (o) {
            case MAPPED -> "Vollständig";
            case LOSSY -> "Mit Verlust";
            case UNMAPPED -> "Nicht abgebildet";
            case DROPPED -> "Verworfen";
        };
    }

    static String severity(String s) {
        return switch (s == null ? "" : s) {
            case "fatal", "error" -> "Fehler";
            case "warning" -> "Warnung";
            default -> "Hinweis";
        };
    }

    /** Readable name of a log scope: the test name for a result, otherwise a German label. */
    static String scope(String scope, Map<String, String> testNames) {
        if (scope == null) {
            return "";
        }
        return switch (scope) {
            case "patient" -> "Patient";
            case "laboratory" -> "Labor";
            case "requester" -> "Auftraggeber";
            case "specimen" -> "Probe";
            case "order" -> "Auftrag";
            case "report" -> "Befund";
            default -> testNames.getOrDefault(scope, scope);
        };
    }

    /** German label of a log element; unknown names are shown unchanged. */
    static String element(String item) {
        if (item == null) {
            return "";
        }
        return switch (item) {
            case "identifier" -> "Kennung";
            case "name" -> "Name";
            case "organization" -> "Organisation";
            case "type" -> "Art";
            case "collection" -> "Abnahme";
            case "requested-tests" -> "Anforderungen";
            case "attester" -> "Freigabe";
            case "note" -> "Hinweistext";
            case "timestamps" -> "Zeitpunkte";
            case "accreditation" -> "Akkreditierung";
            case "category" -> "Kategorie";
            case "code" -> "Code";
            case "effective" -> "Messzeitpunkt";
            case "interpretation" -> "Bewertung";
            case "performer" -> "Durchführende Stelle";
            case "referenceRange" -> "Referenzbereich";
            case "result" -> "Ergebnis";
            case "status" -> "Status";
            case "unit" -> "Einheit";
            case "value" -> "Wert";
            default -> item;
        };
    }

    /** Decimal with comma, as used in Austrian lab reports; the scale of the source is kept. */
    static String number(BigDecimal value) {
        return value == null ? "" : value.toPlainString().replace('.', ',');
    }

    /** Index of the bundle entry a validator location points to, or -1. */
    static int entryIndex(String location) {
        Matcher m = location == null ? null : LOCATION.matcher(location);
        return m != null && m.matches() ? Integer.parseInt(m.group(1)) : -1;
    }

    /**
     * Turns a validator location such as {@code Bundle.entry[7].resource/*Observation/<id>*\/.code}
     * into "Ergebnis: pH venös › code".
     */
    static String location(String location, Bundle bundle) {
        Matcher m = location == null ? null : LOCATION.matcher(location);
        if (m == null || !m.matches()) {
            return location == null ? "" : location;
        }
        int index = Integer.parseInt(m.group(1));
        String path = m.group(2).startsWith(".") ? m.group(2).substring(1) : m.group(2);
        String name = index < bundle.getEntry().size() ? resourceLabel(bundle.getEntry().get(index).getResource())
                : "Eintrag " + index;
        return path.isEmpty() ? name : name + " › " + path;
    }

    /**
     * Location column for a group of equal messages: the single location, or how many
     * results or places are affected.
     */
    static String locations(java.util.List<String> locations, Bundle bundle) {
        if (locations.size() == 1) {
            return location(locations.getFirst(), bundle);
        }
        boolean allResults = locations.stream().allMatch(l -> {
            int i = entryIndex(l);
            return i >= 0 && i < bundle.getEntry().size()
                    && bundle.getEntry().get(i).getResource() instanceof Observation;
        });
        long distinct = locations.stream().map(Texts::entryIndex).distinct().count();
        return allResults ? distinct + (distinct == 1 ? " Ergebnis" : " Ergebnisse")
                : locations.size() + " Stellen";
    }

    static String resourceLabel(Resource r) {
        if (r == null) {
            return "";
        }
        return switch (r.getResourceType()) {
            case Observation -> "Ergebnis: " + ((Observation) r).getCode().getText();
            case Composition -> "Dokument (Composition)";
            case DiagnosticReport -> "Befund (DiagnosticReport)";
            case Patient -> "Patient";
            case Organization -> "Organisation";
            case Specimen -> "Probe (Specimen)";
            case ServiceRequest -> "Auftrag (ServiceRequest)";
            default -> r.getResourceType().name();
        };
    }
}
