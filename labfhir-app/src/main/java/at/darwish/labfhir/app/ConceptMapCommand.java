package at.darwish.labfhir.app;

import at.darwish.labfhir.core.FhirSupport;
import at.darwish.labfhir.core.terminology.ConceptMapExporter;
import org.hl7.fhir.r4.model.ConceptMap;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

/** Writes the code table of a source format as a FHIR ConceptMap. */
@Command(name = "conceptmap", mixinStandardHelpOptions = true,
        description = "Schreibt die Code-Tabelle einer Quelle als FHIR-ConceptMap (JSON).")
public class ConceptMapCommand implements Callable<Integer> {

    @Option(names = {"-s", "--source"}, defaultValue = "lx", description = "Quellformat, Standard: lx")
    String source;

    @Option(names = {"-c", "--codes"}, description = "Code-Tabelle (CSV); Standard: Tabelle des Testkorpus")
    Path codes;

    @Option(names = {"-o", "--out"}, required = true, description = "Ziel-Datei (JSON)")
    Path output;

    @Override
    public Integer call() throws IOException {
        ConceptMap cm = export(source, codes);
        Files.writeString(output, FhirSupport.r4().newJsonParser().setPrettyPrint(true)
                .encodeResourceToString(cm), StandardCharsets.UTF_8);
        System.out.println("ConceptMap geschrieben: " + output + " (" + cm.getGroup().stream()
                .mapToInt(g -> g.getElement().size()).sum() + " Quellcodes)");
        return 0;
    }

    static ConceptMap export(String source, Path codes) throws IOException {
        if (codes != null) {
            try (InputStream in = Files.newInputStream(codes)) {
                return ConceptMapExporter.export(in, codes.getFileName().toString(), source);
            }
        }
        String path = "/" + source + "/codes-testkorpus.csv";
        try (InputStream in = ConceptMapCommand.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("Keine Code-Tabelle für Quelle " + source);
            }
            return ConceptMapExporter.export(in, path, source);
        }
    }
}
