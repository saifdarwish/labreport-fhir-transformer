package at.darwish.labfhir.core.validation;

import java.util.List;

/**
 * Outcome of validating one resource with the HL7 FHIR Validator.
 *
 * @param issues all issues reported by the validator
 */
public record ValidationResult(List<Issue> issues) {

    /**
     * One validator message.
     *
     * @param severity fatal, error, warning or information
     * @param location FHIRPath expression of the affected element, may be empty
     * @param message  the message text
     */
    public record Issue(String severity, String location, String message) {
    }

    public ValidationResult {
        issues = List.copyOf(issues);
    }

    public long count(String severity) {
        return issues.stream().filter(i -> i.severity().equalsIgnoreCase(severity)).count();
    }

    /** Errors including fatal issues. */
    public long errors() {
        return count("error") + count("fatal");
    }

    public long warnings() {
        return count("warning");
    }

    public boolean isValid() {
        return errors() == 0;
    }
}
