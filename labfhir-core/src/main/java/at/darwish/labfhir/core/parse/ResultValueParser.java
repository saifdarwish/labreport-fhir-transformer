package at.darwish.labfhir.core.parse;

import at.darwish.labfhir.core.model.AbsentReason;
import at.darwish.labfhir.core.model.ResultValue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the reported text of a result into a {@link ResultValue}.
 *
 * <p>The laboratory systems write fixed placeholders instead of a value when a
 * measurement failed or was out of range. These conventions are the same in both
 * supported sources and are therefore handled here:</p>
 * <ul>
 *   <li>{@code ?} without explanation: no value, reason not specified</li>
 *   <li>{@code ?} together with a comment "... berichtbarem Bereich &lt; x": below the
 *       reportable range, represented as a quantity with comparator {@code <}</li>
 *   <li>{@code .....}, "Messung fehlerhaft": measurement error</li>
 *   <li>"Messung angehalten": measurement not completed</li>
 *   <li>"nicht bestimmbar": value could not be determined</li>
 *   <li>{@code ...} on a text result: empty placeholder</li>
 * </ul>
 * <p>If a device error and a range message occur together, the error wins.</p>
 */
public final class ResultValueParser {

    private static final Pattern REPORTABLE_RANGE = Pattern.compile(
            "(unterhalb|oberhalb) berichtbarem (?:Mess)?bereich\\s*([<>]=?)\\s*([-+]?\\d+(?:[.,]\\d+)?)",
            Pattern.CASE_INSENSITIVE);

    private static final List<String> DEVICE_ERROR_HINTS = List.of(
            "spectrum mismatch", "trübung", "truebung", "fehler");

    private ResultValueParser() {
    }

    /**
     * Parses a reported value.
     *
     * @param reportedText the value as printed on the report, may be {@code null}
     * @param numericHint  a separately delivered numeric value, may be {@code null}
     * @param unit         the unit as given by the source, may be {@code null}
     * @param textual      {@code true} if the source declares the result as text
     * @param comments     comments attached to the result
     */
    public static ResultValue parse(String reportedText, String numericHint, String unit,
                                    boolean textual, List<String> comments) {
        String text = reportedText == null ? "" : reportedText.strip();
        String lower = text.toLowerCase(Locale.ROOT);

        if (text.isEmpty() && (numericHint == null || numericHint.isBlank())) {
            return new ResultValue.Absent(AbsentReason.EMPTY, null);
        }
        if (text.matches("\\.{3}")) {
            return new ResultValue.Absent(AbsentReason.EMPTY, text);
        }
        if (text.matches("\\.{4,}") || lower.equals("messung fehlerhaft")) {
            return new ResultValue.Absent(AbsentReason.ERROR, text);
        }
        if (lower.equals("messung angehalten")) {
            return new ResultValue.Absent(AbsentReason.NOT_PERFORMED, text);
        }
        if (lower.equals("nicht bestimmbar")) {
            return new ResultValue.Absent(AbsentReason.UNKNOWN, text);
        }
        if (text.equals("?")) {
            if (hasDeviceError(comments)) {
                return new ResultValue.Absent(AbsentReason.ERROR, text);
            }
            return reportableRangeLimit(comments, unit)
                    .<ResultValue>map(q -> q)
                    .orElse(new ResultValue.Absent(AbsentReason.UNKNOWN, text));
        }
        if (textual) {
            return new ResultValue.Text(text);
        }

        Optional<BigDecimal> reported = parseDecimal(text);
        if (reported.isPresent()) {
            return new ResultValue.Quantity(reported.get(), blankToNull(unit), null);
        }
        Optional<BigDecimal> hint = parseDecimal(numericHint);
        if (hint.isPresent()) {
            return new ResultValue.Quantity(hint.get(), blankToNull(unit), null);
        }
        return new ResultValue.Text(text);
    }

    /**
     * Parses a decimal in either notation ({@code 7.31} or {@code 7,31}), keeping its scale.
     */
    public static Optional<BigDecimal> parseDecimal(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String s = raw.strip().replace(',', '.');
        if (s.startsWith("+")) {
            s = s.substring(1);
        }
        if (!s.matches("-?\\d+(\\.\\d+)?")) {
            return Optional.empty();
        }
        return Optional.of(new BigDecimal(s));
    }

    private static boolean hasDeviceError(List<String> comments) {
        for (String c : comments) {
            String lc = c.toLowerCase(Locale.ROOT);
            for (String hint : DEVICE_ERROR_HINTS) {
                if (lc.contains(hint)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Optional<ResultValue.Quantity> reportableRangeLimit(List<String> comments, String unit) {
        for (String c : comments) {
            Matcher m = REPORTABLE_RANGE.matcher(c);
            if (m.find()) {
                Optional<BigDecimal> limit = parseDecimal(m.group(3));
                if (limit.isPresent()) {
                    return Optional.of(new ResultValue.Quantity(limit.get(), blankToNull(unit), m.group(2)));
                }
            }
        }
        return Optional.empty();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
