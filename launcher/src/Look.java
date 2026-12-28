// Colors, lettering and the few controls of the launcher, drawn to match OXYGEN's menus in the game.

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalTime;
import java.util.Random;
import javax.imageio.ImageIO;
import javax.swing.*;

final class Look {
    private Look() { }

    static final Color INK = new Color(0x0A1620), GLASS = new Color(0x0E1C28), GLASS_UP = new Color(0x193042), WELL = new Color(0x08131C),
            TEXT = new Color(0xF3F8FB), MUTED = new Color(0xA3B9C6), LINE = new Color(212, 233, 244, 48), CORAL = new Color(0xFF6257),
            SKY = new Color(0x7CC8FF), MINT = new Color(0x7FE0B0), SUN = new Color(0xFFD166);
    static final Font HEAVY = font("archivoblack.ttf"), BODY = font("firasans.ttf");
    static final BufferedImage ICON = icon();

    private static Font font(String n) {
        try (InputStream in = Look.class.getResourceAsStream("/" + n)) {
            return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (Exception e) {
            return new Font(Font.SANS_SERIF, Font.BOLD, 12);
        }
    }

    private static BufferedImage icon() {
        try (InputStream in = Look.class.getResourceAsStream("/icon.png")) {
            return ImageIO.read(in);
        } catch (IOException | IllegalArgumentException e) {
            return new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        }
    }

    static Font heavy(float s) { return HEAVY.deriveFont(s); }

    static Font body(float s) { return BODY.deriveFont(s); }

    static Graphics2D smooth(Graphics g) {
        Graphics2D d = (Graphics2D) g.create();
        d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        return d;
    }

    /** A plate with small cut corners, like in the game. */
    static Shape plate(double x, double y, double w, double h) {
        double c = 3;
        Path2D p = new Path2D.Double();
        p.moveTo(x + c, y);
        p.lineTo(x + w - c, y);
        p.lineTo(x + w - c, y + c);
        p.lineTo(x + w, y + c);
        p.lineTo(x + w, y + h - c);
        p.lineTo(x + w - c, y + h - c);
        p.lineTo(x + w - c, y + h);
        p.lineTo(x + c, y + h);
        p.lineTo(x + c, y + h - c);
        p.lineTo(x, y + h - c);
        p.lineTo(x, y + c);
        p.lineTo(x + c, y + c);
        p.closePath();
        return p;
    }

    static Color mix(Color a, Color b, float t) {
        t = Math.clamp(t, 0f, 1f);
        return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t), Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t), Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    // ------------------------------------------------------------------ controls

    static class Btn extends JButton {
        private final boolean main;

        Btn(String text, boolean main, Runnable act) {
            super(text);
            this.main = main;
            setFont(heavy(main ? 19f : 12.5f));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(0, 0, 0, 0));
            setBorder(BorderFactory.createEmptyBorder(main ? 14 : 8, main ? 34 : 15, main ? 14 : 8, main ? 34 : 15));
            addActionListener(e -> act.run());
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            boolean hot = isEnabled() && (getModel().isRollover() || isFocusOwner());
            Color fill = main ? (hot ? mix(CORAL, Color.WHITE, 0.3f) : CORAL) : hot ? GLASS_UP : GLASS;
            if (!isEnabled()) fill = main ? mix(CORAL, GLASS, 0.65f) : GLASS;
            g.setColor(fill);
            g.fill(plate(1, 1, getWidth() - 2, getHeight() - 2));
            if (!main || isFocusOwner()) {
                g.setColor(isFocusOwner() ? TEXT : LINE);
                g.draw(plate(1, 1, getWidth() - 3, getHeight() - 3));
            }
            g.setFont(getFont());
            g.setColor(main ? INK : isEnabled() ? TEXT : MUTED);
            FontMetrics m = g.getFontMetrics();
            g.drawString(getText(), (getWidth() - m.stringWidth(getText())) / 2f, (getHeight() - m.getHeight()) / 2f + m.getAscent());
            g.dispose();
        }
    }

    static class Switch extends JToggleButton {
        Switch(String text, boolean on, java.util.function.Consumer<Boolean> change) {
            super(text, on);
            setFont(body(14f));
            setForeground(TEXT);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(e -> change.accept(isSelected()));
        }

        @Override
        public Dimension getPreferredSize() { return new Dimension(getFontMetrics(getFont()).stringWidth(getText()) + 58, 30); }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int y = (getHeight() - 18) / 2;
            boolean on = isSelected() && isEnabled();
            g.setColor(on ? CORAL : new Color(0x34495A));
            g.fill(plate(1, y, 36, 18));
            g.setColor(on ? Color.WHITE : isEnabled() ? new Color(0xB9CBD6) : new Color(0x6E8492));
            g.fill(plate(on ? 20 : 3, y + 2, 15, 14));
            if (isFocusOwner()) {
                g.setColor(TEXT);
                g.draw(plate(0, y - 1, 38, 20));
            }
            g.setFont(getFont());
            g.setColor(getForeground());
            FontMetrics m = g.getFontMetrics();
            g.drawString(getText(), 46, (getHeight() - m.getHeight()) / 2f + m.getAscent());
            g.dispose();
        }
    }

    /** The sky behind everything: the colors of your own time of day, with bubbles drifting up. */
    static class Air extends JPanel {
        private static final Object[][] HOURS = {
                {0f, 0x050914, 0x0B1730, 0x183153}, {4.5f, 0x081024, 0x15254A, 0x33507A}, {6f, 0x1D2C55, 0x7B5D87, 0xF0A27C}, {8f, 0x3C7FB8, 0x86BFDD, 0xF1DDBB},
                {12f, 0x2C78BA, 0x69B3DC, 0xCBEAF1}, {16.5f, 0x2F70AE, 0x7DB4D2, 0xF3DDAF}, {18.5f, 0x25295A, 0x99506F, 0xF58E5E}, {20.5f, 0x0B122B, 0x252C58, 0x5D4A75}, {24f, 0x050914, 0x0B1730, 0x183153}};
        private final float[][] b = new float[20][];
        private final long start = System.nanoTime();

        Air() {
            super(null);
            Random r = new Random(8);
            for (int i = 0; i < b.length; i++) b[i] = new float[]{r.nextFloat(), 8 + r.nextFloat() * r.nextFloat() * 60, r.nextFloat() * 1000, 0.6f + r.nextFloat() * 0.6f};
            new Timer(40, e -> { if (isShowing()) repaint(); }).start();
        }

        static float hour() {
            String t = System.getProperty("oxygen.hour");
            if (t != null) return Float.parseFloat(t);
            LocalTime n = LocalTime.now();
            return n.getHour() + n.getMinute() / 60f;
        }

        static boolean bright() { return hour() > 6.4f && hour() < 18f; }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            float h = hour();
            int i = 0;
            while (i < HOURS.length - 2 && (float) HOURS[i + 1][0] <= h) i++;
            float t = (h - (float) HOURS[i][0]) / ((float) HOURS[i + 1][0] - (float) HOURS[i][0]);
            Color[] c = new Color[3];
            for (int k = 0; k < 3; k++) c[k] = mix(new Color((int) HOURS[i][k + 1]), new Color((int) HOURS[i + 1][k + 1]), t);
            g.setPaint(new LinearGradientPaint(0, 0, 0, getHeight(), new float[]{0, 0.62f, 1}, c));
            g.fillRect(0, 0, getWidth(), getHeight());
            float s = (System.nanoTime() - start) / 1e9f;
            for (float[] x : b) {
                float size = x[1], span = getHeight() + size * 2, y = getHeight() + size - ((s * (10 + size * 0.5f) * x[3] + x[2] * 9) % span);
                float px = x[0] * getWidth() + (float) Math.sin(s * 0.5 + x[2]) * 10;
                g.setColor(new Color(255, 255, 255, 18));
                g.fill(new Ellipse2D.Float(px, y, size, size));
                g.setColor(new Color(255, 255, 255, 105));
                g.setStroke(new BasicStroke(Math.max(1f, size * 0.045f)));
                g.draw(new Ellipse2D.Float(px, y, size, size));
                g.draw(new Arc2D.Float(px + size * .22f, y + size * .22f, size * .56f, size * .56f, 100, 70, Arc2D.OPEN));
            }
            g.dispose();
        }
    }
}
