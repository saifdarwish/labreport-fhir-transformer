package at.darwish.labfhir.app.gui;

import at.darwish.labfhir.core.fhir.TransformationLog.Outcome;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.CodeableConcept;
import org.hl7.fhir.r4.model.Observation;
import org.hl7.fhir.r4.model.Patient;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TextsTest {

    private static Bundle bundle() {
        Bundle b = new Bundle();
        b.addEntry().setResource(new Patient());
        Observation o = new Observation();
        o.setCode(new CodeableConcept().setText("pH venös"));
        b.addEntry().setResource(o);
        return b;
    }

    @Test
    void readableLocationNamesResourceAndPath() {
        String loc = "Bundle.entry[1].resource/*Observation/1e828506-e783-36fa-b4a7-e049*/.code.coding[1]";
        assertThat(Texts.location(loc, bundle())).isEqualTo("Ergebnis: pH venös › code.coding[1]");
        assertThat(Texts.entryIndex(loc)).isEqualTo(1);
    }

    @Test
    void locationWithoutPathOrUnknownFormat() {
        assertThat(Texts.location("Bundle.entry[0].resource/*Patient/abc*/", bundle())).isEqualTo("Patient");
        assertThat(Texts.location("Bundle.entry[0].resource", bundle())).isEqualTo("Patient");
        assertThat(Texts.location("Bundle.entry[9].resource/*Patient/abc*/.name", bundle())).isEqualTo("Eintrag 9 › name");
        assertThat(Texts.location("Bundle.meta", bundle())).isEqualTo("Bundle.meta");
        assertThat(Texts.location(null, bundle())).isEmpty();
        assertThat(Texts.entryIndex("Bundle.meta")).isEqualTo(-1);
        assertThat(Texts.entryIndex(null)).isEqualTo(-1);
    }

    @Test
    void groupedLocations() {
        Bundle b = bundle();
        Observation second = new Observation();
        second.setCode(new CodeableConcept().setText("pCO2"));
        b.addEntry().setResource(second);
        String o1 = "Bundle.entry[1].resource/*Observation/a*/.code";
        String o1b = "Bundle.entry[1].resource/*Observation/a*/.category";
        String o2 = "Bundle.entry[2].resource/*Observation/b*/.code";
        String p = "Bundle.entry[0].resource/*Patient/c*/.name";
        assertThat(Texts.locations(java.util.List.of(o1), b)).isEqualTo("Ergebnis: pH venös › code");
        assertThat(Texts.locations(java.util.List.of(o1, o2), b)).isEqualTo("2 Ergebnisse");
        assertThat(Texts.locations(java.util.List.of(o1, o1b), b)).isEqualTo("1 Ergebnis");
        assertThat(Texts.locations(java.util.List.of(o1, p), b)).isEqualTo("2 Stellen");
    }

    @Test
    void numbersUseDecimalCommaAndKeepScale() {
        assertThat(Texts.number(new BigDecimal("7.16"))).isEqualTo("7,16");
        assertThat(Texts.number(new BigDecimal("18.20"))).isEqualTo("18,20");
        assertThat(Texts.number(new BigDecimal("-10"))).isEqualTo("-10");
        assertThat(Texts.number(null)).isEmpty();
    }

    @Test
    void germanLabels() {
        assertThat(Texts.outcome(Outcome.LOSSY)).isEqualTo("Mit Verlust");
        assertThat(Texts.severity("error")).isEqualTo("Fehler");
        assertThat(Texts.severity("fatal")).isEqualTo("Fehler");
        assertThat(Texts.severity("warning")).isEqualTo("Warnung");
        assertThat(Texts.severity("information")).isEqualTo("Hinweis");
        assertThat(Texts.element("referenceRange")).isEqualTo("Referenzbereich");
        assertThat(Texts.element("unbekannt")).isEqualTo("unbekannt");
        assertThat(Texts.scope("PH_BGA", Map.of("PH_BGA", "pH Vollblut venös"))).isEqualTo("pH Vollblut venös");
        assertThat(Texts.scope("report", Map.of())).isEqualTo("Befund");
        assertThat(Texts.scope("XYZ", Map.of())).isEqualTo("XYZ");
    }
}
