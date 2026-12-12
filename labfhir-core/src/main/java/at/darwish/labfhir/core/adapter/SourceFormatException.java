package at.darwish.labfhir.core.adapter;

/**
 * Signals that an input document does not match the expected source format.
 */
public class SourceFormatException extends Exception {

    public SourceFormatException(String message) {
        super(message);
    }

    public SourceFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
