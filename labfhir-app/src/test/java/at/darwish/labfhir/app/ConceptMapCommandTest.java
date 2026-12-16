package at.darwish.labfhir.app;

import org.hl7.fhir.r4.model.ConceptMap;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class ConceptMapCommandTest {

    @Test
    void exportsEveryRowOfTheLxTable() throws Exception {
        long rows;
        try (InputStream in = getClass().getResourceAsStream("/lx/codes-testkorpus.csv")) {
            rows = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(l -> !l.isBlank() && !l.startsWith("#")).count() - 1;
        }
        ConceptMap cm = ConceptMapCommand.export("lx", null);
        long targets = cm.getGroup().stream().flatMap(g -> g.getElement().stream())
                .mapToLong(e -> e.getTarget().size()).sum();
        assertThat(targets).isEqualTo(rows);
    }
}
