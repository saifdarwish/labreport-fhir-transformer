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

    @Option(names = "--validate", description = "Mit dem mitgelieferten Validator validieren (Installationspaket)")
    boolean validateBundled;

    @Option(names = "--tx", description = "Terminologieserver fuer die Validierung, z. B. https://tx.fhir.org")
    String terminologyServer;

    @Option(names = "--report", description = "Zusaetzlich einen HTML-Bericht schreiben")
    Path htmlReport;

    @Option(names = "--tx-cache", description = "Ordner fuer den Zwischenspeicher des Terminologieservers")
    Path terminologyCache;

    @Option(names = "--protocol", description = "Transformations-Protokoll vollstaendig als CSV schreiben")
    Path protocolCsv;

    @Option(names = "--issues", description = "Meldungen des Validators als CSV schreiben")
    Path issuesCsv;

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
        if (validatorJar == null && validateBundled) {
            validatorJar = FhirValidator.bundledJar().orElseThrow(() -> new IllegalStateException(
                    "Kein mitgelieferter Validator gefunden; Pfad mit --validator angeben"));
        }
        if (validatorJar != null) {
            FhirValidator validator = new FhirValidator(validatorJar, terminologyServer, terminologyCache);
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
        if (protocolCsv != null) {
            StringBuilder csv = new StringBuilder("bereich;element;ergebnis;detail\n");
            for (TransformationLog.Entry e : out.log().entries()) {
                csv.append(csvField(e.scope())).append(';').append(csvField(e.item())).append(';')
                        .append(e.outcome()).append(';').append(csvField(e.detail())).append('\n');
            }
            Files.writeString(protocolCsv, csv, StandardCharsets.UTF_8);
        }
        if (issuesCsv != null && validation != null) {
            StringBuilder csv = new StringBuilder("schweregrad;ort;meldung\n");
            for (ValidationResult.Issue i : validation.issues()) {
                csv.append(i.severity()).append(';').append(csvField(i.location())).append(';')
                        .append(csvField(i.message())).append('\n');
            }
            Files.writeString(issuesCsv, csv, StandardCharsets.UTF_8);
        }
        if (htmlReport != null) {
            Files.writeString(htmlReport, HtmlReport.render(result.report(), out.bundle(), out.log(), validation, mode),
                    StandardCharsets.UTF_8);
            System.out.println("HTML-Bericht geschrieben: " + htmlReport);
        }
        return validation == null || validation.isValid() ? 0 : 2;
    }

    /** Keeps one CSV field on one line and free of the separator. */
    private static String csvField(String value) {
        return value == null ? "" : value.replace(';', ',').replace('\n', ' ').replace('\r', ' ');
    }
}
