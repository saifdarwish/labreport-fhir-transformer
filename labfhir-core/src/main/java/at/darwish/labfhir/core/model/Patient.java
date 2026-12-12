package at.darwish.labfhir.core.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Subject of the report.
 *
 * @param identifiers local identifiers (a national identifier is usually not available)
 * @param familyName  family name
 * @param givenName   given name
 * @param gender      administrative gender
 * @param birthDate   date of birth, may be {@code null}
 */
public record Patient(List<Identifier> identifiers, String familyName, String givenName,
                      Gender gender, LocalDate birthDate) {

    public Patient {
        identifiers = List.copyOf(identifiers);
    }
}
