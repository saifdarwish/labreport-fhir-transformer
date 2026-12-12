package at.darwish.labfhir.app;

import at.darwish.labfhir.adapter.lx.LxAdapter;
import at.darwish.labfhir.adapter.molis.MolisAdapter;
import at.darwish.labfhir.core.FhirSupport;
import at.darwish.labfhir.core.adapter.SourceAdapter;
import at.darwish.labfhir.core.fhir.BundleBuilder;
import at.darwish.labfhir.core.fhir.TransformationLog;
import at.darwish.labfhir.core.model.LabReport;
import at.darwish.labfhir.core.terminology.CodeMapper;
import at.darwish.labfhir.core.terminology.SectionMapper;
import at.darwish.labfhir.core.terminology.SpecimenTypeMapper;
import at.darwish.labfhir.core.terminology.UnitMapper;
import at.darwish.labfhir.core.validation.FhirValidator;
import at.darwish.labfhir.core.validation.ValidationResult;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.io.InputStream;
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

    @Option(names = {"-s", "--source"}, required = true, description = "Quellformat: lx oder molis")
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

    @Override
    public Integer call() throws Exception {
        SourceAdapter adapter = switch (source.toLowerCase()) {
            case "lx" -> new LxAdapter();
            case "molis" -> new MolisAdapter();
            default -> throw new IllegalArgumentException("Unbekanntes Quellformat: " + source);
        };
        LabReport report;
        try (InputStream in = Files.newInputStream(input)) {
            report = adapter.read(in);
        }
        CodeMapper codes = codeTable != null
                ? new CodeMapper(Files.newInputStream(codeTable), codeTable.toString())
                : CodeMapper.fromResource("/" + adapter.sourceId() + "/codes-testkorpus.csv");
        BundleBuilder builder = new BundleBuilder(codes, UnitMapper.defaults(),
                SpecimenTypeMapper.defaults(), SectionMapper.defaults());
        BundleBuilder.Output out = builder.build(report);

        Files.writeString(output, FhirSupport.r4().newJsonParser().setPrettyPrint(true)
                .encodeResourceToString(out.bundle()), StandardCharsets.UTF_8);
        System.out.printf("Bundle geschrieben: %s (%d Ressourcen, %d Ergebnisse)%n",
                output, out.bundle().getEntry().size(), report.results().size());
        System.out.println("Transformations-Protokoll: " + out.log().countByOutcome());
        for (TransformationLog.Entry e : out.log().entries()) {
            if (e.outcome() != TransformationLog.Outcome.MAPPED) {
                System.out.printf("  %-8s %-12s %-15s %s%n", e.outcome(), e.scope(), e.item(), e.detail());
            }
        }

        if (validatorJar == null) {
            return 0;
        }
        FhirValidator validator = new FhirValidator(validatorJar, terminologyServer);
        System.out.println("Validierung " + validator.mode() + " ...");
        ValidationResult result = validator.validate(out.bundle());
        System.out.printf("Validierung: %d Fehler, %d Warnungen, %d Hinweise%n",
                result.errors(), result.warnings(), result.count("information"));
        for (ValidationResult.Issue i : result.issues()) {
            if (!"information".equals(i.severity())) {
                System.out.printf("  %-8s %s%n           %s%n", i.severity(), i.location(), i.message());
            }
        }
        return result.isValid() ? 0 : 2;
    }
}
