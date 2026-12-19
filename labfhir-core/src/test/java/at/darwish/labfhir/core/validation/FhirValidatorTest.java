package at.darwish.labfhir.core.validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class FhirValidatorTest {

    @Test
    void usesTheJavaLauncherOfTheRunningRuntime() {
        Path java = FhirValidator.javaExecutable();
        assertThat(java).isRegularFile();
        assertThat(java.getFileName().toString()).startsWith("java");
    }

    @Test
    void findsTheValidatorShippedNextToTheLauncher(@TempDir Path app) throws Exception {
        Path jar = app.resolve(FhirValidator.BUNDLED_JAR);
        Files.createDirectories(jar.getParent());
        Files.writeString(jar, "");
        String old = System.getProperty("jpackage.app-path");
        System.setProperty("jpackage.app-path", app.resolve("LabFHIR.exe").toString());
        try {
            assertThat(FhirValidator.bundledJar()).contains(jar);
        } finally {
            if (old == null) {
                System.clearProperty("jpackage.app-path");
            } else {
                System.setProperty("jpackage.app-path", old);
            }
        }
    }
}
