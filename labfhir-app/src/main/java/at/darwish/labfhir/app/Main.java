package at.darwish.labfhir.app;

import at.darwish.labfhir.app.gui.MainWindow;
import at.darwish.labfhir.core.adapter.SourceFormatException;
import picocli.CommandLine;
import picocli.CommandLine.Command;

import java.awt.GraphicsEnvironment;

/**
 * Entry point. Without arguments the desktop interface starts (if a display is
 * available); with arguments the command line is used.
 */
@Command(name = "labfhir", mixinStandardHelpOptions = true, version = "labfhir 0.1.0",
        subcommands = {ConvertCommand.class, ConceptMapCommand.class},
        description = "Wandelt Laborbefunde in FHIR-Bundles nach dem HL7 Europe Laboratory Report IG um.")
public class Main implements Runnable {

    public static void main(String[] args) {
        if (args.length == 0 && !GraphicsEnvironment.isHeadless()) {
            MainWindow.launch();
            return;
        }
        int exitCode = commandLine().execute(args);
        System.exit(exitCode);
    }

    /** Command line with error handling: unreadable input ends with a message, not a stack trace. */
    static CommandLine commandLine() {
        return new CommandLine(new Main())
                .setExecutionExceptionHandler((ex, cmd, parsed) -> {
                    if (ex instanceof SourceFormatException) {
                        // invalid input is an expected case: report it without a stack trace
                        cmd.getErr().println("Befund nicht lesbar: " + ex.getMessage());
                        return 1;
                    }
                    throw ex;
                });
    }

    @Override
    public void run() {
        CommandLine.usage(this, System.out);
    }
}
