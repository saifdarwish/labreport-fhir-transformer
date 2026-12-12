package at.darwish.labfhir.app.gui;

import at.darwish.labfhir.app.Transformer;
import at.darwish.labfhir.core.FhirSupport;
import at.darwish.labfhir.core.fhir.TransformationLog;
import at.darwish.labfhir.core.fhir.TransformationLog.Outcome;
import at.darwish.labfhir.core.report.HtmlReport;
import at.darwish.labfhir.core.validation.FhirValidator;
import at.darwish.labfhir.core.validation.ValidationResult;
import com.formdev.flatlaf.FlatLightLaf;
import org.hl7.fhir.r4.model.Coding;
import org.hl7.fhir.r4.model.Observation;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.TransferHandler;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import javax.swing.RowFilter;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * Desktop interface. One report at a time: open it (dialog or drag and drop), read the
 * results, check the transformation log and the validation, save bundle or report.
 */
public final class MainWindow extends JFrame {

    private static final Preferences PREFS = Preferences.userNodeForPackage(MainWindow.class);
    private static final String PREF_VALIDATOR = "validatorJar";
    private static final String PREF_LAST_DIR = "lastDir";
    private static final String PREF_TX = "useTerminologyServer";
    private static final String TX_SERVER = "https://tx.fhir.org";
    private static final String APP_TITLE = "Laborbefund FHIR Transformer";

    private final Transformer transformer = new Transformer();

    // actions
    private final JButton openButton = new JButton("Befund öffnen");
    private final JButton validateButton = new JButton("Validieren");
    private final JButton saveBundleButton = new JButton("Bundle speichern");
    private final JButton saveReportButton = new JButton("Bericht speichern");
    private final JCheckBox txBox = new JCheckBox("mit Terminologieserver", PREFS.getBoolean(PREF_TX, false));
    private final JComboBox<String> sourceBox = new JComboBox<>(new String[]{"Automatisch", "LX", "MOLIS"});
    private final JMenuItem validateItem = new JMenuItem("Validieren");
    private final JMenuItem saveBundleItem = new JMenuItem("Bundle speichern ...");
    private final JMenuItem saveReportItem = new JMenuItem("Bericht speichern ...");

    // header
    private final JLabel fileLabel = new JLabel(" ");
    private final Badge resultsBadge = new Badge();
    private final Badge logBadge = new Badge();
    private final Badge validationBadge = new Badge();

    // content
    private final CardLayout cards = new CardLayout();
    private final JPanel centre = new JPanel(cards);
    private final JTabbedPane tabs = new JTabbedPane();
    private final DefaultTableModel resultsModel = readOnlyModel(
            "Untersuchung", "Wert", "Einheit", "Referenzbereich", "Bewertung", "Code");
    private final DefaultTableModel logModel = readOnlyModel("Status", "Bereich", "Element", "Erläuterung");
    private final DefaultTableModel validationModel = readOnlyModel("Schwere", "Ort", "Meldung");
    private final JTable logTable = table(logModel);
    private final JTable validationTable = table(validationModel);
    private final JComboBox<String> logFilter = new JComboBox<>(new String[]{"Alle Einträge", "Nur Abweichungen"});
    private final JCheckBox showInfos = new JCheckBox("Hinweise anzeigen");
    private final JTextArea bundleArea = monospaced();
    private final JTextArea sourceArea = monospaced();

    // status bar
    private final JLabel status = new JLabel("Bereit.");
    private final JProgressBar progress = new JProgressBar();

    private Transformer.Result current;
    private ValidationResult validation;
    private String validationMode;

    public MainWindow() {
        super(APP_TITLE);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setJMenuBar(menuBar());
        setLayout(new BorderLayout());
        JPanel top = new JPanel(new BorderLayout());
        top.add(toolbar(), BorderLayout.NORTH);
        top.add(header(), BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        centre.add(emptyState(), "empty");
        centre.add(content(), "content");
        add(centre, BorderLayout.CENTER);
        add(statusBar(), BorderLayout.SOUTH);
        setTransferHandler(new FileDropHandler());
        resetHeader();
        updateActions();
        setPreferredSize(new Dimension(1280, 800));
        pack();
        setLocationRelativeTo(null);
    }

    /** Starts the interface on the event dispatch thread. */
    public static void launch() {
        FlatLightLaf.setup();
        SwingUtilities.invokeLater(() -> new MainWindow().setVisible(true));
    }

    // ------------------------------------------------------------------ layout

    private JMenuBar menuBar() {
        JMenuBar bar = new JMenuBar();
        JMenu file = new JMenu("Datei");
        file.setMnemonic(KeyEvent.VK_D);
        JMenuItem open = new JMenuItem("Befund öffnen ...");
        open.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_O, InputEvent.CTRL_DOWN_MASK));
        open.addActionListener(e -> chooseFile());
        saveBundleItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK));
        saveBundleItem.addActionListener(e -> saveBundle());
        saveReportItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_S,
                InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK));
        saveReportItem.addActionListener(e -> saveReport());
        JMenuItem exit = new JMenuItem("Beenden");
        exit.addActionListener(e -> dispose());
        file.add(open);
        file.addSeparator();
        file.add(saveBundleItem);
        file.add(saveReportItem);
        file.addSeparator();
        file.add(exit);

        JMenu tools = new JMenu("Extras");
        tools.setMnemonic(KeyEvent.VK_E);
        validateItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0));
        validateItem.addActionListener(e -> validateCurrent());
        JCheckBoxMenuItem txItem = new JCheckBoxMenuItem("Terminologieserver verwenden (" + TX_SERVER + ")", txBox.isSelected());
        txItem.addActionListener(e -> setTx(txItem.isSelected()));
        txBox.addActionListener(e -> {
            txItem.setSelected(txBox.isSelected());
            setTx(txBox.isSelected());
        });
        JMenuItem validator = new JMenuItem("Validator auswählen ...");
        validator.addActionListener(e -> chooseValidator());
        tools.add(validateItem);
        tools.add(txItem);
        tools.addSeparator();
        tools.add(validator);

        bar.add(file);
        bar.add(tools);
        return bar;
    }

    private JComponent toolbar() {
        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        bar.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        openButton.setToolTipText("Befund-XML öffnen (Strg+O)");
        openButton.addActionListener(e -> chooseFile());
        validateButton.setToolTipText("Bundle mit dem HL7-Validator prüfen (F5)");
        validateButton.addActionListener(e -> validateCurrent());
        saveBundleButton.setToolTipText("FHIR-Bundle als JSON speichern (Strg+S)");
        saveBundleButton.addActionListener(e -> saveBundle());
        saveReportButton.setToolTipText("Transformationsbericht als HTML speichern (Strg+Umschalt+S)");
        saveReportButton.addActionListener(e -> saveReport());
        sourceBox.setToolTipText("Quellformat; automatisch anhand des Dokuments erkannt");
        sourceBox.setMaximumSize(new Dimension(140, 30));
        txBox.setToolTipText("Codes zusätzlich gegen " + TX_SERVER + " prüfen (benötigt Internet)");

        bar.add(openButton);
        bar.add(Box.createHorizontalStrut(6));
        bar.add(new JLabel("Quellformat:"));
        bar.add(Box.createHorizontalStrut(4));
        bar.add(sourceBox);
        bar.addSeparator();
        bar.add(validateButton);
        bar.add(Box.createHorizontalStrut(4));
        bar.add(txBox);
        bar.addSeparator();
        bar.add(saveBundleButton);
        bar.add(saveReportButton);
        return bar;
    }

    private JComponent header() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 1, 0, new Color(0xDADCE0)),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        fileLabel.setFont(fileLabel.getFont().deriveFont(Font.BOLD, fileLabel.getFont().getSize() + 1f));
        p.add(fileLabel, BorderLayout.WEST);
        JPanel badges = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        badges.add(resultsBadge);
        badges.add(logBadge);
        badges.add(validationBadge);
        p.add(badges, BorderLayout.EAST);
        return p;
    }

    private JComponent emptyState() {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.add(Box.createVerticalGlue());
        JLabel title = new JLabel("Befund öffnen oder hierher ziehen", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.PLAIN, title.getFont().getSize() + 6f));
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel hint = new JLabel("Unterstützt: Befund-XML des neuen und des bisherigen Laborsystems", SwingConstants.CENTER);
        hint.setForeground(Color.GRAY);
        hint.setAlignmentX(Component.CENTER_ALIGNMENT);
        JButton open = new JButton("Befund öffnen ...");
        open.setAlignmentX(Component.CENTER_ALIGNMENT);
        open.addActionListener(e -> chooseFile());
        p.add(title);
        p.add(Box.createVerticalStrut(8));
        p.add(hint);
        p.add(Box.createVerticalStrut(16));
        p.add(open);
        p.add(Box.createVerticalGlue());
        return p;
    }

    private JComponent content() {
        JTable results = table(resultsModel);
        results.getColumnModel().getColumn(0).setPreferredWidth(320);
        results.getColumnModel().getColumn(3).setPreferredWidth(140);
        tabs.addTab("Ergebnisse", new JScrollPane(results));

        logTable.getColumnModel().getColumn(0).setCellRenderer(new StatusRenderer());
        logTable.getColumnModel().getColumn(0).setPreferredWidth(130);
        logTable.getColumnModel().getColumn(3).setPreferredWidth(520);
        logFilter.addActionListener(e -> applyLogFilter());
        tabs.addTab("Protokoll", withFilter(logTable, logFilter));

        validationTable.getColumnModel().getColumn(0).setCellRenderer(new StatusRenderer());
        validationTable.getColumnModel().getColumn(0).setPreferredWidth(90);
        validationTable.getColumnModel().getColumn(1).setPreferredWidth(320);
        validationTable.getColumnModel().getColumn(2).setPreferredWidth(620);
        showInfos.addActionListener(e -> applyValidationFilter());
        tabs.addTab("Validierung", withFilter(validationTable, showInfos));

        tabs.addTab("FHIR-Bundle (JSON)", new JScrollPane(bundleArea));
        tabs.addTab("Befund (XML)", new JScrollPane(sourceArea));
        return tabs;
    }

    private static JComponent withFilter(JTable table, JComponent filter) {
        JPanel p = new JPanel(new BorderLayout());
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        bar.add(filter);
        p.add(bar, BorderLayout.NORTH);
        p.add(new JScrollPane(table), BorderLayout.CENTER);
        return p;
    }

    private JComponent statusBar() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0xDADCE0)),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)));
        progress.setIndeterminate(true);
        progress.setVisible(false);
        progress.setPreferredSize(new Dimension(160, 14));
        p.add(status, BorderLayout.CENTER);
        p.add(progress, BorderLayout.EAST);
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

    private static JTable table(DefaultTableModel model) {
        JTable t = new JTable(model) {
            @Override
            public String getToolTipText(java.awt.event.MouseEvent e) {
                int row = rowAtPoint(e.getPoint());
                int col = columnAtPoint(e.getPoint());
                Object v = row >= 0 && col >= 0 ? getValueAt(row, col) : null;
                return v == null || v.toString().isEmpty() ? null : v.toString();
            }
        };
        t.setRowSorter(new TableRowSorter<>(model));
        t.setRowHeight(t.getRowHeight() + 4);
        t.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        return t;
    }

    // ------------------------------------------------------------------ actions

    private void chooseFile() {
        JFileChooser fc = new JFileChooser(PREFS.get(PREF_LAST_DIR, null));
        fc.setFileFilter(new FileNameExtensionFilter("Befund-XML (*.xml)", "xml"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            PREFS.put(PREF_LAST_DIR, fc.getSelectedFile().getParent());
            convert(fc.getSelectedFile().toPath());
        }
    }

    private void convert(Path file) {
        String selected = ((String) sourceBox.getSelectedItem()).toLowerCase();
        String source = "automatisch".equals(selected) ? null : selected;
        try {
            current = transformer.convert(file, source, null);
            validation = null;
            fillResults();
            fillLog(current.output().log());
            validationModel.setRowCount(0);
            bundleArea.setText(FhirSupport.r4().newJsonParser().setPrettyPrint(true)
                    .encodeResourceToString(current.output().bundle()));
            bundleArea.setCaretPosition(0);
            sourceArea.setText(current.sourceText());
            sourceArea.setCaretPosition(0);
            setTitle(file.getFileName() + " – " + APP_TITLE);
            fileLabel.setText(file.getFileName() + "   (Quellformat " + current.sourceId().toUpperCase() + ")");
            updateHeader();
            cards.show(centre, "content");
            tabs.setSelectedIndex(0);
            int n = current.report().results().size();
            status.setText(n == 0
                    ? "Keine Ergebnisse gefunden. Bitte Quellformat und Aufbau der Datei prüfen."
                    : "Umgewandelt: " + n + " Ergebnisse. Zum Prüfen „Validieren“ wählen.");
        } catch (Exception e) {
            current = null;
            showError("Der Befund konnte nicht umgewandelt werden.", e);
        }
        updateActions();
    }

    private void validateCurrent() {
        if (current == null) {
            return;
        }
        String jar = PREFS.get(PREF_VALIDATOR, null);
        if (jar == null || !Files.exists(Path.of(jar))) {
            JOptionPane.showMessageDialog(this,
                    "Für die Validierung wird der HL7 FHIR Validator (validator_cli.jar) benötigt.\n"
                            + "Bitte im nächsten Schritt die Datei auswählen.",
                    "Validator auswählen", JOptionPane.INFORMATION_MESSAGE);
            chooseValidator();
            jar = PREFS.get(PREF_VALIDATOR, null);
            if (jar == null) {
                return;
            }
        }
        FhirValidator validator = new FhirValidator(Path.of(jar), txBox.isSelected() ? TX_SERVER : null);
        validationMode = validator.mode();
        setBusy(true, "Validierung läuft (" + validationMode + ") ...");
        validationBadge.show("Validierung läuft", Badge.Tone.BUSY);
        new SwingWorker<ValidationResult, Void>() {
            @Override
            protected ValidationResult doInBackground() throws Exception {
                return validator.validate(current.output().bundle());
            }

            @Override
            protected void done() {
                setBusy(false, null);
                try {
                    validation = get();
                    fillValidation(validation);
                    updateHeader();
                    status.setText("Validierung abgeschlossen: " + validation.errors() + " Fehler, "
                            + validation.warnings() + " Warnungen (" + validationMode + ").");
                    if (validation.errors() > 0) {
                        tabs.setSelectedIndex(2);
                    }
                } catch (Exception e) {
                    updateHeader();
                    showError("Die Validierung ist fehlgeschlagen.", e);
                }
                updateActions();
            }
        }.execute();
    }

    private void chooseValidator() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("validator_cli.jar auswählen");
        fc.setFileFilter(new FileNameExtensionFilter("HL7 FHIR Validator (validator_cli.jar)", "jar"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            PREFS.put(PREF_VALIDATOR, fc.getSelectedFile().getAbsolutePath());
            status.setText("Validator: " + fc.getSelectedFile().getAbsolutePath());
        }
    }

    private void setTx(boolean on) {
        txBox.setSelected(on);
        PREFS.putBoolean(PREF_TX, on);
    }

    private void saveBundle() {
        if (current == null) {
            return;
        }
        Path target = chooseTarget(baseName() + "_bundle.json", "JSON (*.json)", "json");
        if (target != null) {
            write(target, bundleArea.getText());
        }
    }

    private void saveReport() {
        if (current == null) {
            return;
        }
        Path target = chooseTarget(baseName() + "_bericht.html", "HTML (*.html)", "html");
        if (target != null) {
            write(target, HtmlReport.render(current.report(), current.output().bundle(), current.output().log(),
                    validation, validationMode));
        }
    }

    private String baseName() {
        String t = getTitle();
        int dot = t.indexOf(".xml");
        return dot > 0 ? t.substring(0, dot) : "befund";
    }

    private Path chooseTarget(String name, String label, String ext) {
        JFileChooser fc = new JFileChooser(PREFS.get(PREF_LAST_DIR, null));
        fc.setSelectedFile(new File(fc.getCurrentDirectory(), name));
        fc.setFileFilter(new FileNameExtensionFilter(label, ext));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        Path p = fc.getSelectedFile().toPath();
        if (Files.exists(p) && JOptionPane.showConfirmDialog(this, p.getFileName() + " existiert bereits. Überschreiben?",
                "Datei überschreiben", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return null;
        }
        return p;
    }

    private void write(Path target, String text) {
        try {
            Files.writeString(target, text, StandardCharsets.UTF_8);
            status.setText("Gespeichert: " + target);
        } catch (Exception e) {
            showError("Die Datei konnte nicht gespeichert werden.", e);
        }
    }

    // ------------------------------------------------------------------ view updates

    private void fillResults() {
        resultsModel.setRowCount(0);
        for (var e : current.output().bundle().getEntry()) {
            if (e.getResource() instanceof Observation o) {
                resultsModel.addRow(new Object[]{
                        o.getCode().getText(), value(o),
                        o.hasValueQuantity() && o.getValueQuantity().hasUnit() ? o.getValueQuantity().getUnit() : "",
                        o.hasReferenceRange() && o.getReferenceRangeFirstRep().hasText() ? o.getReferenceRangeFirstRep().getText() : "",
                        assessment(o), code(o)});
            }
        }
    }

    private void fillLog(TransformationLog log) {
        logModel.setRowCount(0);
        for (TransformationLog.Entry e : log.entries()) {
            logModel.addRow(new Object[]{label(e.outcome()), e.scope(), e.item(), e.detail()});
        }
        applyLogFilter();
    }

    private void fillValidation(ValidationResult result) {
        validationModel.setRowCount(0);
        for (ValidationResult.Issue i : result.issues()) {
            validationModel.addRow(new Object[]{severity(i.severity()), i.location(), i.message()});
        }
        applyValidationFilter();
    }

    private void applyLogFilter() {
        @SuppressWarnings("unchecked")
        TableRowSorter<DefaultTableModel> s = (TableRowSorter<DefaultTableModel>) logTable.getRowSorter();
        s.setRowFilter(logFilter.getSelectedIndex() == 1
                ? RowFilter.notFilter(RowFilter.regexFilter("^" + label(Outcome.MAPPED) + "$", 0)) : null);
    }

    private void applyValidationFilter() {
        @SuppressWarnings("unchecked")
        TableRowSorter<DefaultTableModel> s = (TableRowSorter<DefaultTableModel>) validationTable.getRowSorter();
        s.setRowFilter(showInfos.isSelected() ? null : RowFilter.notFilter(RowFilter.regexFilter("^Hinweis$", 0)));
    }

    private void resetHeader() {
        fileLabel.setText("Kein Befund geöffnet");
        resultsBadge.setVisible(false);
        logBadge.setVisible(false);
        validationBadge.setVisible(false);
    }

    private void updateHeader() {
        if (current == null) {
            resetHeader();
            return;
        }
        int n = current.report().results().size();
        resultsBadge.show(n == 0 ? "Keine Ergebnisse gefunden" : n + " Ergebnisse",
                n == 0 ? Badge.Tone.ERROR : Badge.Tone.NEUTRAL);

        var counts = current.output().log().countByOutcome();
        int lossy = counts.get(Outcome.LOSSY);
        int unmapped = counts.get(Outcome.UNMAPPED);
        logBadge.show("Übertragung: " + lossy + " mit Verlust, " + unmapped + " nicht abgebildet",
                unmapped > 0 ? Badge.Tone.WARN : lossy > 0 ? Badge.Tone.WARN : Badge.Tone.OK);

        if (validation == null) {
            validationBadge.show("Nicht validiert", Badge.Tone.NEUTRAL);
        } else if (validation.errors() > 0) {
            validationBadge.show("Ungültig: " + validation.errors() + " Fehler", Badge.Tone.ERROR);
        } else {
            validationBadge.show("Gültig (" + validation.warnings() + " Warnungen)", Badge.Tone.OK);
        }

        tabs.setTitleAt(0, "Ergebnisse (" + resultsModel.getRowCount() + ")");
        tabs.setTitleAt(1, "Protokoll (" + (lossy + unmapped) + " Abweichungen)");
        tabs.setTitleAt(2, validation == null ? "Validierung"
                : "Validierung (" + validation.errors() + " Fehler, " + validation.warnings() + " Warnungen)");
    }

    private void updateActions() {
        boolean has = current != null;
        boolean busy = progress.isVisible();
        validateButton.setEnabled(has && !busy);
        validateItem.setEnabled(has && !busy);
        saveBundleButton.setEnabled(has);
        saveBundleItem.setEnabled(has);
        saveReportButton.setEnabled(has);
        saveReportItem.setEnabled(has);
        openButton.setEnabled(!busy);
    }

    private void setBusy(boolean busy, String message) {
        progress.setVisible(busy);
        if (message != null) {
            status.setText(message);
        }
        updateActions();
    }

    private void showError(String message, Exception e) {
        Throwable cause = e instanceof java.util.concurrent.ExecutionException && e.getCause() != null ? e.getCause() : e;
        status.setText(message);
        JOptionPane.showMessageDialog(this, message + "\n\n" + cause.getMessage(), "Fehler", JOptionPane.ERROR_MESSAGE);
    }

    // ------------------------------------------------------------------ texts

    private static String label(Outcome o) {
        return switch (o) {
            case MAPPED -> "Vollständig";
            case LOSSY -> "Mit Verlust";
            case UNMAPPED -> "Nicht abgebildet";
            case DROPPED -> "Verworfen";
        };
    }

    private static String severity(String s) {
        return switch (s) {
            case "fatal", "error" -> "Fehler";
            case "warning" -> "Warnung";
            default -> "Hinweis";
        };
    }

    private static String value(Observation o) {
        if (o.hasValueQuantity()) {
            var q = o.getValueQuantity();
            return (q.hasComparator() ? q.getComparator().toCode() + " " : "") + q.getValue().toPlainString();
        }
        if (o.hasValueStringType()) {
            return o.getValueStringType().getValue();
        }
        if (o.hasDataAbsentReason()) {
            return switch (o.getDataAbsentReason().getCodingFirstRep().getCode()) {
                case "error" -> "kein Wert (Messfehler)";
                case "not-performed" -> "kein Wert (nicht durchgeführt)";
                default -> "kein Wert";
            };
        }
        return "";
    }

    private static String assessment(Observation o) {
        if (!o.hasInterpretation()) {
            return "";
        }
        return switch (o.getInterpretationFirstRep().getCodingFirstRep().getCode()) {
            case "H" -> "erhöht";
            case "HH" -> "stark erhöht";
            case "L" -> "erniedrigt";
            case "LL" -> "stark erniedrigt";
            case "N" -> "normal";
            default -> "auffällig";
        };
    }

    private static String code(Observation o) {
        for (Coding c : o.getCode().getCoding()) {
            if ("http://loinc.org".equals(c.getSystem())) {
                return "LOINC " + c.getCode();
            }
            if (c.getSystem() != null && c.getSystem().contains("elga")) {
                return "ELGA " + c.getCode();
            }
        }
        return "nicht abgebildet";
    }

    // ------------------------------------------------------------------ helpers

    /** Text plus colour for status columns; the text alone carries the meaning. */
    private static final class StatusRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, selected, focus, row, column);
            if (!selected) {
                c.setForeground(switch (String.valueOf(value)) {
                    case "Vollständig" -> Badge.Tone.OK.foreground;
                    case "Mit Verlust", "Warnung" -> Badge.Tone.WARN.foreground;
                    case "Nicht abgebildet", "Fehler" -> Badge.Tone.ERROR.foreground;
                    case "Verworfen", "Hinweis" -> Color.GRAY;
                    default -> table.getForeground();
                });
            }
            return c;
        }
    }

    /** Accepts a dropped XML file anywhere in the window. */
    private final class FileDropHandler extends TransferHandler {
        @Override
        public boolean canImport(TransferSupport support) {
            return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor) && !progress.isVisible();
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
                showError("Die Datei konnte nicht geöffnet werden.", e);
            }
            return false;
        }
    }
}
