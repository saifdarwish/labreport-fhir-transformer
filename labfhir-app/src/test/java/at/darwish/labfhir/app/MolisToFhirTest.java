package at.darwish.labfhir.app;

import org.hl7.fhir.r4.model.Composition;
import org.hl7.fhir.r4.model.DiagnosticReport;
import org.hl7.fhir.r4.model.Observation;
import org.hl7.fhir.r4.model.Resource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** End-to-end conversion of the synthetic mixed MOLIS report. */
class MolisToFhirTest {

    private static Transformer.Result result;

    @BeforeAll
    static void convert() throws Exception {
        Path file = Path.of(MolisToFhirTest.class.getResource("/molis/molis_gemischt_synthetisch.xml").toURI());
        result = new Transformer().convert(file, null, null);
    }

    private static <T extends Resource> List<T> all(Class<T> type) {
        return result.output().bundle().getEntry().stream()
                .map(e -> e.getResource()).filter(type::isInstance).map(type::cast).toList();
    }

    private static Observation observation(String localCode) {
        return all(Observation.class).stream()
                .filter(o -> o.getCode().getCoding().stream().anyMatch(c -> localCode.equals(c.getCode())))
                .findFirst().orElseThrow();
    }

    @Test
    void detectsMolisAndKeepsEveryResult() {
        assertThat(result.sourceId()).isEqualTo("molis");
        assertThat(all(Observation.class)).hasSize(11);
        assertThat(all(DiagnosticReport.class).getFirst().getStatus())
                .isEqualTo(DiagnosticReport.DiagnosticReportStatus.PARTIAL);
    }

    @Test
    void oneSectionPerDepartment() {
        Composition c = all(Composition.class).getFirst();
        assertThat(c.getSection()).extracting(s -> s.getCode().getCodingFirstRep().getCode())
                .contains("18723-7", "18720-3", "18719-5");
    }

    @Test
    void mapsCodesAndUnits() {
        Observation wbc = observation("WBC");
        assertThat(wbc.getCode().getCodingFirstRep().getCode()).isEqualTo("26464-8");
        assertThat(wbc.getValueQuantity().getCode()).isEqualTo("10*9/L");
        assertThat(observation("INR").getCode().getCoding()).noneMatch(c -> "http://loinc.org".equals(c.getSystem()));
    }

    @Test
    void pendingResultHasNoValue() {
        Observation gbil = observation("GBIL");
        assertThat(gbil.getStatus()).isEqualTo(Observation.ObservationStatus.REGISTERED);
        assertThat(gbil.hasValue()).isFalse();
        assertThat(gbil.getDataAbsentReason().getCodingFirstRep().getCode()).isEqualTo("temp-unknown");
        assertThat(gbil.hasEffective()).isTrue();
    }
}
