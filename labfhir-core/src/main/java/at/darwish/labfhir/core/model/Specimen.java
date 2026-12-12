package at.darwish.labfhir.core.model;

import java.time.OffsetDateTime;

/**
 * Sample the results were measured on.
 *
 * @param identifier   sample identifier (e.g. container barcode), may be {@code null}
 * @param localType    local specimen type code
 * @param localTypeText local specimen type description
 * @param collectedAt  collection time, may be {@code null} if the source does not provide it
 */
public record Specimen(String identifier, String localType, String localTypeText,
                       OffsetDateTime collectedAt) {
}
