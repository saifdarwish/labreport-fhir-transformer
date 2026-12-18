package at.darwish.labfhir.adapter.molis;

import at.darwish.labfhir.core.model.LabReport;
import at.darwish.labfhir.core.terminology.CodeMapper;
import at.darwish.labfhir.core.terminology.Equivalence;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Consistency of the MOLIS code table. */
class MolisCodeTableTest {

    private static final String TABLE = "/molis/codes-testkorpus.csv";

    @Test
    void everyRowIsComplete() throws Exception {
        List<String> lines;
        try (var in = MolisCodeTableTest.class.getResourceAsStream(TABLE)) {
            lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
        }
        List<String> header = List.of(lines.getFirst().split(";", -1));
        Set<String> variants = new HashSet<>();
        for (String line : lines.subList(1, lines.size())) {
            String[] cols = line.split(";", -1);
            assertThat(cols).as(line).hasSize(header.size());
            Map<String, String> row = new java.util.HashMap<>();
            for (int i = 0; i < cols.length; i++) {
                row.put(header.get(i), cols[i].strip());
            }
            String variant = row.get("local_variant").isEmpty() ? row.get("local_code") + "|" + row.get("material")
                    : row.get("local_variant");
            assertThat(variants.add(variant)).as("doppelter Eintrag " + variant).isTrue();
            String eq = row.get("equivalence");
            assertThat(eq).as(variant).isIn("equivalent", "wider", "unmatched");
            if (eq.equals("unmatched")) {
                assertThat(row.get("loinc")).as(variant).isEmpty();
                assertThat(row.get("comment")).as("Begruendung fuer " + variant).isNotBlank();
            } else {
                assertThat(row.get("loinc")).as(variant).matches("[0-9]+-[0-9]|V[0-9]+-[0-9]");
                assertThat(row.get("loinc_display")).as(variant).isNotBlank();
                assertThat(row.get("loinc_display_de")).as(variant).isNotBlank();
            }
            if (eq.equals("wider")) {
                assertThat(row.get("comment")).as("Begruendung fuer " + variant).isNotBlank();
            }
        }
    }

    @Test
    void blockIdFindsLoincIndependentOfMaterial() {
        CodeMapper codes = CodeMapper.fromResource(TABLE);
        assertThat(codes.lookup(null, "RBC", "E")).get().extracting(CodeMapper.Mapping::loinc).isEqualTo("26453-1");
        assertThat(codes.lookup(null, "KREA", "S")).get().extracting(CodeMapper.Mapping::loinc).isEqualTo("2160-0");
        assertThat(codes.lookup(null, "KREAU", "U")).get().extracting(CodeMapper.Mapping::loinc).isEqualTo("2161-8");
        assertThat(codes.lookup(null, "GFR", "0")).get().extracting(CodeMapper.Mapping::defaultUcum)
                .isEqualTo("mL/min/{1.73_m2}");
    }

    @Test
    void otherDepartmentsAreOutOfScope() {
        CodeMapper codes = CodeMapper.fromResource(TABLE);
        assertThat(codes.lookup(null, "INR", "CIT")).get().satisfies(m -> {
            assertThat(m.equivalence()).isEqualTo(Equivalence.UNMATCHED);
            assertThat(m.comment()).contains("Scope");
        });
    }
}
