package at.darwish.labfhir.app.gui;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * Small rounded status label. The meaning is always carried by the text; the colour only
 * supports it.
 */
final class Badge extends JLabel {

    enum Tone {
        NEUTRAL(new Color(0xEDEFF2), new Color(0x3C4043)),
        OK(new Color(0xE6F4EA), new Color(0x1B6E2E)),
        WARN(new Color(0xFEF3E0), new Color(0x8A5300)),
        ERROR(new Color(0xFCE8E6), new Color(0xA50E0E)),
        BUSY(new Color(0xE8F0FE), new Color(0x1A57B5));

        final Color background;
        final Color foreground;

        Tone(Color background, Color foreground) {
            this.background = background;
            this.foreground = foreground;
        }
    }

    private Tone tone = Tone.NEUTRAL;

    Badge() {
        setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
        setOpaque(false);
    }

    void show(String text, Tone tone) {
        this.tone = tone;
        setText(text);
        setForeground(tone.foreground);
        setVisible(true);
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(tone.background);
        g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
        g2.dispose();
        super.paintComponent(g);
    }
}
