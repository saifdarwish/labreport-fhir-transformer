package at.darwish.labfhir.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class MainTest {

    @TempDir
    Path dir;

    private String[] run(String content) throws Exception {
        Path in = dir.resolve("befund.xml");
        Files.writeString(in, content, StandardCharsets.UTF_8);
        StringWriter err = new StringWriter();
        int code = Main.commandLine().setErr(new PrintWriter(err))
                .execute("convert", "--in", in.toString(), "--out", dir.resolve("bundle.json").toString());
        return new String[] {String.valueOf(code), err.toString()};
    }

    @Test
    void truncatedXmlEndsWithMessage() throws Exception {
        String[] r = run("<?xml version=\"1.0\"?><report_order><id>1</id>");
        assertThat(r[0]).isEqualTo("1");
        assertThat(r[1]).startsWith("Befund nicht lesbar").doesNotContain("Exception");
    }

    @Test
    void unknownFormatEndsWithMessage() throws Exception {
        String[] r = run("<?xml version=\"1.0\"?><ClinicalDocument/>");
        assertThat(r[0]).isEqualTo("1");
        assertThat(r[1]).contains("Quellformat nicht erkannt");
    }
}
