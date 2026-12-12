package at.darwish.labfhir.adapter.lx;

import at.darwish.labfhir.core.model.AbsentReason;
import at.darwish.labfhir.core.model.Gender;
import at.darwish.labfhir.core.model.Interpretation;
import at.darwish.labfhir.core.model.LabReport;
import at.darwish.labfhir.core.model.LabResult;
import at.darwish.labfhir.core.model.ResultValue;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Flat layout of the report XML ({@code report_element_list}). */
class LxAdapterFlatTest {

    private static LabReport report;

    @BeforeAll
    static void readFixture() throws Exception {
        try (InputStream in = LxAdapterFlatTest.class.getResourceAsStream("/lx/lx_bga_kapillaer_flach_synthetisch.xml")) {
            report = new LxAdapter().read(in);
        }
    }

    private static LabResult result(String variant) {
        return report.results().stream().filter(r -> variant.equals(r.localVariantCode()))
                .findFirst().orElseThrow(() -> new AssertionError("no result " + variant));
    }

    @Test
    void readsResultsFromFlatList() {
        assertThat(report.results()).extracting(LabResult::localVariantCode)
                .containsExactly("BBEM", "TEMP", "BPHK", "PCO2K", "O2HBK", "O2HBK", "CLK", "GLUK", "GBILK", "O2KK");
    }

    @Test
    void takesGroupFromPrecedingHeader() {
        assertThat(result("BPHK").groupCode()).isEqualTo("15");
        assertThat(result("BPHK").groupName()).isEqualTo("Blutgasanalytik");
    }

    @Test
    void readsValueDirectlyFromResultElement() {
        assertThat(result("O2KK").value()).isEqualTo(new ResultValue.Quantity(new BigDecimal("18.20"), "Vol%", null));
        assertThat(result("BBEM").value()).isEqualTo(new ResultValue.Absent(AbsentReason.EMPTY, "..."));
        assertThat(result("CLK").interpretation()).isEqualTo(Interpretation.H);
    }

    @Test
    void skipsAdministrativeEntryAndNotesIt() {
        assertThat(report.results()).noneMatch(r -> "POCT_USER".equals(r.localCode()));
        assertThat(report.notes()).anyMatch(n -> n.contains("POCT_USER"));
    }

    @Test
    void readsSpecimenFromItemList() {
        assertThat(report.specimens()).singleElement().satisfies(s -> {
            assertThat(s.localType()).isEqualTo("HB_K");
            assertThat(s.collectedAt().toLocalTime().toString()).isEqualTo("10:05");
        });
        assertThat(report.patient().gender()).isEqualTo(Gender.FEMALE);
    }
}
