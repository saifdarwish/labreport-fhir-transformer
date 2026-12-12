package at.darwish.labfhir.app.gui;

import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultStyledDocument;
import javax.swing.text.Element;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Read-only view for JSON or XML with simple syntax colouring and line numbers.
 */
final class CodeView extends JScrollPane {

    enum Language { JSON, XML }

    private static final Color KEY = new Color(0x0B5394);
    private static final Color STRING = new Color(0x1B6E2E);
    private static final Color NUMBER = new Color(0x8A5300);
    private static final Color TAG = new Color(0x0B5394);
    private static final Color ATTRIBUTE = new Color(0x7B3FA0);
    private static final Color COMMENT = new Color(0x80868B);

    // possessive quantifiers: no backtracking, so long strings (e.g. narratives) cannot overflow the stack
    private static final Pattern JSON_TOKENS = Pattern.compile(
            "(\"[^\"\\\\]*+(?:\\\\.[^\"\\\\]*+)*+\")(\\s*:)?|(-?\\b\\d++(?:\\.\\d++)?(?:[eE][+-]?\\d++)?\\b)|\\b(true|false|null)\\b");
    private static final Pattern XML_TOKENS = Pattern.compile(
            "(<!--.*?-->)|(<\\?.*?\\?>)|(</?[\\w:.-]++)|(?<=\\s)([\\w:.-]++)(=)(\"[^\"]*+\")|(/?>)", Pattern.DOTALL);

    private final Language language;
    private final JTextPane text = new JTextPane() {
        @Override
        public boolean getScrollableTracksViewportWidth() {
            // no line wrapping: long lines scroll horizontally
            return getParent() == null || getUI().getPreferredSize(this).width <= getParent().getWidth();
        }
    };

    CodeView(Language language) {
        this.language = language;
        text.setEditable(false);
        text.setFont(codeFont());
        text.setMargin(new java.awt.Insets(4, 6, 4, 6));
        setViewportView(text);
        setRowHeaderView(new LineNumbers());
        getVerticalScrollBar().setUnitIncrement(16);
    }

    /** Plain text currently shown. */
    String text() {
        try {
            return text.getDocument().getText(0, text.getDocument().getLength());
        } catch (BadLocationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Foreground colour at a position, for tests. */
    Color colourAt(int offset) {
        var doc = (DefaultStyledDocument) text.getDocument();
        return StyleConstants.getForeground(doc.getCharacterElement(offset).getAttributes());
    }

    static Color keyColour() {
        return KEY;
    }

    static Color stringColour() {
        return STRING;
    }

    static Color tagColour() {
        return TAG;
    }

    /** First installed fixed-width font of a common list, otherwise the logical monospaced font. */
    private static Font codeFont() {
        java.util.Set<String> installed = java.util.Set.of(java.awt.GraphicsEnvironment
                .getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for (String name : new String[]{"Cascadia Mono", "Consolas", "JetBrains Mono", "Menlo", "DejaVu Sans Mono"}) {
            if (installed.contains(name)) {
                return new Font(name, Font.PLAIN, 13);
            }
        }
        return new Font(Font.MONOSPACED, Font.PLAIN, 13);
    }

    void setContent(String content) {
        DefaultStyledDocument doc = new DefaultStyledDocument();
        try {
            doc.insertString(0, content, plain());
        } catch (BadLocationException e) {
            throw new IllegalStateException(e);
        }
        if (language == Language.JSON) {
            colourJson(doc, content);
        } else {
            colourXml(doc, content);
        }
        text.setDocument(doc);
        text.setCaretPosition(0);
        getRowHeader().getView().revalidate();
        getRowHeader().getView().repaint();
    }

    private static void colourJson(DefaultStyledDocument doc, String s) {
        Matcher m = JSON_TOKENS.matcher(s);
        while (m.find()) {
            if (m.group(1) != null) {
                colour(doc, m.start(1), m.end(1), m.group(2) != null ? KEY : STRING, m.group(2) != null);
            } else if (m.group(3) != null) {
                colour(doc, m.start(3), m.end(3), NUMBER, false);
            } else if (m.group(4) != null) {
                colour(doc, m.start(4), m.end(4), NUMBER, false);
            }
        }
    }

    private static void colourXml(DefaultStyledDocument doc, String s) {
        Matcher m = XML_TOKENS.matcher(s);
        while (m.find()) {
            if (m.group(1) != null || m.group(2) != null) {
                int g = m.group(1) != null ? 1 : 2;
                colour(doc, m.start(g), m.end(g), COMMENT, false);
            } else if (m.group(3) != null) {
                colour(doc, m.start(3), m.end(3), TAG, true);
            } else if (m.group(4) != null) {
                colour(doc, m.start(4), m.end(4), ATTRIBUTE, false);
                colour(doc, m.start(6), m.end(6), STRING, false);
            } else if (m.group(7) != null) {
                colour(doc, m.start(7), m.end(7), TAG, true);
            }
        }
    }

    private static void colour(DefaultStyledDocument doc, int start, int end, Color c, boolean bold) {
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setForeground(a, c);
        StyleConstants.setBold(a, bold);
        doc.setCharacterAttributes(start, end - start, a, false);
    }

    private static SimpleAttributeSet plain() {
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setForeground(a, new Color(0x202124));
        return a;
    }

    /** Line numbers aligned with the lines of the text pane. */
    private final class LineNumbers extends JComponent {

        LineNumbers() {
            setFont(text.getFont());
            setForeground(COMMENT);
            setBackground(new Color(0xF5F6F7));
            setOpaque(true);
        }

        @Override
        public Dimension getPreferredSize() {
            int lines = text.getDocument().getDefaultRootElement().getElementCount();
            int digits = Math.max(3, String.valueOf(lines).length());
            FontMetrics fm = getFontMetrics(getFont());
            return new Dimension(fm.charWidth('0') * digits + 16, text.getPreferredSize().height);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Rectangle clip = g.getClipBounds();
            g.setColor(getBackground());
            g.fillRect(clip.x, clip.y, clip.width, clip.height);
            g.setColor(getForeground());
            FontMetrics fm = g.getFontMetrics();
            Element root = text.getDocument().getDefaultRootElement();
            int first = root.getElementIndex(text.viewToModel2D(new java.awt.Point(0, clip.y)));
            int last = root.getElementIndex(text.viewToModel2D(new java.awt.Point(0, clip.y + clip.height)));
            for (int i = first; i <= last; i++) {
                try {
                    Rectangle2D r = text.modelToView2D(root.getElement(i).getStartOffset());
                    if (r == null) {
                        continue;
                    }
                    String n = String.valueOf(i + 1);
                    int y = (int) (r.getY() + r.getHeight()) - fm.getDescent();
                    g.drawString(n, getWidth() - 8 - fm.stringWidth(n), y);
                } catch (BadLocationException ignored) {
                    // line vanished while painting
                }
            }
        }
    }
}
