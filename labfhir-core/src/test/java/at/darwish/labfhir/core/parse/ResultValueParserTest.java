package at.darwish.labfhir.core.parse;

import at.darwish.labfhir.core.model.AbsentReason;
import at.darwish.labfhir.core.model.ResultValue;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ResultValueParserTest {

    @Test
    void keepsReportedPrecision() {
        ResultValue v = ResultValueParser.parse("8.40", "8.4", "mmol/L", false, List.of());
        assertThat(v).isEqualTo(new ResultValue.Quantity(new BigDecimal("8.40"), "mmol/L", null));
    }

    @Test
    void prefersReportedTextOverNumericHint() {
        ResultValue v = ResultValueParser.parse("40", "40.4", "%", false, List.of());
        assertThat(((ResultValue.Quantity) v).value()).isEqualByComparingTo("40");
    }

    @Test
    void acceptsDecimalComma() {
        assertThat(ResultValueParser.parseDecimal("7,31")).contains(new BigDecimal("7.31"));
        assertThat(ResultValueParser.parseDecimal("+3")).contains(new BigDecimal("3"));
        assertThat(ResultValueParser.parseDecimal("abc")).isEmpty();
    }

    @Test
    void questionMarkWithRangeCommentBecomesComparator() {
        ResultValue v = ResultValueParser.parse("?", null, "mmHg", false,
                List.of("Wert unterhalb berichtbarem Bereich < 5,0"));
        assertThat(v).isEqualTo(new ResultValue.Quantity(new BigDecimal("5.0"), "mmHg", "<"));
    }

    @Test
    void deviceErrorWinsOverRangeComment() {
        ResultValue v = ResultValueParser.parse("?", null, "g/dL", false,
                List.of("OXI spectrum mismatch;Trübung zu hoch;Wert unterhalb berichtbarem Bereich < 0,00"));
        assertThat(v).isEqualTo(new ResultValue.Absent(AbsentReason.ERROR, "?"));
    }

    @Test
    void questionMarkWithoutCommentIsUnknown() {
        ResultValue v = ResultValueParser.parse("?", null, "mg/dL", false, List.of());
        assertThat(v).isEqualTo(new ResultValue.Absent(AbsentReason.UNKNOWN, "?"));
    }

    @Test
    void placeholdersAreMappedToAbsentReasons() {
        assertThat(ResultValueParser.parse(".....", null, "%", false, List.of()))
                .isEqualTo(new ResultValue.Absent(AbsentReason.ERROR, "....."));
        assertThat(ResultValueParser.parse("Messung fehlerhaft", null, "%", false, List.of()))
                .isEqualTo(new ResultValue.Absent(AbsentReason.ERROR, "Messung fehlerhaft"));
        assertThat(ResultValueParser.parse("Messung angehalten", null, null, false, List.of()))
                .isEqualTo(new ResultValue.Absent(AbsentReason.NOT_PERFORMED, "Messung angehalten"));
        assertThat(ResultValueParser.parse("nicht bestimmbar", null, null, false, List.of()))
                .isEqualTo(new ResultValue.Absent(AbsentReason.UNKNOWN, "nicht bestimmbar"));
        assertThat(ResultValueParser.parse("...", null, null, true, List.of()))
                .isEqualTo(new ResultValue.Absent(AbsentReason.EMPTY, "..."));
    }

    @Test
    void textualResultStaysText() {
        assertThat(ResultValueParser.parse("positiv", null, null, true, List.of()))
                .isEqualTo(new ResultValue.Text("positiv"));
    }
}
