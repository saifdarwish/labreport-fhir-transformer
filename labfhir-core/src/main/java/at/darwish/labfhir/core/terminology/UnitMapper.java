package at.darwish.labfhir.core.terminology;

import org.fhir.ucum.UcumEssenceService;
import org.fhir.ucum.UcumException;
import org.fhir.ucum.UcumService;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Maps local unit strings to UCUM. Every target code is checked against the UCUM
 * essence file when the table is loaded, so an invalid entry fails fast.
 */
public final class UnitMapper {

    /**
     * @param ucum        UCUM code
     * @param equivalence {@link Equivalence#EQUIVALENT} or {@link Equivalence#CONVERTED}
     * @param comment     explanation, may be empty
     */
    public record Mapping(String ucum, Equivalence equivalence, String comment) {
    }

    private static final String DEFAULT_TABLE = "/labfhir/units.csv";

    private final Map<String, Mapping> byUnit = new HashMap<>();
    private final UcumService ucum;

    public UnitMapper(InputStream table, String name) {
        this.ucum = loadUcum();
        for (Map<String, String> row : CsvTable.read(table, name)) {
            String code = row.get("ucum");
            String problem = ucum.validate(code);
            if (problem != null) {
                throw new IllegalArgumentException("Invalid UCUM code '" + code + "' in " + name + ": " + problem);
            }
            byUnit.put(row.get("local_unit"), new Mapping(code,
                    Equivalence.parse(row.get("equivalence")), row.getOrDefault("comment", "")));
        }
    }

    /** Loads the default unit table shipped with the library. */
    public static UnitMapper defaults() {
        return new UnitMapper(CsvTable.resource(DEFAULT_TABLE), DEFAULT_TABLE);
    }

    public Optional<Mapping> lookup(String localUnit) {
        if (localUnit == null || localUnit.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(byUnit.get(localUnit.strip()));
    }

    /** Checks an arbitrary code against UCUM; {@code null} means valid. */
    public String validate(String ucumCode) {
        return ucum.validate(ucumCode);
    }

    private static UcumService loadUcum() {
        try (InputStream essence = UnitMapper.class.getResourceAsStream("/ucum-essence.xml")) {
            if (essence == null) {
                throw new IllegalStateException("ucum-essence.xml not found on the classpath");
            }
            return new UcumEssenceService(essence);
        } catch (UcumException | java.io.IOException e) {
            throw new IllegalStateException("Cannot load UCUM essence", e);
        }
    }
}
