package at.darwish.labfhir.app.gui;

import at.darwish.labfhir.app.Transformer;
import at.darwish.labfhir.core.FhirSupport;
import at.darwish.labfhir.core.fhir.TransformationLog;
import at.darwish.labfhir.core.report.HtmlReport;
import at.darwish.labfhir.core.validation.FhirValidator;
import at.darwish.labfhir.core.validation.ValidationResult;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.TransferHandler;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.datatransfer.DataFlavor;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * Desktop interface: open a report (file dialog or drag and drop), see the source, the
 * generated bundle, the transformation log and the validation result side by side, and
 * save the bundle or an HTML report.
 */
public final class MainWindow extends JFrame {

    private static final Preferences PREFS = Preferences.userNodeForPackage(MainWindow.class);
    private static final String PREF_VALIDATOR = "validatorJar";
    private static final String PREF_LAST_DIR = "lastDir";

    private final Transformer transformer = new Transformer();

    private final JComboBox<String> sourceBox = new JComboBox<>(new String[]{"automatisch", "lx", "molis"});
    private final JCheckBox txBox = new JCheckBox("mit Terminologieserver (tx.fhir.org)");
    private final JButton validateButton = new JButton("Validieren");
    private final JButton saveBundleButton = new JButton("Bundle speichern");
    private final JButton saveReportButton = new JButton("HTML-Bericht speichern");

    private final JTextArea sourceArea = monospaced();
    private final JTextArea bundleArea = monospaced();
    private final DefaultTableModel logModel = readOnlyModel("Ergebnis", "Bereich", "Element", "Erläuterung");
    private final DefaultTableModel validationModel = readOnlyModel("Schwere", "Ort", "Meldung");
    private final JLabel summary = new JLabel(" ");
    private final JLabel status = new JLabel("Befund öffnen oder hierher ziehen.");

    private Transformer.Result current;
    private ValidationResult validation;
    private String validationMode;

    public MainWindow() {
        super("Laborbefund FHIR Transformer");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout());
        add(toolbar(), BorderLayout.NORTH);
        add(content(), BorderLayout.CENTER);
        add(statusBar(), BorderLayout.SOUTH);
        setTransferHandler(new FileDropHandler());
        updateButtons();
        setPreferredSize(new Dimension(1400, 850));
        pack();
        setLocationRelativeTo(null);
    }

    /** Starts the interface on the event dispatch thread. */
    public static void launch() {
        FlatLightLaf.setup();
        SwingUtilities.invokeLater(() -> new MainWindow().setVisible(true));
    }

    // ------------------------------------------------------------------ layout

    private JComponent toolbar() {
        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        JButton open = new JButton("Befund öffnen");
        open.addActionListener(e -> chooseFile());
        validateButton.addActionListener(e -> validateCurrent());
        saveBundleButton.addActionListener(e -> saveBundle());
        saveReportButton.addActionListener(e -> saveReport());
        JButton settings = new JButton("Validator wählen");
        settings.addActionListener(e -> chooseValidator());

        bar.add(open);
        bar.addSeparator();
        bar.add(new JLabel("Quellformat: "));
        sourceBox.setMaximumSize(new Dimension(130, 30));
        bar.add(sourceBox);
        bar.addSeparator();
        bar.add(validateButton);
        bar.add(txBox);
        bar.addSeparator();
        bar.add(saveBundleButton);
        bar.add(saveReportButton);
        bar.addSeparator();
        bar.add(settings);
        return bar;
    }

    private JComponent content() {
        JTabbedPane right = new JTabbedPane();
        right.addTab("Protokoll", new JScrollPane(table(logModel, 0)));
        right.addTab("Validierung", new JScrollPane(table(validationModel, 0)));

        JPanel rightPanel = new JPanel(new BorderLayout());
        summary.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        rightPanel.add(summary, BorderLayout.NORTH);
        rightPanel.add(right, BorderLayout.CENTER);

        JSplitPane middle = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                titled("FHIR-Bundle (EU Laboratory Report)", new JScrollPane(bundleArea)), rightPanel);
        middle.setResizeWeight(0.5);
        JSplitPane all = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                titled("Befund (Quelle)", new JScrollPane(sourceArea)), middle);
        all.setResizeWeight(0.33);
        return all;
    }

    private JComponent statusBar() {
        status.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        return status;
    }

    private static JComponent titled(String title, JComponent c) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createTitledBorder(title));
        p.add(c, BorderLayout.CENTER);
        return p;
    }

    private static JTextArea monospaced() {
        JTextArea a = new JTextArea();
        a.setEditable(false);
        a.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        return a;
    }

    private static DefaultTableModel readOnlyModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private static JTable table(DefaultTableModel model, int colouredColumn) {
        JTable t = new JTable(model);
        t.setAutoCreateRowSorter(true);
        t.getColumnModel().getColumn(colouredColumn).setCellRenderer(new OutcomeRenderer());
        return t;
    }

    // ------------------------------------------------------------------ actions

    private void chooseFile() {
        JFileChooser fc = new JFileChooser(PREFS.get(PREF_LAST_DIR, null));
        fc.setFileFilter(new FileNameExtensionFilter("Befund-XML", "xml"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            PREFS.put(PREF_LAST_DIR, fc.getSelectedFile().getParent());
            convert(fc.getSelectedFile().toPath());
        }
    }

    private void convert(Path file) {
        String selected = (String) sourceBox.getSelectedItem();
        String source = "automatisch".equals(selected) ? null : selected;
        try {
            current = transformer.convert(file, source, null);
            validation = null;
            sourceArea.setText(current.sourceText());
            sourceArea.setCaretPosition(0);
            bundleArea.setText(FhirSupport.r4().newJsonParser().setPrettyPrint(true)
                    .encodeResourceToString(current.output().bundle()));
            bundleArea.setCaretPosition(0);
            fillLog(current.output().log());
            validationModel.setRowCount(0);
            updateSummary();
            status.setText("Umgewandelt: " + file.getFileName() + " (Quellformat " + current.sourceId() + ")");
        } catch (Exception e) {
            current = null;
            showError("Umwandlung fehlgeschlagen", e);
        }
        updateButtons();
    }

    private void validateCurrent() {
        if (current == null) {
            return;
        }
        String jar = PREFS.get(PREF_VALIDATOR, null);
        if (jar == null || !Files.exists(Path.of(jar))) {
            chooseValidator();
            jar = PREFS.get(PREF_VALIDATOR, null);
            if (jar == null) {
                return;
            }
        }
        FhirValidator validator = new FhirValidator(Path.of(jar), txBox.isSelected() ? "https://tx.fhir.org" : null);
        validationMode = validator.mode();
        validateButton.setEnabled(false);
        status.setText("Validierung läuft (" + validationMode + "), das kann einige Sekunden dauern ...");
        new SwingWorker<ValidationResult, Void>() {
            @Override
            protected ValidationResult doInBackground() throws Exception {
                return validator.validate(current.output().bundle());
            }

            @Override
            protected void done() {
                try {
                    validation = get();
                    fillValidation(validation);
                    updateSummary();
                    status.setText("Validierung abgeschlossen: " + validation.errors() + " Fehler, "
                            + validation.warnings() + " Warnungen");
                } catch (Exception e) {
                    showError("Validierung fehlgeschlagen", e);
                }
                updateButtons();
            }
        }.execute();
    }

    private void chooseValidator() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("validator_cli.jar auswählen");
        fc.setFileFilter(new FileNameExtensionFilter("validator_cli.jar", "jar"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            PREFS.put(PREF_VALIDATOR, fc.getSelectedFile().getAbsolutePath());
        }
    }

    private void saveBundle() {
        Path target = chooseTarget("bundle.json", "JSON", "json");
        if (target != null) {
            write(target, bundleArea.getText());
        }
    }

    private void saveReport() {
        Path target = chooseTarget("bericht.html", "HTML", "html");
        if (target != null) {
            write(target, HtmlReport.render(current.report(), current.output().bundle(), current.output().log(),
                    validation, validationMode));
        }
    }

    private Path chooseTarget(String name, String label, String ext) {
        JFileChooser fc = new JFileChooser(PREFS.get(PREF_LAST_DIR, null));
        fc.setSelectedFile(new File(fc.getCurrentDirectory(), name));
        fc.setFileFilter(new FileNameExtensionFilter(label, ext));
        return fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION ? fc.getSelectedFile().toPath() : null;
    }

    private void write(Path target, String text) {
        try {
            Files.writeString(target, text, StandardCharsets.UTF_8);
            status.setText("Gespeichert: " + target);
        } catch (Exception e) {
            showError("Speichern fehlgeschlagen", e);
        }
    }

    // ------------------------------------------------------------------ view updates

    private void fillLog(TransformationLog log) {
        logModel.setRowCount(0);
        for (TransformationLog.Entry e : log.entries()) {
            logModel.addRow(new Object[]{e.outcome().name(), e.scope(), e.item(), e.detail()});
        }
    }

    private void fillValidation(ValidationResult result) {
        validationModel.setRowCount(0);
        for (ValidationResult.Issue i : result.issues()) {
            validationModel.addRow(new Object[]{i.severity(), i.location(), i.message()});
        }
    }

    private void updateSummary() {
        if (current == null) {
            summary.setText(" ");
            return;
        }
        var counts = current.output().log().countByOutcome();
        String v = validation == null ? "nicht validiert"
                : validation.errors() + " Fehler, " + validation.warnings() + " Warnungen";
        summary.setText(String.format("<html><b>%d Ergebnisse</b>, %d Ressourcen &nbsp; | &nbsp; Protokoll: "
                        + "%d vollständig, %d mit Verlust, %d nicht abgebildet, %d verworfen &nbsp; | &nbsp; Validierung: %s</html>",
                current.report().results().size(), current.output().bundle().getEntry().size(),
                counts.get(TransformationLog.Outcome.MAPPED), counts.get(TransformationLog.Outcome.LOSSY),
                counts.get(TransformationLog.Outcome.UNMAPPED), counts.get(TransformationLog.Outcome.DROPPED), v));
    }

    private void updateButtons() {
        boolean has = current != null;
        validateButton.setEnabled(has);
        saveBundleButton.setEnabled(has);
        saveReportButton.setEnabled(has);
    }

    private void showError(String title, Exception e) {
        Throwable cause = e.getCause() != null && e instanceof java.util.concurrent.ExecutionException ? e.getCause() : e;
        status.setText(title + ": " + cause.getMessage());
        JOptionPane.showMessageDialog(this, cause.getMessage(), title, JOptionPane.ERROR_MESSAGE);
    }

    // ------------------------------------------------------------------ helpers

    /** Colours outcome and severity values. */
    private static final class OutcomeRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, selected, focus, row, column);
            if (!selected) {
                c.setForeground(switch (String.valueOf(value)) {
                    case "MAPPED" -> new Color(0x1B6E2E);
                    case "LOSSY", "warning" -> new Color(0x9A6200);
                    case "UNMAPPED", "error", "fatal" -> new Color(0xB00020);
                    case "DROPPED" -> Color.GRAY;
                    default -> table.getForeground();
                });
            }
            return c;
        }
    }

    /** Accepts a dropped XML file. */
    private final class FileDropHandler extends TransferHandler {
        @Override
        public boolean canImport(TransferSupport support) {
            return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
        }

        @Override
        @SuppressWarnings("unchecked")
        public boolean importData(TransferSupport support) {
            try {
                List<File> files = (List<File>) support.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                if (!files.isEmpty()) {
                    convert(files.getFirst().toPath());
                    return true;
                }
            } catch (Exception e) {
                showError("Datei konnte nicht geöffnet werden", e);
            }
            return false;
        }
    }
}
