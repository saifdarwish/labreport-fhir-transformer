package at.darwish.labfhir.app;

import at.darwish.labfhir.adapter.lx.LxAdapter;
import at.darwish.labfhir.core.fhir.BundleBuilder;
import at.darwish.labfhir.core.fhir.EuLab;
import at.darwish.labfhir.core.fhir.TransformationLog.Outcome;
import at.darwish.labfhir.core.model.LabReport;
import at.darwish.labfhir.core.terminology.CodeMapper;
import at.darwish.labfhir.core.terminology.SectionMapper;
import at.darwish.labfhir.core.terminology.SpecimenTypeMapper;
import at.darwish.labfhir.core.terminology.UnitMapper;
import at.darwish.labfhir.core.validation.FhirValidator;
import at.darwish.labfhir.core.validation.ValidationResult;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.Composition;
import org.hl7.fhir.r4.model.DiagnosticReport;
import org.hl7.fhir.r4.model.Observation;
import org.hl7.fhir.r4.model.Quantity;
import org.hl7.fhir.r4.model.Resource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * End-to-end test: synthetic LX report to EU laboratory report bundle.
 */
class LxToFhirTest {

    private static BundleBuilder.Output output;
    private static LabReport sourceReport;

    @BeforeAll
    static void build() throws Exception {
        LabReport report;
        try (InputStream in = LxToFhirTest.class.getResourceAsStream("/lx/lx_bga_venoes_synthetisch.xml")) {
            report = new LxAdapter().read(in);
        }
        BundleBuilder builder = new BundleBuilder(
                CodeMapper.fromResource("/lx/codes-testkorpus.csv"),
                UnitMapper.defaults(), SpecimenTypeMapper.defaults(), SectionMapper.defaults());
        sourceReport = report;
        output = builder.build(report);
    }

    private static <T extends Resource> List<T> resources(Class<T> type) {
        return output.bundle().getEntry().stream()
                .map(Bundle.BundleEntryComponent::getResource)
                .filter(type::isInstance).map(type::cast).toList();
    }

    private static Observation observation(String loinc) {
        return resources(Observation.class).stream()
                .filter(o -> o.getCode().getCoding().stream().anyMatch(c -> loinc.equals(c.getCode())))
                .findFirst().orElseThrow();
    }

    @Test
    void splitsJoinedRemarksIntoSeparateNotes() {
        assertThat(resources(Observation.class)).flatMap(Observation::getNote)
                .allSatisfy(n -> assertThat(n.getText()).doesNotContain(";"))
                .extracting(n -> n.getText()).contains("Beispiel spectrum mismatch", "Trübung zu hoch");
    }

    @Test
    void writesGermanNarrativeWithoutSourcePlaceholders() {
        List<Observation> absent = resources(Observation.class).stream()
                .filter(Observation::hasDataAbsentReason).toList();
        assertThat(absent).isNotEmpty().allSatisfy(o -> {
            assertThat(o.getDataAbsentReason().hasText()).isFalse();
            assertThat(o.getText().getDivAsString()).contains("kein Wert (").doesNotContain("(error)");
        });
        assertThat(resources(Observation.class)).filteredOn(Observation::hasValueQuantity)
                .allSatisfy(o -> assertThat(o.getText().getDivAsString()).doesNotContainPattern("\\d\\.\\d"));
    }

    @Test
    void producesDocumentBundleWithCompositionFirst() {
        Bundle b = output.bundle();
        assertThat(b.getType()).isEqualTo(Bundle.BundleType.DOCUMENT);
        assertThat(b.getMeta().getProfile().getFirst().getValue()).isEqualTo(EuLab.BUNDLE);
        assertThat(b.getEntryFirstRep().getResource()).isInstanceOf(Composition.class);
        assertThat(b.getEntry()).allSatisfy(e -> assertThat(e.getFullUrl()).startsWith("urn:uuid:"));
    }

    @Test
    void dropsEmptyPlaceholderAndKeepsOtherResults() {
        assertThat(resources(Observation.class)).hasSize(13);
        assertThat(resources(DiagnosticReport.class).getFirst().getResult()).hasSize(13);
    }

    @Test
    void createsOneSectionPerReportGroup() {
        Composition c = resources(Composition.class).getFirst();
        assertThat(c.getSection()).extracting(s -> s.getCode().getCodingFirstRep().getCode())
                .containsExactly("18767-4", "18719-5");
        assertThat(c.getAttester()).isEmpty();
        assertThat(c.getIdentifier().getValue()).isEqualTo("900001");
    }

    @Test
    void mapsCodesAndUnits() {
        Quantity lactate = observation("2519-7").getValueQuantity();
        assertThat(lactate.getCode()).isEqualTo("mmol/L");
        assertThat(lactate.getValue()).isEqualByComparingTo("2.40");
        assertThat(observation("60841-4").getValueQuantity().getCode()).isEqualTo("mL/dL");
        assertThat(observation("2746-6").getValueQuantity().getCode()).isEqualTo("[pH]");
    }

    @Test
    void representsOutOfRangeAndErrors() {
        Quantity pco2t = observation("34705-4").getValueQuantity();
        assertThat(pco2t.getComparator().toCode()).isEqualTo("<");
        assertThat(observation("2032-1").getDataAbsentReason().getCodingFirstRep().getCode()).isEqualTo("error");
    }

    @Test
    void derivesInterpretationFromCommentOnlyWhenFlagIsMissing() {
        assertThat(observation("2705-2").getInterpretationFirstRep().getCodingFirstRep().getCode()).isEqualTo("H");
        assertThat(output.log().entries()).anySatisfy(e -> {
            assertThat(e.scope()).isEqualTo("PO2");
            assertThat(e.item()).isEqualTo("interpretation");
            assertThat(e.outcome()).isEqualTo(Outcome.LOSSY);
        });
    }

    @Test
    void writesDocumentInAustrianGermanWithGermanLoincDisplays() {
        assertThat(output.bundle().getLanguage()).isEqualTo("de-AT");
        assertThat(output.bundle().getEntry()).allSatisfy(e -> assertThat(e.getResource().getLanguage()).isEqualTo("de-AT"));
        assertThat(observation("2746-6").getCode().getCodingFirstRep().getDisplay()).isEqualTo("pH venös");
        assertThat(resources(Composition.class).getFirst().getType().getCodingFirstRep().getDisplay()).isEqualTo("Laborbefund");
    }

    @Test
    void everyResourceHasNarrative() {
        assertThat(output.bundle().getEntry()).allSatisfy(e ->
                assertThat(((org.hl7.fhir.r4.model.DomainResource) e.getResource()).hasText()).isTrue());
    }

    @Test
    void marksBodyTemperatureAsVitalSign() {
        assertThat(observation("8310-5").getCategory())
                .extracting(c -> c.getCodingFirstRep().getCode()).contains("vital-signs");
    }

    @Test
    void rendersHtmlReport() {
        String html = at.darwish.labfhir.core.report.HtmlReport.render(
                sourceReport, output.bundle(), output.log(), null, null);
        assertThat(html).contains("<h1>Transformationsbericht</h1>", "2519-7", "Transformations-Protokoll",
                "Nicht validiert", "&lt; 5.0");
    }

    @Test
    void logsEveryResult() {
        assertThat(output.log().countByOutcome().get(Outcome.MAPPED)).isPositive();
        assertThat(output.log().entries()).anySatisfy(e ->
                assertThat(e.scope() + e.outcome()).isEqualTo("BBEM" + Outcome.DROPPED));
    }

    /**
     * Runs the official validator if its location is given with
     * {@code -Dlabfhir.validator=<path to validator_cli.jar>}; skipped otherwise.
     */
    @Test
    void bundleIsValidAgainstEuLabIg() throws Exception {
        String jar = System.getProperty("labfhir.validator");
        assumeTrue(jar != null && Files.exists(Path.of(jar)), "validator_cli.jar not configured");
        ValidationResult result = new FhirValidator(Path.of(jar), null).validate(output.bundle());
        assertThat(result.issues()).filteredOn(i -> !i.severity().equals("information")
                && !i.severity().equals("warning")).isEmpty();
    }
}
