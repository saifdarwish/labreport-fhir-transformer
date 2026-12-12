package at.darwish.labfhir.core.model;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Single laboratory result, aligned with the Xt-EHR logical model
 * EHDSLaboratoryObservation.
 *
 * <p>Codes are kept in their local form. Mapping to LOINC and UCUM happens later,
 * so that every mapping decision can be logged and evaluated.</p>
 *
 * @param localCode        local test code (the measured quantity)
 * @param localVariantCode local code of the concrete variant (material, device), may be {@code null}
 * @param crossSystemKey   key shared with other source systems for the same analysis, may be {@code null}
 * @param displayName      name as shown on the source report
 * @param groupCode        code of the report section the result belongs to
 * @param groupName        name of that section
 * @param value            the value or the reason for its absence
 * @param referenceRange   reference range, may be {@code null}
 * @param interpretation   abnormal flag, may be {@code null}
 * @param status           result status
 * @param measuredAt       time of measurement, may be {@code null}
 * @param resultedAt       time the result became available, may be {@code null}
 * @param specimenId       identifier of the specimen, may be {@code null}
 * @param comments         comments attached to the result
 * @param accredited       whether the method is accredited, {@code null} if unknown
 */
public record LabResult(String localCode, String localVariantCode, String crossSystemKey,
                        String displayName, String groupCode, String groupName,
                        ResultValue value, ReferenceRange referenceRange,
                        Interpretation interpretation, ResultStatus status,
                        OffsetDateTime measuredAt, OffsetDateTime resultedAt,
                        String specimenId, List<String> comments, Boolean accredited) {

    public LabResult {
        comments = List.copyOf(comments);
    }
}
