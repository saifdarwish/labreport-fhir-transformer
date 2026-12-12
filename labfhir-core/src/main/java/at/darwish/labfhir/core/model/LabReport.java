package at.darwish.labfhir.core.model;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Source-independent laboratory report, aligned with the Xt-EHR logical model
 * EHDSLaboratoryReport.
 *
 * @param sourceId     identifier of the adapter that produced this report
 * @param identifiers  identifiers of the report or order
 * @param title        report title as given by the source, may be {@code null}
 * @param status       status of the report
 * @param labValidated whether the results were released by the laboratory (as opposed to
 *                     results that were only measured, e.g. at the point of care)
 * @param receivedAt   time the order was received, may be {@code null}
 * @param issuedAt     time the report was created, may be {@code null}
 * @param patient      subject of the report
 * @param requester    requesting organization, may be {@code null}
 * @param laboratory   performing laboratory, may be {@code null}
 * @param specimens    specimens of the report
 * @param results      results in source order
 * @param notes        report-level notes such as disclaimers
 */
public record LabReport(String sourceId, List<Identifier> identifiers, String title,
                        ReportStatus status, boolean labValidated,
                        OffsetDateTime receivedAt, OffsetDateTime issuedAt,
                        Patient patient, Organization requester, Organization laboratory,
                        List<Specimen> specimens, List<LabResult> results, List<String> notes) {

    public LabReport {
        identifiers = List.copyOf(identifiers);
        specimens = List.copyOf(specimens);
        results = List.copyOf(results);
        notes = List.copyOf(notes);
    }
}
