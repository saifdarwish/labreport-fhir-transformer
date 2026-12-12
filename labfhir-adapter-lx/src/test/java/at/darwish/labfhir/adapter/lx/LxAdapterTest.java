package at.darwish.labfhir.adapter.lx;

import at.darwish.labfhir.core.adapter.SourceFormatException;
import at.darwish.labfhir.core.model.AbsentReason;
import at.darwish.labfhir.core.model.Gender;
import at.darwish.labfhir.core.model.Interpretation;
import at.darwish.labfhir.core.model.LabReport;
import at.darwish.labfhir.core.model.LabResult;
import at.darwish.labfhir.core.model.ReportStatus;
import at.darwish.labfhir.core.model.ResultValue;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LxAdapterTest {

    private static LabReport report;

    @BeforeAll
    static void readFixture() throws Exception {
        try (InputStream in = LxAdapterTest.class.getResourceAsStream("/lx/lx_bga_venoes_synthetisch.xml")) {
            report = new LxAdapter().read(in);
        }
    }

    private static LabResult result(String localCode) {
        return report.results().stream()
                .filter(r -> localCode.equals(r.localCode()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no result " + localCode));
    }

    @Test
    void readsReportHeader() {
        assertThat(report.sourceId()).isEqualTo("lx");
        assertThat(report.title()).isEqualTo("POCT Analysenergebnisse");
        assertThat(report.status()).isEqualTo(ReportStatus.FINAL);
        assertThat(report.labValidated()).isFalse();
        assertThat(report.identifiers()).extracting("value")
                .containsExactly("900001", "PO-261101.00001", "9000000001");
        assertThat(report.issuedAt().toLocalDateTime().toString()).isEqualTo("2026-11-01T08:35");
    }

    @Test
    void readsPatientAndOrganizations() {
        assertThat(report.patient().familyName()).isEqualTo("Muster");
        assertThat(report.patient().gender()).isEqualTo(Gender.MALE);
        assertThat(report.patient().birthDate()).isEqualTo(LocalDate.of(1980, 1, 1));
        assertThat(report.patient().identifiers()).extracting("value").containsExactly("PAT0000001");
        assertThat(report.requester().name()).isEqualTo("Beispielstation 01");
        assertThat(report.laboratory().name()).isEqualTo("Beispiel-Laboratorium");
        assertThat(report.laboratory().country()).isEqualTo("AT");
    }

    @Test
    void readsSpecimenWithCollectionTime() {
        assertThat(report.specimens()).singleElement().satisfies(s -> {
            assertThat(s.localType()).isEqualTo("VEN");
            assertThat(s.collectedAt().toLocalTime().toString()).isEqualTo("08:20");
        });
        assertThat(result("PH_BGA").specimenId()).isEqualTo("900000000101");
    }

    @Test
    void readsAllResultsWithGroups() {
        assertThat(report.results()).hasSize(14);
        assertThat(result("KREA_BGA").groupCode()).isEqualTo("61");
        assertThat(result("PH_BGA").groupName()).isEqualTo("Blutgasanalytik");
    }

    @Test
    void readsNumericResultWithRangeAndFlag() {
        LabResult ph = result("PH_BGA");
        assertThat(ph.value()).isEqualTo(new ResultValue.Quantity(new BigDecimal("7.28"), null, null));
        assertThat(ph.referenceRange().low()).isEqualByComparingTo("7.31");
        assertThat(ph.referenceRange().high()).isEqualByComparingTo("7.41");
        assertThat(ph.interpretation()).isEqualTo(Interpretation.L);
        assertThat(ph.localVariantCode()).isEqualTo("PHVABB");
        assertThat(ph.crossSystemKey()).isEqualTo("2010");
        assertThat(ph.accredited()).isFalse();
    }

    @Test
    void keepsGenderSpecificReferenceRange() {
        assertThat(result("THB").referenceRange().appliesToGender()).isEqualTo(Gender.MALE);
    }

    @Test
    void keepsCommentWhenFlagIsMissing() {
        LabResult po2 = result("PO2");
        assertThat(po2.interpretation()).isNull();
        assertThat(po2.referenceRange()).isNull();
        assertThat(po2.comments()).containsExactly("Wert oberhalb Referenzbereich");
    }

    @Test
    void usesReportedValueNotUnroundedNumber() {
        assertThat(((ResultValue.Quantity) result("HCT_BGA").value()).value()).isEqualByComparingTo("40");
        assertThat(((ResultValue.Quantity) result("LAKT_BGA").value()).value()).isEqualTo(new BigDecimal("2.40"));
    }

    @Test
    void mapsPlaceholders() {
        assertThat(result("BBEM").value()).isEqualTo(new ResultValue.Absent(AbsentReason.EMPTY, "..."));
        assertThat(result("COHB").value()).isEqualTo(new ResultValue.Absent(AbsentReason.ERROR, "....."));
        assertThat(result("PCO2T").value())
                .isEqualTo(new ResultValue.Quantity(new BigDecimal("5.0"), "mmHg", "<"));
    }

    @Test
    void keepsLocalUnits() {
        assertThat(((ResultValue.Quantity) result("TEMP").value()).unit()).isEqualTo("°C");
        assertThat(((ResultValue.Quantity) result("O2K").value()).unit()).isEqualTo("Vol%");
    }

    @Test
    void rejectsForeignXml() {
        InputStream in = new ByteArrayInputStream("<Report/>".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> new LxAdapter().read(in))
                .isInstanceOf(SourceFormatException.class)
                .hasMessageContaining("report_order");
    }

    @Test
    void rejectsMalformedXml() {
        InputStream in = new ByteArrayInputStream("<report_order>".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> new LxAdapter().read(in)).isInstanceOf(SourceFormatException.class);
    }

    @Test
    void rejectsDoctypeDeclarations() {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE r [<!ENTITY x SYSTEM \"file:///c:/windows/win.ini\">]>"
                + "<report_order>&x;</report_order>";
        InputStream in = new ByteArrayInputStream(xxe.getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> new LxAdapter().read(in)).isInstanceOf(SourceFormatException.class);
    }
}
