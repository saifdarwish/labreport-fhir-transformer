package at.darwish.labfhir.app;

import picocli.CommandLine;
import picocli.CommandLine.Command;

/**
 * Entry point. Without arguments the desktop interface will start; with arguments the
 * command line is used. Both are added in later steps.
 */
@Command(name = "labfhir", mixinStandardHelpOptions = true, version = "labfhir 0.1.0", subcommands = {ConvertCommand.class},
        description = "Transforms laboratory reports into HL7 Europe Laboratory Report FHIR bundles.")
public class Main implements Runnable {

    public static void main(String[] args) {
        int exitCode = new CommandLine(new Main()).execute(args);
        System.exit(exitCode);
    }

    @Override
    public void run() {
        CommandLine.usage(this, System.out);
    }
}
