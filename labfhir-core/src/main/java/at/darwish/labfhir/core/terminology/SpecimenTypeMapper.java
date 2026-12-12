package at.darwish.labfhir.core.terminology;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Maps local specimen type codes to SNOMED CT.
 */
public final class SpecimenTypeMapper {

    /** @param snomed SNOMED CT concept id; @param display its preferred term */
    public record Mapping(String snomed, String display) {
    }

    private static final String DEFAULT_TABLE = "/labfhir/specimen-types.csv";

    private final Map<String, Mapping> byType = new HashMap<>();

    private SpecimenTypeMapper() {
    }

    public static SpecimenTypeMapper defaults() {
        SpecimenTypeMapper m = new SpecimenTypeMapper();
        for (Map<String, String> row : CsvTable.read(CsvTable.resource(DEFAULT_TABLE), DEFAULT_TABLE)) {
            m.byType.put(row.get("local_type"), new Mapping(row.get("snomed"), row.get("display")));
        }
        return m;
    }

    public Optional<Mapping> lookup(String localType) {
        return localType == null ? Optional.empty() : Optional.ofNullable(byType.get(localType.strip()));
    }
}
