package at.darwish.labfhir.core.model;

/**
 * Organization taking part in the report, e.g. the requesting unit or the laboratory.
 *
 * @param code       local code, may be {@code null}
 * @param name       display name
 * @param street     street and house number, may be {@code null}
 * @param postalCode postal code, may be {@code null}
 * @param city       city, may be {@code null}
 * @param country    ISO 3166 country code, may be {@code null}
 */
public record Organization(String code, String name, String street, String postalCode,
                           String city, String country) {
}
