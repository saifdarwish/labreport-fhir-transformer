package at.darwish.labfhir.core.model;

/**
 * Abnormal flag of a result, aligned with the HL7 ObservationInterpretation codes.
 */
public enum Interpretation {
    /** Normal. */
    N,
    /** Low. */
    L,
    /** High. */
    H,
    /** Critically low. */
    LL,
    /** Critically high. */
    HH,
    /** Abnormal without direction. */
    A
}
