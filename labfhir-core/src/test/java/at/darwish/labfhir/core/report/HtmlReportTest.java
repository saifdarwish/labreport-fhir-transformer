package at.darwish.labfhir.core.report;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HtmlReportTest {

    @Test
    void escapesMarkup() {
        assertThat(HtmlReport.esc("< 5,0 & \"x\"")).isEqualTo("&lt; 5,0 &amp; &quot;x&quot;");
        assertThat(HtmlReport.esc(null)).isEmpty();
    }
}
