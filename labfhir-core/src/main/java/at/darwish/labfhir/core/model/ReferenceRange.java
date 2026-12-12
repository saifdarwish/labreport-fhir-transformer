package at.darwish.labfhir.core.model;

import java.math.BigDecimal;

/**
 * Reference range of a result.
 *
 * @param low           lower bound, may be {@code null}
 * @param high          upper bound, may be {@code null}
 * @param unit          unit of the bounds as given by the source, may be {@code null}
 * @param text          range as displayed in the source report, may be {@code null}
 * @param appliesToGender gender the range was selected for, {@code null} if not stated
 * @param ageFromYears  lower age limit in years the range applies to, may be {@code null}
 * @param ageToYears    upper age limit in years the range applies to, may be {@code null}
 */
public record ReferenceRange(BigDecimal low, BigDecimal high, String unit, String text,
                             Gender appliesToGender, Integer ageFromYears, Integer ageToYears) {

    public boolean isEmpty() {
        return low == null && high == null && (text == null || text.isBlank());
    }
}
