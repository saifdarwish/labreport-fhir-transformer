package at.darwish.labfhir.core.terminology;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Chooses the LOINC code of a document section from the name of the source report group.
 * Groups without a known keyword fall back to "Laboratory studies (set)".
 */
public final class SectionMapper {

    /**
     * @param loinc     section code
     * @param display   English display name
     * @param displayDe German display name
     */
    public record Mapping(String loinc, String display, String displayDe) {
    }

    public static final Mapping GENERIC = new Mapping("26436-6", "Laboratory studies (set)", "Laboruntersuchungen");

    private static final String DEFAULT_TABLE = "/labfhir/sections.csv";

    private final List<Map.Entry<String, Mapping>> rules = new ArrayList<>();

    private SectionMapper() {
    }

    public static SectionMapper defaults() {
        SectionMapper m = new SectionMapper();
        for (Map<String, String> row : CsvTable.read(CsvTable.resource(DEFAULT_TABLE), DEFAULT_TABLE)) {
            m.rules.add(Map.entry(row.get("keyword").toLowerCase(Locale.ROOT),
                    new Mapping(row.get("loinc"), row.get("display"), row.get("display_de"))));
        }
        return m;
    }

    public Mapping lookup(String groupName) {
        if (groupName != null) {
            String lower = groupName.toLowerCase(Locale.ROOT);
            for (Map.Entry<String, Mapping> rule : rules) {
                if (lower.contains(rule.getKey())) {
                    return rule.getValue();
                }
            }
        }
        return GENERIC;
    }
}
