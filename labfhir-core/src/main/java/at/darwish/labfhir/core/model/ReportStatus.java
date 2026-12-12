package at.darwish.labfhir.core.model;

/**
 * Status of the report as a whole, aligned with FHIR DiagnosticReport.status.
 */
public enum ReportStatus {
    REGISTERED, PARTIAL, PRELIMINARY, FINAL, AMENDED, CORRECTED, CANCELLED, UNKNOWN
}
