package at.darwish.labfhir.adapter.molis;

import at.darwish.labfhir.core.adapter.SourceFormatException;
import at.darwish.labfhir.core.model.AbsentReason;
import at.darwish.labfhir.core.model.Gender;
import at.darwish.labfhir.core.model.Interpretation;
import at.darwish.labfhir.core.model.LabReport;
import at.darwish.labfhir.core.model.LabResult;
import at.darwish.labfhir.core.model.ReportStatus;
import at.darwish.labfhir.core.model.ResultStatus;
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

class MolisAdapterTest {

    private static final String FIXTURE = "/molis/molis_gemischt_synthetisch.xml";

    private static String source;
    private static LabReport report;

    @BeforeAll
    static void readFixture() throws Exception {
        try (InputStream in = MolisAdapterTest.class.getResourceAsStream(FIXTURE)) {
            source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        report = read(source);
    }

    private static LabReport read(String xml) throws Exception {
        return new MolisAdapter().read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static LabResult result(String localCode) {
        return report.results().stream()
                .filter(r -> localCode.equals(r.localCode()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no result " + localCode));
    }

    @Test
    void readsReportHeader() {
        assertThat(report.sourceId()).isEqualTo("molis");
        assertThat(report.title()).isEqualTo("Laborbefund");
        assertThat(report.identifiers()).extracting("value").containsExactly("9000000001", "LAAB010001");
        assertThat(report.receivedAt().toLocalDateTime().toString()).isEqualTo("2026-12-01T08:15");
        assertThat(report.issuedAt().toLocalDateTime().toString()).isEqualTo("2026-12-01T09:30");
        assertThat(report.requester().code()).isEqualTo("TEST");
        assertThat(report.laboratory().name()).isEqualTo("Testlabor");
        assertThat(report.notes()).containsExactly("Technisch freigegeben - teilfertig", "Synthetischer Testbefund.");
    }

    @Test
    void readsPatient() {
        assertThat(report.patient().familyName()).isEqualTo("MUSTER");
        assertThat(report.patient().givenName()).isEqualTo("MAX");
        assertThat(report.patient().gender()).isEqualTo(Gender.MALE);
        assertThat(report.patient().birthDate()).isEqualTo(LocalDate.of(1980, 1, 1));
        assertThat(report.patient().identifiers()).extracting("value").containsExactly("1000001");
    }

    @Test
    void keepsAllDepartmentsOfAMixedReport() {
        assertThat(report.results()).extracting(LabResult::groupCode)
                .containsOnly("HAEMATOLOGIE", "GERINNUNG", "CHEMIE");
        assertThat(report.results()).hasSize(11);
        assertThat(result("RBC").crossSystemKey()).isEqualTo("101");
    }

    @Test
    void buildsSpecimensFromSampleNumbers() {
        assertThat(report.specimens()).extracting("identifier", "localType")
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("900000000101", "E"),
                        org.assertj.core.groups.Tuple.tuple("900000000103", "CIT"),
                        org.assertj.core.groups.Tuple.tuple("900000000102", "S"));
        assertThat(result("RBC").specimenId()).isEqualTo("900000000101");
        // no sample number, but only one serum sample in the report
        assertThat(result("LDL").specimenId()).isEqualTo("900000000102");
        // computed value without material
        assertThat(result("CAALB").specimenId()).isNull();
    }

    @Test
    void readsValuesFlagsAndRanges() {
        assertThat(result("HGB").value()).isEqualTo(new ResultValue.Quantity(new BigDecimal("12.9"), "g/dL", null));
        assertThat(result("HGB").interpretation()).isEqualTo(Interpretation.L);
        assertThat(result("HGB").referenceRange().low()).isEqualByComparingTo("13.5");
        assertThat(result("ASAT").referenceRange().low()).isNull();
        assertThat(result("ASAT").referenceRange().high()).isEqualByComparingTo("50");
        assertThat(result("HDL").referenceRange().low()).isEqualByComparingTo("55");
        assertThat(result("HDL").referenceRange().high()).isNull();
        assertThat(result("LDL").referenceRange().low()).isNull();
        assertThat(result("LDL").referenceRange().text()).contains("Zielwert bei hohem Risiko < 70 mg/dL");
        assertThat(result("CAALB").comments()).containsExactly("auf 40 g/L Albumin korrigiert");
    }

    @Test
    void marksAccreditationAndCleansName() {
        assertThat(result("KREA").displayName()).isEqualTo("Kreatinin");
        assertThat(result("KREA").accredited()).isFalse();
        assertThat(result("NA").accredited()).isNull();
    }

    @Test
    void pendingResultsMakeThePartialReport() {
        assertThat(result("GBIL").value()).isEqualTo(new ResultValue.Absent(AbsentReason.PENDING, "folgt"));
        assertThat(result("GBIL").status()).isEqualTo(ResultStatus.REGISTERED);
        assertThat(result("NA").status()).isEqualTo(ResultStatus.PRELIMINARY);
        assertThat(report.status()).isEqualTo(ReportStatus.PARTIAL);
        assertThat(report.labValidated()).isFalse();
    }

    @Test
    void releasedReportIsFinal() throws Exception {
        String released = source.replace("status=\"notvalidated\"", "status=\"complete\"")
                .replace("res_state=\"0\"", "res_state=\"5\"")
                .replace(">folgt<", ">1.0<");
        LabReport r = read(released);
        assertThat(r.status()).isEqualTo(ReportStatus.FINAL);
        assertThat(r.labValidated()).isTrue();
    }

    @Test
    void rejectsOtherFormats() {
        assertThatThrownBy(() -> read("<report_order/>")).isInstanceOf(SourceFormatException.class);
        assertThatThrownBy(() -> read("kein xml")).isInstanceOf(SourceFormatException.class);
    }
}
