package at.darwish.labfhir.core.validation;

import at.darwish.labfhir.core.FhirSupport;
import org.hl7.fhir.r4.model.OperationOutcome;
import org.hl7.fhir.r4.model.Resource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Validates resources with the official HL7 FHIR Validator (validator_cli.jar), run as a
 * separate process. Using the official validator, rather than the validation built into
 * the FHIR library, keeps the measurement independent of the converter.
 *
 * <p>Options used for every run: FHIR 4.0.1, implementation guide
 * {@code hl7.fhir.eu.laboratory#2.1.0}, and either no terminology server
 * ({@code -tx n/a}, structural check only) or a given one.</p>
 */
public final class FhirValidator {

    public static final String IG = "hl7.fhir.eu.laboratory#2.1.0";

    private final Path validatorJar;
    private final String terminologyServer;
    private final Path javaExecutable;
    private final Path terminologyCache;

    /**
     * @param validatorJar      path to validator_cli.jar
     * @param terminologyServer terminology server URL, or {@code null} for an offline,
     *                          structure-only validation
     */
    public FhirValidator(Path validatorJar, String terminologyServer) {
        this(validatorJar, terminologyServer, null);
    }

    /**
     * @param validatorJar      path to validator_cli.jar
     * @param terminologyServer terminology server URL, or {@code null} for an offline,
     *                          structure-only validation
     * @param terminologyCache  directory for cached terminology server responses, or
     *                          {@code null} for the validator's default location; a fixed
     *                          directory makes measurement runs reproducible
     */
    public FhirValidator(Path validatorJar, String terminologyServer, Path terminologyCache) {
        this.validatorJar = Objects.requireNonNull(validatorJar);
        this.terminologyServer = terminologyServer;
        this.terminologyCache = terminologyCache;
        this.javaExecutable = javaExecutable();
    }

    /** File name of the validator shipped with the packaged application. */
    public static final String BUNDLED_JAR = "validator/validator_cli.jar";

    /**
     * The validator shipped with the packaged application, if any: {@value #BUNDLED_JAR} next to the
     * application launcher ({@code jpackage.app-path}) or one level above the application's jar.
     */
    public static Optional<Path> bundledJar() {
        List<Path> roots = new ArrayList<>();
        String appPath = System.getProperty("jpackage.app-path");
        if (appPath != null && Path.of(appPath).getParent() != null) {
            roots.add(Path.of(appPath).getParent());
        }
        try {
            Path jar = Path.of(FhirValidator.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (jar.getParent() != null && jar.getParent().getParent() != null) {
                roots.add(jar.getParent().getParent());
            }
        } catch (Exception e) {
            // no code source location available; only the launcher path is checked
        }
        return roots.stream().map(r -> r.resolve(BUNDLED_JAR)).filter(Files::isRegularFile).findFirst();
    }

    /**
     * The java launcher of the running runtime. In a packaged application the current process is
     * the application launcher, not java, so the runtime's own bin directory is checked first.
     */
    static Path javaExecutable() {
        Path bin = Path.of(System.getProperty("java.home"), "bin");
        for (String name : List.of("java.exe", "java")) {
            if (Files.isRegularFile(bin.resolve(name))) {
                return bin.resolve(name);
            }
        }
        return Path.of(ProcessHandle.current().info().command().orElse("java"));
    }

    public String mode() {
        return terminologyServer == null ? "offline (ohne Terminologieserver)" : "mit Terminologieserver " + terminologyServer;
    }

    public ValidationResult validate(Resource resource) throws IOException, InterruptedException {
        Path dir = Files.createTempDirectory("labfhir-validate");
        try {
            Path input = dir.resolve("resource.json");
            Path output = dir.resolve("outcome.json");
            Files.writeString(input, FhirSupport.r4().newJsonParser().encodeResourceToString(resource),
                    StandardCharsets.UTF_8);

            List<String> cmd = new ArrayList<>(List.of(
                    javaExecutable.toString(), "-Xmx3g", "-jar", validatorJar.toString(),
                    input.toString(),
                    "-version", "4.0.1",
                    "-ig", IG,
                    "-tx", terminologyServer == null ? "n/a" : terminologyServer,
                    "-output", output.toString()));
            if (terminologyCache != null) {
                cmd.add("-txCache");
                cmd.add(terminologyCache.toString());
            }
            Process p = new ProcessBuilder(cmd)
                    .redirectErrorStream(true)
                    .redirectOutput(dir.resolve("validator.log").toFile())
                    .start();
            if (!p.waitFor(15, TimeUnit.MINUTES)) {
                p.destroyForcibly();
                throw new IOException("Validator did not finish within 15 minutes");
            }
            if (!Files.exists(output)) {
                throw new IOException("Validator produced no result, see " + dir.resolve("validator.log"));
            }
            OperationOutcome oo = FhirSupport.r4().newJsonParser()
                    .parseResource(OperationOutcome.class, Files.readString(output, StandardCharsets.UTF_8));
            List<ValidationResult.Issue> issues = new ArrayList<>();
            for (var i : oo.getIssue()) {
                String location = i.hasExpression() ? i.getExpression().getFirst().getValue() : "";
                String message = i.hasDetails() && i.getDetails().hasText() ? i.getDetails().getText() : i.getDiagnostics();
                issues.add(new ValidationResult.Issue(i.getSeverity().toCode(), location, message));
            }
            return new ValidationResult(issues);
        } finally {
            deleteQuietly(dir);
        }
    }

    private static void deleteQuietly(Path dir) {
        try (var files = Files.walk(dir)) {
            files.sorted(java.util.Comparator.reverseOrder()).forEach(f -> f.toFile().delete());
        } catch (IOException ignored) {
            // temporary files only
        }
    }
}
