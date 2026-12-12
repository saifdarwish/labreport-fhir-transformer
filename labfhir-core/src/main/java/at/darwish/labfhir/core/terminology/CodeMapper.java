package at.darwish.labfhir.core.terminology;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Maps local codes to a standard terminology, normally LOINC.
 *
 * <p>Lookup order: the local variant code (an analysis code that already encodes
 * material and device), then the local test code together with the material of the
 * specimen, then the local test code alone. The material matters because LOINC
 * distinguishes, for example, venous and capillary blood with separate codes.</p>
 */
public final class CodeMapper {

    /** Code system URL of the Austrian supplement to the ELGA laboratory parameters. */
    public static final String ELGA_SUPPLEMENT = "https://termgit.elga.gv.at/CodeSystem/elga-laborparameterergaenzung";

    /**
     * Result of a lookup.
     *
     * @param system      code system URL of the target code
     * @param loinc       target code (normally LOINC), {@code null} if unmatched
     * @param display     English display name, {@code null} if unmatched
     * @param displayDe   German display (Austrian variant if available), may be {@code null}
     * @param equivalence how well the code represents the local concept
     * @param defaultUcum unit to use when the source has none, may be {@code null}
     * @param comment     explanation, may be empty
     */
    public record Mapping(String system, String loinc, String display, String displayDe,
                          Equivalence equivalence, String defaultUcum, String comment) {

        public boolean isLoinc() {
            return "http://loinc.org".equals(system);
        }
    }

    private final Map<String, Mapping> byVariant = new HashMap<>();
    private final Map<String, Mapping> byKey = new HashMap<>();

    public CodeMapper(InputStream table, String name) {
        for (Map<String, String> row : CsvTable.read(table, name)) {
            String code = row.getOrDefault("loinc", "");
            String system = switch (row.getOrDefault("system", "").strip().toUpperCase()) {
                case "", "LOINC" -> "http://loinc.org";
                case "ELGA" -> ELGA_SUPPLEMENT;
                default -> row.get("system").strip();
            };
            Mapping m = new Mapping(system,
                    code.isEmpty() ? null : code,
                    emptyToNull(row.get("loinc_display")),
                    emptyToNull(row.get("loinc_display_de")),
                    Equivalence.parse(row.get("equivalence")),
                    emptyToNull(row.get("default_ucum")),
                    row.getOrDefault("comment", ""));
            String variant = row.getOrDefault("local_variant", "");
            if (!variant.isEmpty()) {
                byVariant.put(variant, m);
            }
            String local = row.getOrDefault("local_code", "");
            if (!local.isEmpty() && variant.isEmpty()) {
                byKey.put(key(local, row.get("material")), m);
            }
        }
    }

    /** Loads a table from the classpath. */
    public static CodeMapper fromResource(String path) {
        return new CodeMapper(CsvTable.resource(path), path);
    }

    /** Display in the requested language: German if requested and available, otherwise English. */
    public static String display(Mapping m, boolean german) {
        return german && m.displayDe() != null ? m.displayDe() : m.display();
    }

    /**
     * Looks up a code.
     *
     * @param variantCode local variant (analysis) code, may be {@code null}
     * @param localCode   local test code
     * @param material    local material of the specimen, may be {@code null}
     * @return the mapping, or empty if the code is not listed at all
     */
    public Optional<Mapping> lookup(String variantCode, String localCode, String material) {
        if (variantCode != null && byVariant.containsKey(variantCode.strip())) {
            return Optional.of(byVariant.get(variantCode.strip()));
        }
        Mapping m = byKey.get(key(localCode, material));
        if (m == null) {
            m = byKey.get(key(localCode, ""));
        }
        return Optional.ofNullable(m);
    }

    private static String key(String code, String material) {
        return (code == null ? "" : code.strip()) + "|" + (material == null ? "" : material.strip());
    }

    private static String emptyToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
