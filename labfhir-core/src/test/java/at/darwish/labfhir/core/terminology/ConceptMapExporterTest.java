package at.darwish.labfhir.core.terminology;

import org.hl7.fhir.r4.model.ConceptMap;
import org.hl7.fhir.r4.model.Enumerations.ConceptMapEquivalence;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class ConceptMapExporterTest {

    private static final String CSV = """
            local_variant;local_code;material;system;loinc;loinc_display;loinc_display_de;equivalence;default_ucum;comment
            ;PH;VEN;;2746-6;pH of Venous blood;pH venös;equivalent;[pH];
            ;PH;KAP;;2745-8;pH of Capillary blood;pH kapillär;equivalent;[pH];
            BILK;BIL;;ELGA;V00453-3;Bilirubin;Bilirubin;wider;;nur ELGA
            ACTX;ACT;;;;;;unmatched;;kein passender LOINC
            """;

    private static ConceptMap export() {
        return ConceptMapExporter.export(
                new ByteArrayInputStream(CSV.getBytes(StandardCharsets.UTF_8)), "test.csv", "lx");
    }

    @Test
    void groupsBySourceAndTargetSystem() {
        ConceptMap cm = export();
        assertThat(cm.getUrl()).endsWith("/lx-codes");
        assertThat(cm.getGroup()).extracting(ConceptMap.ConceptMapGroupComponent::getSource)
                .containsExactly("urn:labfhir:lx:test-code", "urn:labfhir:lx:analysis-code",
                        "urn:labfhir:lx:analysis-code");
        assertThat(cm.getGroup().get(1).getTarget()).isEqualTo(CodeMapper.ELGA_SUPPLEMENT);
        assertThat(cm.getGroup().get(2).hasTarget()).isFalse();
    }

    @Test
    void sameLocalCodeWithDifferentMaterialsBecomesOneElementWithDependsOn() {
        var group = export().getGroup().get(0);
        assertThat(group.getElement()).hasSize(1);
        var targets = group.getElementFirstRep().getTarget();
        assertThat(targets).extracting(ConceptMap.TargetElementComponent::getCode)
                .containsExactly("2746-6", "2745-8");
        assertThat(targets.get(1).getDependsOnFirstRep().getProperty()).isEqualTo("urn:labfhir:lx:specimen-type");
        assertThat(targets.get(1).getDependsOnFirstRep().getValue()).isEqualTo("KAP");
    }

    @Test
    void wideAndUnmatchedCarryEquivalenceAndComment() {
        ConceptMap cm = export();
        var wider = cm.getGroup().get(1).getElementFirstRep().getTargetFirstRep();
        assertThat(wider.getEquivalence()).isEqualTo(ConceptMapEquivalence.WIDER);
        var unmatched = cm.getGroup().get(2).getElementFirstRep().getTargetFirstRep();
        assertThat(unmatched.getEquivalence()).isEqualTo(ConceptMapEquivalence.UNMATCHED);
        assertThat(unmatched.hasCode()).isFalse();
        assertThat(unmatched.getComment()).isEqualTo("kein passender LOINC");
    }
}
