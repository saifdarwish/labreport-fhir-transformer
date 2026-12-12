package at.darwish.labfhir.core.model;

/**
 * Source-independent laboratory report, aligned with the Xt-EHR logical model
 * EHDSLaboratoryReport.
 *
 * <p>Placeholder for the project skeleton. Fields are added together with the first
 * adapter, so that the model only contains what can actually be filled.</p>
 *
 * @param sourceId identifier of the adapter that produced this report
 */
public record LabReport(String sourceId) {
}
