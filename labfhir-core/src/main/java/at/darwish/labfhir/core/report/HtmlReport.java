package at.darwish.labfhir.core.report;

import at.darwish.labfhir.core.fhir.TransformationLog;
import at.darwish.labfhir.core.model.LabReport;
import at.darwish.labfhir.core.validation.ValidationResult;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.Coding;
import org.hl7.fhir.r4.model.Observation;

import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * Writes a self-contained HTML page summarising one conversion: the report, the results
 * with their target codes, the transformation log and the validation outcome.
 */
public final class HtmlReport {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private HtmlReport() {
    }

    /**
     * @param report          the report in the intermediate model
     * @param bundle          the generated bundle
     * @param log             the transformation log
     * @param validation      the validation result, or {@code null} if not validated
     * @param validationMode  description of the validation mode, may be {@code null}
     */
    public static String render(LabReport report, Bundle bundle, TransformationLog log,
                                ValidationResult validation, String validationMode) {
        StringBuilder h = new StringBuilder(32_000);
        h.append("<!DOCTYPE html>\n<html lang=\"de\">\n<head>\n<meta charset=\"utf-8\">\n")
                .append("<title>Transformationsbericht</title>\n<style>\n")
                .append("body{font-family:Segoe UI,Arial,sans-serif;margin:24px;color:#222;max-width:1200px}")
                .append("h1{font-size:22px}h2{font-size:17px;margin-top:28px;border-bottom:1px solid #ccc;padding-bottom:4px}")
                .append("table{border-collapse:collapse;width:100%;font-size:13px}")
                .append("th,td{border:1px solid #ddd;padding:4px 6px;text-align:left;vertical-align:top}")
                .append("th{background:#f2f2f2}.MAPPED{color:#1b6e2e}.LOSSY{color:#9a6200}")
                .append(".UNMAPPED,.error,.fatal{color:#b00020}.DROPPED{color:#666}.warning{color:#9a6200}")
                .append(".kv td:first-child{width:220px;font-weight:600}.small{color:#666;font-size:12px}")
                .append("\n</style>\n</head>\n<body>\n");

        h.append("<h1>Transformationsbericht</h1>\n");
        h.append("<table class=\"kv\">\n");
        kv(h, "Quellformat", report.sourceId());
        kv(h, "Titel", report.title());
        kv(h, "Erstellt", report.issuedAt() != null ? TS.format(report.issuedAt()) : null);
        kv(h, "Patient", (nz(report.patient().givenName()) + " " + nz(report.patient().familyName())).strip());
        kv(h, "Labor", report.laboratory() != null ? report.laboratory().name() : null);
        kv(h, "Einsender", report.requester() != null ? report.requester().name() : null);
        kv(h, "Laborfreigabe", report.labValidated() ? "ja" : "nein (nur gemessen)");
        kv(h, "Ergebnisse in der Quelle", String.valueOf(report.results().size()));
        kv(h, "Ressourcen im Bundle", String.valueOf(bundle.getEntry().size()));
        h.append("</table>\n");

        h.append("<h2>Ergebnisse im FHIR-Bundle</h2>\n<table>\n<tr><th>Untersuchung</th><th>Wert</th>")
                .append("<th>UCUM</th><th>Referenzbereich</th><th>Flag</th><th>LOINC</th></tr>\n");
        for (var e : bundle.getEntry()) {
            if (e.getResource() instanceof Observation o) {
                h.append("<tr><td>").append(esc(o.getCode().getText())).append("</td><td>")
                        .append(esc(value(o))).append("</td><td>")
                        .append(esc(o.hasValueQuantity() ? o.getValueQuantity().getCode() : "")).append("</td><td>")
                        .append(esc(o.hasReferenceRange() ? o.getReferenceRangeFirstRep().getText() : "")).append("</td><td>")
                        .append(esc(o.hasInterpretation() ? o.getInterpretationFirstRep().getCodingFirstRep().getCode() : ""))
                        .append("</td><td>").append(esc(loinc(o))).append("</td></tr>\n");
            }
        }
        h.append("</table>\n");

        h.append("<h2>Transformations-Protokoll</h2>\n<p>");
        Map<TransformationLog.Outcome, Integer> counts = log.countByOutcome();
        counts.forEach((k, v) -> h.append("<span class=\"").append(k).append("\">").append(k)
                .append(": ").append(v).append("</span> &nbsp; "));
        h.append("</p>\n<table>\n<tr><th>Ergebnis</th><th>Bereich</th><th>Element</th><th>Erläuterung</th></tr>\n");
        for (TransformationLog.Entry e : log.entries()) {
            h.append("<tr><td class=\"").append(e.outcome()).append("\">").append(e.outcome()).append("</td><td>")
                    .append(esc(e.scope())).append("</td><td>").append(esc(e.item())).append("</td><td>")
                    .append(esc(e.detail())).append("</td></tr>\n");
        }
        h.append("</table>\n");

        h.append("<h2>Validierung (HL7 FHIR Validator, EU Laboratory Report IG 2.1.0)</h2>\n");
        if (validation == null) {
            h.append("<p>Nicht validiert.</p>\n");
        } else {
            h.append("<p>").append(esc(validationMode)).append(": <b>").append(validation.errors())
                    .append(" Fehler</b>, ").append(validation.warnings()).append(" Warnungen, ")
                    .append(validation.count("information")).append(" Hinweise</p>\n");
            h.append("<table>\n<tr><th>Schwere</th><th>Ort</th><th>Meldung</th></tr>\n");
            for (ValidationResult.Issue i : validation.issues()) {
                if (!"information".equals(i.severity())) {
                    h.append("<tr><td class=\"").append(i.severity()).append("\">").append(i.severity())
                            .append("</td><td class=\"small\">").append(esc(i.location())).append("</td><td>")
                            .append(esc(i.message())).append("</td></tr>\n");
                }
            }
            h.append("</table>\n");
        }
        h.append("</body>\n</html>\n");
        return h.toString();
    }

    private static String value(Observation o) {
        if (o.hasValueQuantity()) {
            var q = o.getValueQuantity();
            return (q.hasComparator() ? q.getComparator().toCode() + " " : "") + q.getValue().toPlainString()
                    + (q.hasUnit() ? " " + q.getUnit() : "");
        }
        if (o.hasValueStringType()) {
            return o.getValueStringType().getValue();
        }
        if (o.hasDataAbsentReason()) {
            return "kein Wert (" + o.getDataAbsentReason().getCodingFirstRep().getCode() + ")";
        }
        return "";
    }

    private static String loinc(Observation o) {
        for (Coding c : o.getCode().getCoding()) {
            if ("http://loinc.org".equals(c.getSystem())) {
                return c.getCode();
            }
        }
        return "nicht abgebildet";
    }

    private static void kv(StringBuilder h, String key, String value) {
        h.append("<tr><td>").append(esc(key)).append("</td><td>").append(esc(value)).append("</td></tr>\n");
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    static String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
