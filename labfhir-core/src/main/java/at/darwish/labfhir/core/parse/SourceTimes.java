package at.darwish.labfhir.core.parse;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Parses the timestamp formats of the supported sources.
 *
 * <p>The sources deliver local time without an offset. FHIR requires an offset for
 * timestamps with a time of day, so the local time zone of the laboratory is assumed.
 * This assumption is part of the evaluated information loss.</p>
 */
public final class SourceTimes {

    /** Time zone assumed for all source timestamps. */
    public static final ZoneId ASSUMED_ZONE = ZoneId.of("Europe/Vienna");

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private SourceTimes() {
    }

    /**
     * Parses {@code yyyyMMdd}.
     *
     * @return the date or {@code null} if the input is blank or invalid
     */
    public static LocalDate date(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.strip(), DATE);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * Parses a compact timestamp of the form {@code yyyyMMddHHmm[ss[ff]]}; any further
     * digits (fractions of a second) are ignored.
     *
     * @return the timestamp in the assumed zone or {@code null} if blank or invalid
     */
    public static OffsetDateTime compact(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.strip();
        if (!s.matches("\\d{12,}")) {
            return null;
        }
        try {
            LocalDate d = LocalDate.parse(s.substring(0, 8), DATE);
            int hour = Integer.parseInt(s.substring(8, 10));
            int minute = Integer.parseInt(s.substring(10, 12));
            int second = s.length() >= 14 ? Integer.parseInt(s.substring(12, 14)) : 0;
            return atZone(LocalDateTime.of(d, LocalTime.of(hour, minute, second)));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Combines a date ({@code yyyyMMdd}) with a time given as {@code HHmmss} or as a
     * zero-padded compact time such as {@code 0000000008560000} (HHmmssff at the end).
     *
     * @return the timestamp in the assumed zone, or {@code null} if the date is missing
     */
    public static OffsetDateTime dateAndTime(String rawDate, String rawTime) {
        LocalDate d = date(rawDate);
        if (d == null) {
            return null;
        }
        LocalTime t = LocalTime.MIDNIGHT;
        if (rawTime != null && rawTime.strip().matches("\\d{4,}")) {
            String digits = rawTime.strip();
            if (digits.length() > 6) {
                // compact form: the last eight digits are HHmmssff
                digits = digits.substring(digits.length() - 8, digits.length() - 2);
            }
            digits = (digits + "000000").substring(0, 6);
            try {
                t = LocalTime.of(Integer.parseInt(digits.substring(0, 2)),
                        Integer.parseInt(digits.substring(2, 4)),
                        Integer.parseInt(digits.substring(4, 6)));
            } catch (RuntimeException e) {
                t = LocalTime.MIDNIGHT;
            }
        }
        return atZone(LocalDateTime.of(d, t));
    }

    private static OffsetDateTime atZone(LocalDateTime local) {
        return local.atZone(ASSUMED_ZONE).toOffsetDateTime();
    }
}
