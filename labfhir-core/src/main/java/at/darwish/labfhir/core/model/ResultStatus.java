package at.darwish.labfhir.core.model;

/**
 * Status of a single result, aligned with FHIR Observation.status.
 */
public enum ResultStatus {
    REGISTERED, PRELIMINARY, FINAL, AMENDED, CORRECTED, CANCELLED, ENTERED_IN_ERROR, UNKNOWN
}
