package at.darwish.labfhir.core;

import org.hl7.fhir.r4.model.Bundle;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FhirSupportTest {

    @Test
    void serializesDocumentBundleWithEuLabProfile() {
        Bundle bundle = new Bundle();
        bundle.setType(Bundle.BundleType.DOCUMENT);
        bundle.getMeta().addProfile(FhirSupport.EU_LAB_BUNDLE_PROFILE);

        String json = FhirSupport.r4().newJsonParser().encodeResourceToString(bundle);

        assertThat(json)
                .contains("\"resourceType\":\"Bundle\"")
                .contains("\"type\":\"document\"")
                .contains(FhirSupport.EU_LAB_BUNDLE_PROFILE);
    }
}
