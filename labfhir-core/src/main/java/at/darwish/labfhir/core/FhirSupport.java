package at.darwish.labfhir.core;

import ca.uhn.fhir.context.FhirContext;

/**
 * Shared FHIR infrastructure.
 *
 * <p>Creating a {@link FhirContext} is expensive, so a single R4 instance is reused.</p>
 */
public final class FhirSupport {

    /** Canonical URL of the bundle profile from the HL7 Europe Laboratory Report IG. */
    public static final String EU_LAB_BUNDLE_PROFILE =
            "http://hl7.eu/fhir/laboratory/StructureDefinition/Bundle-eu-lab";

    private static final FhirContext R4 = FhirContext.forR4();

    private FhirSupport() {
    }

    public static FhirContext r4() {
        return R4;
    }
}
