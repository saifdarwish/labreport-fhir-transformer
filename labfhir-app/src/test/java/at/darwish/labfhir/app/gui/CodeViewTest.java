package at.darwish.labfhir.app.gui;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CodeViewTest {

    @Test
    void coloursJsonKeysAndStrings() {
        CodeView v = new CodeView(CodeView.Language.JSON);
        String json = "{\n  \"status\": \"final\",\n  \"value\": 7.16,\n  \"esc\": \"a \\\"b\\\" c\"\n}";
        v.setContent(json);
        assertThat(v.text()).isEqualTo(json);
        assertThat(v.colourAt(json.indexOf("status"))).isEqualTo(CodeView.keyColour());
        assertThat(v.colourAt(json.indexOf("final"))).isEqualTo(CodeView.stringColour());
        // escaped quotes stay inside the string
        assertThat(v.colourAt(json.lastIndexOf(" c\"") + 1)).isEqualTo(CodeView.stringColour());
    }

    @Test
    @org.junit.jupiter.api.Timeout(20)
    void handlesVeryLongStringsWithoutStackOverflow() {
        String longText = "x".repeat(200_000);
        String json = "{ \"div\": \"" + longText + "\", \"n\": 1 }";
        CodeView v = new CodeView(CodeView.Language.JSON);
        v.setContent(json);
        assertThat(v.colourAt(json.indexOf("xxx"))).isEqualTo(CodeView.stringColour());

        String xml = "<a b=\"" + longText + "\"><!-- " + longText + " --><c>" + longText + "</c></a>";
        CodeView x = new CodeView(CodeView.Language.XML);
        x.setContent(xml);
        assertThat(x.colourAt(xml.indexOf("<c>") + 1)).isEqualTo(CodeView.tagColour());
    }

    @Test
    void coloursXmlTagsAndAttributes() {
        CodeView v = new CodeView(CodeView.Language.XML);
        String xml = "<?xml version=\"1.0\"?>\n<report_order id=\"1\">\n  <barcode>9</barcode>\n</report_order>";
        v.setContent(xml);
        assertThat(v.colourAt(xml.indexOf("report_order"))).isEqualTo(CodeView.tagColour());
        assertThat(v.colourAt(xml.indexOf("\"1\"") + 1)).isEqualTo(CodeView.stringColour());
    }
}
