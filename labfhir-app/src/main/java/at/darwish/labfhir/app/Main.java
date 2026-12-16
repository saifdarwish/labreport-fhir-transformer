package at.darwish.labfhir.app;

import at.darwish.labfhir.app.gui.MainWindow;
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
        int exitCode = new CommandLine(new Main()).execute(args);
        System.exit(exitCode);
    }

    @Override
    public void run() {
        CommandLine.usage(this, System.out);
    }
}
