package at.darwish.labfhir.core.parse;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class SourceTimesTest {

    @Test
    void parsesCompactTimestampInWinterTime() {
        OffsetDateTime t = SourceTimes.compact("2026110408582300");
        assertThat(t).isEqualTo(OffsetDateTime.of(2026, 11, 4, 8, 58, 23, 0, ZoneOffset.ofHours(1)));
    }

    @Test
    void appliesSummerTimeOffset() {
        OffsetDateTime t = SourceTimes.compact("20260701120000");
        assertThat(t.getOffset()).isEqualTo(ZoneOffset.ofHours(2));
    }

    @Test
    void combinesDateWithPaddedTime() {
        OffsetDateTime t = SourceTimes.dateAndTime("20261104", "0000000008560000");
        assertThat(t.toLocalTime().toString()).isEqualTo("08:56");
    }

    @Test
    void combinesDateWithShortTime() {
        OffsetDateTime t = SourceTimes.dateAndTime("20261110", "130424");
        assertThat(t.toLocalTime().toString()).isEqualTo("13:04:24");
    }

    @Test
    void invalidInputGivesNull() {
        assertThat(SourceTimes.compact("")).isNull();
        assertThat(SourceTimes.compact("abc")).isNull();
        assertThat(SourceTimes.date("2026-11-04")).isNull();
    }
}
