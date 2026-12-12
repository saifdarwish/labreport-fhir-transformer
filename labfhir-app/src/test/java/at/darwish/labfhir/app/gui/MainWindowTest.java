package at.darwish.labfhir.app.gui;

import at.darwish.labfhir.core.validation.ValidationResult;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Drives the window without showing it. Skipped on machines without a display (CI). */
class MainWindowTest {

    @BeforeAll
    static void needsDisplay() {
        assumeFalse(GraphicsEnvironment.isHeadless(), "no display");
    }

    private static Path fixture(String name) throws Exception {
        return Path.of(MainWindowTest.class.getResource("/lx/" + name).toURI());
    }

    private static <T> T onEdt(java.util.function.Supplier<T> s) throws Exception {
        AtomicReference<T> r = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> r.set(s.get()));
        return r.get();
    }

    private static MainWindow window(String fixture) throws Exception {
        Path p = fixture(fixture);
        return onEdt(() -> {
            MainWindow.setupLookAndFeel();
            MainWindow w = new MainWindow();
            w.open(p);
            return w;
        });
    }

    @Test
    void showsResultsHeaderAndDetail() throws Exception {
        MainWindow w = window("lx_bga_venoes_synthetisch.xml");
        onEdt(() -> {
            int rows = w.resultsTable().getRowCount();
            assertThat(rows).isGreaterThan(0);
            assertThat(w.tabs().getTitleAt(0)).isEqualTo("Ergebnisse (" + rows + ")");
            assertThat(w.badgeTexts()).startsWith(rows + " Ergebnisse").contains("Nicht validiert");
            assertThat(w.detailText()).contains("Wert").contains("LOINC").contains("Übertragung");
            // values use a decimal comma like the reference ranges
            for (int i = 0; i < rows; i++) {
                assertThat(String.valueOf(w.resultsTable().getValueAt(i, 1))).doesNotContainPattern("\\d\\.\\d");
            }
            w.dispose();
            return null;
        });
    }

    @Test
    void logFilterHidesCompleteEntries() throws Exception {
        MainWindow w = window("lx_bga_venoes_synthetisch.xml");
        onEdt(() -> {
            int all = w.logTable().getRowCount();
            w.logFilter().setSelectedIndex(1);
            int deviations = w.logTable().getRowCount();
            assertThat(deviations).isLessThan(all).isGreaterThan(0);
            for (int i = 0; i < deviations; i++) {
                assertThat(w.logTable().getValueAt(i, 0)).isNotEqualTo("Vollständig");
            }
            assertThat(w.tabs().getTitleAt(1)).isEqualTo("Protokoll (" + deviationCount(w) + " Abweichungen)");
            w.dispose();
            return null;
        });
    }

    private static int deviationCount(MainWindow w) {
        int n = 0;
        for (int i = 0; i < w.logTable().getRowCount(); i++) {
            Object s = w.logTable().getValueAt(i, 0);
            if ("Mit Verlust".equals(s) || "Nicht abgebildet".equals(s)) {
                n++;
            }
        }
        return n;
    }

    @Test
    void validationIsGroupedSortedAndReadable() throws Exception {
        MainWindow w = window("lx_bga_venoes_synthetisch.xml");
        ValidationResult result = new ValidationResult(List.of(
                new ValidationResult.Issue("warning", "Bundle.entry[7].resource/*Observation/a*/.code", "Code unbekannt"),
                new ValidationResult.Issue("warning", "Bundle.entry[8].resource/*Observation/b*/.code", "Code unbekannt"),
                new ValidationResult.Issue("information", "Bundle.entry[1].resource", "nur ein Hinweis"),
                new ValidationResult.Issue("error", "Bundle.entry[7].resource/*Observation/a*/.category", "Kategorie fehlt")));
        onEdt(() -> {
            w.showValidation(result, "offline");
            assertThat(w.badgeTexts()).endsWith("Ungültig: 1 Fehler");
            assertThat(w.tabs().getSelectedIndex()).isEqualTo(2);
            // grouped: error first, two equal warnings in one row, information hidden
            assertThat(w.validationTable().getRowCount()).isEqualTo(2);
            assertThat(w.validationTable().getValueAt(0, 0)).isEqualTo("Fehler");
            assertThat(String.valueOf(w.validationTable().getValueAt(0, 2))).startsWith("Ergebnis: ").endsWith("› category");
            assertThat(w.validationTable().getValueAt(1, 1)).isEqualTo(2);
            assertThat(w.validationTable().getValueAt(1, 2)).isEqualTo("2 Ergebnisse");
            w.groupIssues().doClick();
            assertThat(w.validationTable().getRowCount()).isEqualTo(3);
            w.dispose();
            return null;
        });
    }

    @Test
    void flatLayoutAndDetailOfAbsentValue() throws Exception {
        MainWindow w = window("lx_bga_kapillaer_flach_synthetisch.xml");
        onEdt(() -> {
            assertThat(w.resultsTable().getRowCount()).isEqualTo(9);
            assertThat(w.statusText()).startsWith("Umgewandelt: 9 Ergebnisse");
            int elga = -1;
            for (int i = 0; i < w.resultsTable().getRowCount(); i++) {
                if (String.valueOf(w.resultsTable().getValueAt(i, 5)).startsWith("ELGA")) {
                    elga = i;
                }
            }
            assertThat(elga).isNotNegative();
            w.resultsTable().setRowSelectionInterval(elga, elga);
            assertThat(w.detailText()).contains("ELGA-Code").contains("Mit Verlust");
            w.dispose();
            return null;
        });
    }

    @Test
    void brokenFileKeepsWindowUsable() throws Exception {
        Path broken = java.nio.file.Files.createTempFile("labfhir", ".xml");
        java.nio.file.Files.writeString(broken, "<report_order><id>1");
        MainWindow w = onEdt(() -> {
            MainWindow.setupLookAndFeel();
            MainWindow m = new MainWindow();
            m.open(broken);
            return m;
        });
        onEdt(() -> {
            assertThat(w.statusText()).startsWith("Der Befund konnte nicht umgewandelt werden.");
            assertThat(w.resultsTable().getRowCount()).isZero();
            assertThat(w.tabs().isShowing()).isFalse();
            w.dispose();
            return null;
        });
        java.nio.file.Files.deleteIfExists(broken);
    }
}
