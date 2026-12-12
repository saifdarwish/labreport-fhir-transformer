package at.darwish.labfhir.app;

import org.hl7.fhir.r4.model.Organization;
import org.hl7.fhir.r4.model.Specimen;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** Older LX output: laboratory without a name, address fields directly in the element, material "V". */
class OlderLxOutputTest {

    private static final String XML = """
            <report_order>
                <id>1</id>
                <barcode>9000000003</barcode>
                <order_key_display>PO-2512.0000003</order_key_display>
                <patient><id>3</id><lastname>Beispiel</lastname><firstname>Max</firstname><gender>M</gender><birthdate>19800101</birthdate></patient>
                <receipt_datetime>2025120110000000</receipt_datetime>
                <report_datetime>2025120110100000</report_datetime>
                <customer><customer_code>ST03</customer_code><name>Beispielstation 03</name></customer>
                <provider><provider_code>DEMO</provider_code><Address>Beispielstrasse 2</Address><Zip>1100</Zip><City>Wien</City><Country>AT</Country></provider>
                <container_list><item><id>1</id><barcode>900000000301</barcode><collection_date>20251201</collection_date>
                    <collection_hour>0000000009300000</collection_hour><spectype><code>V</code><label>Venös</label></spectype></item></container_list>
                <report_element_list>
                    <item><report_group_code>15</report_group_code><text>Blutgasanalytik</text><_type>REPORT_GROUP_HEADER</_type></item>
                    <item><id>1</id><status>9</status><test><test_code>PCO2</test_code></test><test_report><report_name_text>pCO2 venös</report_name_text></test_report>
                        <result_type>N</result_type><result>44.0</result><result_numeric>44</result_numeric><unit_code>mmHg</unit_code><_type>RESULT</_type></item>
                </report_element_list>
            </report_order>
            """;

    @Test
    void laboratoryWithoutNameGetsCodeAndAddress(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("aelter.xml");
        Files.writeString(file, XML);
        Transformer.Result r = new Transformer().convert(file, null, null);

        var orgs = r.output().bundle().getEntry().stream()
                .map(e -> e.getResource()).filter(Organization.class::isInstance).map(Organization.class::cast).toList();
        assertThat(orgs).allSatisfy(o -> assertThat(o.getName()).isNotBlank());
        Organization lab = orgs.stream().filter(o -> "DEMO".equals(o.getName())).findFirst().orElseThrow();
        assertThat(lab.getAddressFirstRep().getCity()).isEqualTo("Wien");
        assertThat(lab.getAddressFirstRep().getLine()).singleElement().hasToString("Beispielstrasse 2");
        assertThat(r.output().log().entries()).anyMatch(e -> "laboratory".equals(e.scope()) && "name".equals(e.item()));

        Specimen s = r.output().bundle().getEntry().stream().map(e -> e.getResource())
                .filter(Specimen.class::isInstance).map(Specimen.class::cast).findFirst().orElseThrow();
        assertThat(s.getType().getCoding()).anyMatch(c -> "122555007".equals(c.getCode()));
        assertThat(r.report().results()).hasSize(1);
    }

    @Test
    void missingMeasureTimeFallsBackToCollectionTime(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("ohne_messzeit.xml");
        Files.writeString(file, XML);
        Transformer.Result r = new Transformer().convert(file, null, null);
        var obs = r.output().bundle().getEntry().stream().map(e -> e.getResource())
                .filter(org.hl7.fhir.r4.model.Observation.class::isInstance)
                .map(org.hl7.fhir.r4.model.Observation.class::cast).findFirst().orElseThrow();
        assertThat(obs.getEffectiveDateTimeType().getValueAsString()).startsWith("2025-12-01T09:30:00");
        assertThat(r.output().log().entries()).anyMatch(e -> "effective".equals(e.item())
                && e.outcome() == at.darwish.labfhir.core.fhir.TransformationLog.Outcome.LOSSY);
    }

    @Test
    void listedCodeWithoutLoincIsReportedNotThrown(@TempDir Path dir) throws Exception {
        // ACTKA is listed in the code table as unmatched (no suitable LOINC)
        String xml = XML.replace("<test_code>PCO2</test_code></test>",
                "<test_code>ACTK</test_code></test><analysis_code>ACTKA</analysis_code>");
        Path file = dir.resolve("ohne_loinc.xml");
        Files.writeString(file, xml);
        Transformer.Result r = new Transformer().convert(file, null, null);
        assertThat(r.output().log().entries()).anyMatch(e -> "ACTK".equals(e.scope()) && "code".equals(e.item())
                && e.outcome() == at.darwish.labfhir.core.fhir.TransformationLog.Outcome.UNMAPPED);
    }
}
