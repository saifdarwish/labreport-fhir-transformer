package at.darwish.labfhir.adapter.lx;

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

/** Consistency of the LX code table and lookup by analysis code. */
class LxCodeTableTest {

    private static final String TABLE = "/lx/codes-testkorpus.csv";

    @Test
    void everyRowIsComplete() throws Exception {
        List<String> lines;
        try (var in = LxCodeTableTest.class.getResourceAsStream(TABLE)) {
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
    void analysisCodeDecidesMaterial() {
        CodeMapper codes = CodeMapper.fromResource(TABLE);
        assertThat(codes.lookup("BEBA", "BEB", null)).get().extracting(CodeMapper.Mapping::loinc).isEqualTo("19235-1");
        assertThat(codes.lookup("BEBK", "BEB", null)).get().extracting(CodeMapper.Mapping::loinc).isEqualTo("19236-9");
        assertThat(codes.lookup("BEBV", "BEB", null)).get().extracting(CodeMapper.Mapping::loinc).isEqualTo("19237-7");
        // the Abbott device reports the actual base excess (whole blood)
        assertThat(codes.lookup("BEBVABB", "BEB", null)).get().extracting(CodeMapper.Mapping::loinc).isEqualTo("1927-3");
        assertThat(codes.lookup("PHVABB", "PH_BGA", null)).get().satisfies(m -> {
            assertThat(m.loinc()).isEqualTo("2746-6");
            assertThat(m.defaultUcum()).isEqualTo("[pH]");
        });
        assertThat(codes.lookup("RNITU", "RNITU", "UNZ")).get().extracting(CodeMapper.Mapping::loinc).isEqualTo("5802-4");
        assertThat(codes.lookup("O2HBA", "O2HB", null)).get().extracting(CodeMapper.Mapping::loinc).isEqualTo("2714-4");
        assertThat(codes.lookup("ACTKA", "ACTK", null)).get().extracting(CodeMapper.Mapping::equivalence)
                .isEqualTo(Equivalence.UNMATCHED);
        // without an analysis code the synthetic material-based rows still apply
        assertThat(codes.lookup(null, "PCO2", "VEN")).get().extracting(CodeMapper.Mapping::loinc).isEqualTo("2021-4");
    }

    @Test
    void entriesEndingInAdmAreSkipped() throws Exception {
        String xml = """
                <report_order><id>1</id><patient><id>1</id><lastname>Beispiel</lastname></patient>
                <report_element_list>
                  <item><test><test_code>TC1</test_code></test><result_type>N</result_type><result>1.0</result><_type>RESULT</_type></item>
                  <item><test><test_code>TC9_ADM</test_code></test><result_type>N</result_type><result>0</result><_type>RESULT</_type></item>
                </report_element_list></report_order>
                """;
        LabReport r = new LxAdapter().read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        assertThat(r.results()).extracting(x -> x.localCode()).containsExactly("TC1");
        assertThat(r.notes()).anyMatch(n -> n.contains("TC9_ADM"));
    }
}
