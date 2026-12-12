package at.darwish.labfhir.app;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class TransformerTest {

    private static byte[] xml(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void detectsSourceFromRootElement() {
        assertThat(Transformer.detectSource(xml("<?xml version=\"1.0\"?><report_order/>"))).contains("lx");
        assertThat(Transformer.detectSource(xml("<Report application=\"x\"/>"))).contains("molis");
        assertThat(Transformer.detectSource(xml("<other/>"))).isEmpty();
        assertThat(Transformer.detectSource(xml("kein xml"))).isEmpty();
    }

    @Test
    void convertsWithAutomaticDetection() throws Exception {
        Path file = Path.of(TransformerTest.class.getResource("/lx/lx_bga_venoes_synthetisch.xml").toURI());
        Transformer.Result r = new Transformer().convert(file, null, null);
        assertThat(r.sourceId()).isEqualTo("lx");
        assertThat(r.output().bundle().getEntry()).hasSize(20);
        assertThat(r.sourceText()).contains("<report_order>");
    }
}
