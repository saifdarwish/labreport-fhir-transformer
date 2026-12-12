package at.darwish.labfhir.app;

import at.darwish.labfhir.core.FhirSupport;
import at.darwish.labfhir.core.fhir.TransformationLog;
import at.darwish.labfhir.core.report.HtmlReport;
import at.darwish.labfhir.core.validation.FhirValidator;
import at.darwish.labfhir.core.validation.ValidationResult;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

/**
 * Converts one report file into a FHIR bundle and optionally validates it.
 */
@Command(name = "convert", mixinStandardHelpOptions = true,
        description = "Wandelt einen Befund in ein FHIR-Bundle um und prueft es optional.")
public class ConvertCommand implements Callable<Integer> {

    @Option(names = {"-s", "--source"}, description = "Quellformat: lx oder molis; ohne Angabe automatisch erkannt")
    String source;

    @Option(names = {"-i", "--in"}, required = true, description = "Befund-XML")
    Path input;

    @Option(names = {"-o", "--out"}, required = true, description = "Ziel-Datei fuer das Bundle (JSON)")
    Path output;

    @Option(names = {"-c", "--codes"}, description = "Code-Tabelle (CSV); Standard: Tabelle des Testkorpus")
    Path codeTable;

    @Option(names = "--validator", description = "Pfad zu validator_cli.jar; ohne Angabe keine Validierung")
    Path validatorJar;

    @Option(names = "--tx", description = "Terminologieserver fuer die Validierung, z. B. https://tx.fhir.org")
    String terminologyServer;

    @Option(names = "--report", description = "Zusaetzlich einen HTML-Bericht schreiben")
    Path htmlReport;

    @Override
    public Integer call() throws Exception {
        Transformer.Result result = new Transformer().convert(input, source, codeTable);
        var out = result.output();

        Files.writeString(output, FhirSupport.r4().newJsonParser().setPrettyPrint(true)
                .encodeResourceToString(out.bundle()), StandardCharsets.UTF_8);
        System.out.printf("Quellformat: %s%nBundle geschrieben: %s (%d Ressourcen, %d Ergebnisse)%n",
                result.sourceId(), output, out.bundle().getEntry().size(), result.report().results().size());
        System.out.println("Transformations-Protokoll: " + out.log().countByOutcome());
        for (TransformationLog.Entry e : out.log().entries()) {
            if (e.outcome() != TransformationLog.Outcome.MAPPED) {
                System.out.printf("  %-8s %-12s %-15s %s%n", e.outcome(), e.scope(), e.item(), e.detail());
            }
        }

        ValidationResult validation = null;
        String mode = null;
        if (validatorJar != null) {
            FhirValidator validator = new FhirValidator(validatorJar, terminologyServer);
            mode = validator.mode();
            System.out.println("Validierung " + mode + " ...");
            validation = validator.validate(out.bundle());
            System.out.printf("Validierung: %d Fehler, %d Warnungen, %d Hinweise%n",
                    validation.errors(), validation.warnings(), validation.count("information"));
            for (ValidationResult.Issue i : validation.issues()) {
                if (!"information".equals(i.severity())) {
                    System.out.printf("  %-8s %s%n           %s%n", i.severity(), i.location(), i.message());
                }
            }
        }
        if (htmlReport != null) {
            Files.writeString(htmlReport, HtmlReport.render(result.report(), out.bundle(), out.log(), validation, mode),
                    StandardCharsets.UTF_8);
            System.out.println("HTML-Bericht geschrieben: " + htmlReport);
        }
        return validation == null || validation.isValid() ? 0 : 2;
    }
}
