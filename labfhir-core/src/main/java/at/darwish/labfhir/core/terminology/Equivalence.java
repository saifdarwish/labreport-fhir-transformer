package at.darwish.labfhir.core.terminology;

/**
 * How well a local concept is represented by the target code, following the
 * ConceptMap equivalence values of FHIR R4 where possible.
 */
public enum Equivalence {
    /** Same meaning. */
    EQUIVALENT,
    /** The target is broader; some detail of the source (e.g. the material) is lost. */
    WIDER,
    /** Same meaning after a unit conversion without changing the numeric value. */
    CONVERTED,
    /** No suitable target exists. */
    UNMATCHED;

    static Equivalence parse(String raw) {
        return raw == null || raw.isBlank() ? UNMATCHED : valueOf(raw.strip().toUpperCase());
    }
}
