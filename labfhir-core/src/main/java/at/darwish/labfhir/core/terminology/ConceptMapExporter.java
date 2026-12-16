package at.darwish.labfhir.core.terminology;

import org.hl7.fhir.r4.model.ConceptMap;
import org.hl7.fhir.r4.model.ConceptMap.ConceptMapGroupComponent;
import org.hl7.fhir.r4.model.ConceptMap.SourceElementComponent;
import org.hl7.fhir.r4.model.ConceptMap.TargetElementComponent;
import org.hl7.fhir.r4.model.Enumerations.ConceptMapEquivalence;
import org.hl7.fhir.r4.model.Enumerations.PublicationStatus;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Exports a code table as a FHIR R4 ConceptMap, so that the mapping can be published
 * and reused as a standard artifact.
 *
 * <p>The table stays the single source; the ConceptMap is generated from it. Source
 * systems are the local code systems that the generated bundles use for the original
 * codes ({@code urn:labfhir:<source>:analysis-code} and {@code ...:test-code}).
 * Rows keyed by test code and material carry the material as {@code dependsOn}.</p>
 */
public final class ConceptMapExporter {

    /** Base of the canonical URLs of the exported ConceptMaps. */
    public static final String CANONICAL_BASE =
            "https://github.com/saifdarwish/labreport-fhir-transformer/fhir/ConceptMap/";

    private ConceptMapExporter() {
    }

    /**
     * Builds the ConceptMap.
     *
     * @param table    code table (CSV, same format as for {@link CodeMapper})
     * @param name     name of the table, used in error messages
     * @param sourceId source format, e.g. {@code lx}
     * @return the ConceptMap
     */
    public static ConceptMap export(InputStream table, String name, String sourceId) {
        String ns = "urn:labfhir:" + sourceId + ":";
        ConceptMap cm = new ConceptMap();
        cm.setId(sourceId + "-codes");
        cm.setUrl(CANONICAL_BASE + sourceId + "-codes");
        cm.setName(sourceId.toUpperCase() + "Codes");
        cm.setTitle("Lokale Codes " + sourceId.toUpperCase() + " auf LOINC bzw. ELGA-Ergänzung");
        cm.setStatus(PublicationStatus.DRAFT);
        cm.setExperimental(true);
        cm.setDescription("Automatisch aus der Code-Tabelle " + name + " erzeugt. "
                + "Lokale Codes einer einzelnen Installation; nur Codes aus dem Testkorpus.");

        Map<String, ConceptMapGroupComponent> groups = new LinkedHashMap<>();
        for (Map<String, String> row : CsvTable.read(table, name)) {
            String variant = row.getOrDefault("local_variant", "").strip();
            String local = row.getOrDefault("local_code", "").strip();
            String material = row.getOrDefault("material", "").strip();
            boolean byVariant = !variant.isEmpty();
            String sourceSystem = ns + (byVariant ? "analysis-code" : "test-code");
            Equivalence eq = Equivalence.parse(row.get("equivalence"));
            String targetSystem = switch (row.getOrDefault("system", "").strip().toUpperCase()) {
                case "", "LOINC" -> "http://loinc.org";
                case "ELGA" -> CodeMapper.ELGA_SUPPLEMENT;
                default -> row.get("system").strip();
            };
            String key = sourceSystem + "|" + (eq == Equivalence.UNMATCHED ? "" : targetSystem);
            ConceptMapGroupComponent group = groups.computeIfAbsent(key, k -> {
                ConceptMapGroupComponent g = cm.addGroup().setSource(sourceSystem);
                if (eq != Equivalence.UNMATCHED) {
                    g.setTarget(targetSystem);
                }
                return g;
            });

            String sourceCode = byVariant ? variant : local;
            SourceElementComponent element = group.getElement().stream()
                    .filter(e -> e.getCode().equals(sourceCode)).findFirst()
                    .orElseGet(() -> group.addElement().setCode(sourceCode));
            TargetElementComponent target = element.addTarget().setEquivalence(equivalence(eq));
            String comment = row.getOrDefault("comment", "").strip();
            if (eq != Equivalence.UNMATCHED) {
                target.setCode(row.get("loinc").strip());
                String display = row.getOrDefault("loinc_display", "").strip();
                if (!display.isEmpty()) {
                    target.setDisplay(display);
                }
            } else if (comment.isEmpty()) {
                comment = "kein passender Zielcode";
            }
            if (!comment.isEmpty()) {
                target.setComment(comment);
            }
            if (!byVariant && !material.isEmpty()) {
                target.addDependsOn().setProperty(ns + "specimen-type").setValue(material);
            }
        }
        return cm;
    }

    private static ConceptMapEquivalence equivalence(Equivalence eq) {
        return switch (eq) {
            case EQUIVALENT, CONVERTED -> ConceptMapEquivalence.EQUIVALENT;
            case WIDER -> ConceptMapEquivalence.WIDER;
            case UNMATCHED -> ConceptMapEquivalence.UNMATCHED;
        };
    }
}
