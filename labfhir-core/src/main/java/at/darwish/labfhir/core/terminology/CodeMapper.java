package at.darwish.labfhir.core.terminology;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Maps a local test code, together with the material of the specimen, to LOINC.
 *
 * <p>The material is part of the key because LOINC distinguishes, for example, venous
 * and arterial blood with separate codes. An entry without material applies to all
 * materials.</p>
 */
public final class CodeMapper {

    /**
     * Result of a lookup.
     *
     * @param loinc       LOINC code, {@code null} if unmatched
     * @param display     LOINC display name (English), {@code null} if unmatched
     * @param displayDe   German LOINC display (Austrian variant if available), may be {@code null}
     * @param equivalence how well the code represents the local concept
     * @param defaultUcum unit to use when the source has none, may be {@code null}
     * @param comment     explanation, may be empty
     */
    public record Mapping(String loinc, String display, String displayDe, Equivalence equivalence,
                          String defaultUcum, String comment) {
    }

    private final Map<String, Mapping> byKey = new HashMap<>();

    public CodeMapper(InputStream table, String name) {
        for (Map<String, String> row : CsvTable.read(table, name)) {
            String loinc = row.getOrDefault("loinc", "");
            Mapping m = new Mapping(
                    loinc.isEmpty() ? null : loinc,
                    emptyToNull(row.get("loinc_display")),
                    emptyToNull(row.get("loinc_display_de")),
                    Equivalence.parse(row.get("equivalence")),
                    emptyToNull(row.get("default_ucum")),
                    row.getOrDefault("comment", ""));
            byKey.put(key(row.get("local_code"), row.get("material")), m);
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
     * Looks up a code; an entry for the given material takes precedence over a general one.
     *
     * @return the mapping, or empty if the code is not listed at all
     */
    public Optional<Mapping> lookup(String localCode, String material) {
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
