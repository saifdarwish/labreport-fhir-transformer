package at.darwish.labfhir.core.model;

/**
 * Reason why a result has no value, aligned with the FHIR value set data-absent-reason.
 */
public enum AbsentReason {
    /** The measurement failed (device error, invalid measurement). */
    ERROR,
    /** The measurement was not performed or stopped. */
    NOT_PERFORMED,
    /** The result is still pending; the source shows a placeholder such as "folgt". */
    PENDING,
    /** The value could not be determined, meaning not further specified by the source. */
    UNKNOWN,
    /** The source contains an empty placeholder instead of a value. */
    EMPTY
}
