package at.darwish.labfhir.core.model;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Value of a result. Exactly one of the permitted variants applies.
 */
public sealed interface ResultValue {

    /**
     * Numeric value with unit.
     *
     * @param value      the value; its scale reflects the precision reported by the source
     * @param unit       unit as given by the source, may be {@code null} (e.g. pH)
     * @param comparator one of {@code <}, {@code <=}, {@code >=}, {@code >}, or {@code null}
     */
    record Quantity(BigDecimal value, String unit, String comparator) implements ResultValue {
        public Quantity {
            Objects.requireNonNull(value, "value");
        }
    }

    /**
     * Textual result.
     *
     * @param text the text as reported
     */
    record Text(String text) implements ResultValue {
        public Text {
            Objects.requireNonNull(text, "text");
        }
    }

    /**
     * No value is available.
     *
     * @param reason  why no value is available
     * @param rawText what the source contained instead of a value, may be {@code null}
     */
    record Absent(AbsentReason reason, String rawText) implements ResultValue {
        public Absent {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
