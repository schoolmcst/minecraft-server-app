// Colors, lettering and the few controls of the launcher, drawn to match OXYGEN's glass menus in the game.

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

    static final Color INK = new Color(0x0B2743), TEXT = Color.WHITE, MUTED = white(190), CORAL = new Color(0xFF6A5E), WARN = new Color(0xFFC2BC);
    private static final Font LIGHT = font("light.ttf"), REGULAR = font("regular.ttf"), MEDIUM = font("medium.ttf");
    static final BufferedImage ICON = image("icon.png"), WORDMARK = trimmed(image("wordmark.png"));
    private static final BufferedImage BUBBLE = image("bubble.png"), SOFT = image("bubble_soft.png"), GLOW = image("glow.png");

    static Color white(int a) { return new Color(255, 255, 255, a); }

    private static Font font(String n) {
        try (InputStream in = Look.class.getResourceAsStream("/" + n)) {
            return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (Exception e) {
            return new Font(Font.SANS_SERIF, Font.PLAIN, 12);
        }
    }

    private static BufferedImage image(String n) {
        try (InputStream in = Look.class.getResourceAsStream("/" + n)) {
            BufferedImage i = ImageIO.read(in), o = new BufferedImage(i.getWidth(), i.getHeight(), BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D g = o.createGraphics();
            g.drawImage(i, 0, 0, null);
            g.dispose();
            return o;
        } catch (IOException | IllegalArgumentException e) {
            return new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB_PRE);
        }
    }

    /** Without the empty space at the sides. */
    private static BufferedImage trimmed(BufferedImage i) {
        int a = i.getWidth(), b = 0;
        for (int x = 0; x < i.getWidth(); x++)
            for (int y = 0; y < i.getHeight(); y++)
                if (i.getRGB(x, y) >>> 24 > 20) {
                    a = Math.min(a, x);
                    b = Math.max(b, x);
                }
        return b <= a ? i : i.getSubimage(a, 0, b - a + 1, i.getHeight());
    }

    static Font light(float s) { return LIGHT.deriveFont(s); }

    static Font body(float s) { return REGULAR.deriveFont(s); }

    static Font heavy(float s) { return MEDIUM.deriveFont(s); }

    static Graphics2D smooth(Graphics g) {
        Graphics2D d = (Graphics2D) g.create();
        d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        d.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return d;
    }

    static Shape round(double x, double y, double w, double h, double r) { return new RoundRectangle2D.Double(x, y, w, h, r * 2, r * 2); }

    static Color mix(Color a, Color b, float t) {
        t = Math.clamp(t, 0f, 1f);
        return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t), Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t), Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    /** Lays a pane of frosted glass over the whole of a component: the sky behind it, out of focus, with light on top. */
    static void pane(Graphics g0, JComponent c, int r) {
        Air air = (Air) SwingUtilities.getAncestorOfClass(Air.class, c);
        int w = c.getWidth(), h = c.getHeight();
        Graphics2D g = smooth(g0);
        if (air != null) {
            Point p = SwingUtilities.convertPoint(c, 0, 0, air);
            Graphics2D b = (Graphics2D) g.create();
            b.clip(round(0.5, 0.5, w - 1, h - 1, r));
            b.translate(-p.x, -p.y);
            air.back(b);
            air.bubbles(b, SOFT, 1.5f, new Rectangle(p.x, p.y, w, h));
            b.dispose();
            Color t = air.tint();
            g.setColor(new Color(t.getRed(), t.getGreen(), t.getBlue(), 92));
            g.fill(round(0.5, 0.5, w - 1, h - 1, r));
        }
        g.setPaint(new LinearGradientPaint(0, 0, 0, h, new float[]{0, 0.12f, 0.5f, 1}, new Color[]{white(44), white(20), white(10), white(18)}));
        g.fill(round(0.5, 0.5, w - 1, h - 1, r));
        g.setPaint(new LinearGradientPaint(0, 0, 0, h, new float[]{0, Math.min(0.45f, r / (float) h), 1}, new Color[]{white(200), white(74), white(88)}));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(round(0.6, 0.6, w - 1.2, h - 1.2, r));
        g.dispose();
    }

    // ------------------------------------------------------------------ controls

    static class Btn extends JButton {
        private final boolean main;

        Btn(String text, boolean main, Runnable act) {
            super(text);
            this.main = main;
            setFont(heavy(main ? 18f : 13f));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(0, 0, 0, 0));
            setBorder(BorderFactory.createEmptyBorder(main ? 12 : 6, main ? 34 : 14, main ? 12 : 6, main ? 34 : 14));
            addActionListener(e -> act.run());
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            boolean hot = isEnabled() && getModel().isRollover();
            double r = getHeight() / 2.0;
            g.setColor(!isEnabled() ? white(main ? 70 : 18) : main ? white(hot ? 255 : 230) : white(hot ? 78 : 42));
            g.fill(round(1, 1, getWidth() - 2, getHeight() - 2, r - 1));
            if (isFocusOwner()) {
                g.setColor(main ? new Color(0x0B, 0x27, 0x43, 120) : white(220));
                g.draw(round(main ? 3 : 1, main ? 3 : 1, getWidth() - (main ? 6 : 2), getHeight() - (main ? 6 : 2), r));
            }
            g.setFont(getFont());
            g.setColor(main ? isEnabled() ? INK : white(170) : isEnabled() ? TEXT : white(95));
            FontMetrics m = g.getFontMetrics();
            g.drawString(getText(), (getWidth() - m.stringWidth(getText())) / 2f, middle(this, m));
            g.dispose();
        }
    }

    /** Where lettering has to stand so that its capitals are in the middle. */
    static float middle(JComponent c, FontMetrics m) { return c.getHeight() / 2f + m.getFont().getSize2D() * 0.35f; }

    static class Switch extends JToggleButton {
        Switch(String text, boolean on, java.util.function.Consumer<Boolean> change) {
            super(text, on);
            setFont(body(14f));
            setForeground(TEXT);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(e -> change.accept(isSelected()));
        }

        @Override
        public Dimension getPreferredSize() { return new Dimension(getFontMetrics(getFont()).stringWidth(getText()) + 56, 30); }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            double y = (getHeight() - 20) / 2.0;
            boolean on = isSelected() && isEnabled();
            g.setColor(on ? CORAL : white(isEnabled() ? 66 : 34));
            g.fill(round(1, y, 36, 20, 10));
            g.setColor(white(isEnabled() ? 255 : 110));
            g.fill(new Ellipse2D.Double(on ? 19.2 : 3.2, y + 2.2, 15.6, 15.6));
            if (isFocusOwner()) {
                g.setColor(white(220));
                g.draw(round(0.5, y - 0.5, 37, 21, 10.5));
            }
            g.setFont(getFont());
            g.setColor(getForeground());
            g.drawString(getText(), 46, middle(this, g.getFontMetrics()));
            g.dispose();
        }
    }

    /** The sky behind everything: the colors of your own time of day, with bubbles drifting up. */
    static class Air extends JPanel {
        /** hour, top, middle, bottom, light, strength of the light */
        private static final Object[][] HOURS = {
                {0f, 0x040817, 0x0C1938, 0x1D3864, 0xA9C8FF, 0.22f}, {4.5f, 0x070E26, 0x182A55, 0x39507F, 0xA9C8FF, 0.16f}, {6f, 0x1D2D62, 0x6C5586, 0xC97F72, 0xFFC08F, 0.44f},
                {8f, 0x21599E, 0x3F84BC, 0x5F98B8, 0xFFEBCB, 0.36f}, {12f, 0x1C58A4, 0x2C78BC, 0x4893C6, 0xFFFFFF, 0.32f}, {16.5f, 0x1F559C, 0x3C7DB4, 0x6697B0, 0xFFE6BE, 0.36f},
                {18.5f, 0x232757, 0x6E4274, 0xC2635A, 0xFFB888, 0.46f}, {20.5f, 0x0A1130, 0x232C5C, 0x4F4674, 0xB9C8FF, 0.18f}, {24f, 0x040817, 0x0C1938, 0x1D3864, 0xA9C8FF, 0.22f}};
        private final float[][] b = new float[20][];
        private final long start = System.nanoTime();
        private BufferedImage back; // sky and light only change slowly, so they are drawn once in a while
        private long drawn;
        private Color top = Color.BLUE;

        Air() {
            super(new BorderLayout());
            Random r = new Random(8);
            for (int i = 0; i < b.length; i++) b[i] = new float[]{r.nextFloat(), 12 + r.nextFloat() * r.nextFloat() * 92, r.nextFloat() * 1000, 0.6f + r.nextFloat() * 0.6f};
            new Timer(40, e -> {
                java.awt.Window w = SwingUtilities.getWindowAncestor(this);
                if (isShowing() && w != null && w.isActive()) repaint(); // it rests while another window is in front
            }).start();
        }

        static float hour() {
            String t = System.getProperty("oxygen.hour");
            if (t != null) return Float.parseFloat(t);
            LocalTime n = LocalTime.now();
            return n.getHour() + n.getMinute() / 60f;
        }

        Color tint() { return mix(top, Color.BLACK, 0.26f); }

        /** The sky without its bubbles. */
        void back(Graphics2D g) {
            double k = g.getDeviceConfiguration() == null ? 1 : g.getDeviceConfiguration().getDefaultTransform().getScaleX();
            int w = (int) Math.ceil(getWidth() * k), h = (int) Math.ceil(getHeight() * k);
            if (w < 1 || h < 1) return;
            if (back == null || back.getWidth() != w || back.getHeight() != h || System.nanoTime() - drawn > 60_000_000_000L) {
                back = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                drawn = System.nanoTime();
                Graphics2D d = smooth(back.createGraphics());
                sky(d, w, h);
                d.dispose();
            }
            g.drawImage(back, 0, 0, getWidth(), getHeight(), null);
        }

        private void sky(Graphics2D g, int w, int h) {
            float hour = hour();
            int i = 0;
            while (i < HOURS.length - 2 && (float) HOURS[i + 1][0] <= hour) i++;
            Object[] a = HOURS[i], z = HOURS[i + 1];
            float t = (hour - (float) a[0]) / ((float) z[0] - (float) a[0]);
            Color[] c = new Color[4];
            for (int k = 0; k < 4; k++) c[k] = mix(new Color((int) a[k + 1]), new Color((int) z[k + 1]), t);
            top = c[0];
            g.setPaint(new LinearGradientPaint(0, 0, 0, h, new float[]{0, 0.56f, 1}, new Color[]{c[0], c[1], c[2]}));
            g.fillRect(0, 0, w, h);
            float strong = (float) a[5] + ((float) z[5] - (float) a[5]) * t, day = Math.clamp(Math.min(hour - 4.8f, 20.2f - hour) / 1.2f, 0f, 1f), p = (hour - 5.5f) / 14f;
            glow(g, w, h, 0.10f + 0.80f * p, 0.94f - 1.10f * (float) Math.sin(Math.PI * Math.clamp(p, 0f, 1f)), 0.85f, c[3], strong * day);
            glow(g, w, h, 0.82f, 0.02f, 0.7f, c[3], strong * (1 - day));
            glow(g, w, h, 0.14f, 1.02f, 0.8f, mix(c[2], Color.WHITE, 0.45f), 0.20f);
        }

        private static void glow(Graphics2D g, int w, int h, float x, float y, float size, Color c, float a) {
            if (a < 0.01f) return;
            BufferedImage t = new BufferedImage(GLOW.getWidth(), GLOW.getHeight(), BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D d = t.createGraphics();
            d.drawImage(GLOW, 0, 0, null);
            d.setComposite(AlphaComposite.SrcIn);
            d.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(a * 255)));
            d.fillRect(0, 0, t.getWidth(), t.getHeight());
            d.dispose();
            int s = Math.round(w * size);
            g.drawImage(t, Math.round(x * w - s / 2f), Math.round(y * h - s / 2f), s, s, null);
        }

        void bubbles(Graphics2D g, BufferedImage picture, float grow, Rectangle where) {
            float s = (System.nanoTime() - start) / 1e9f;
            for (float[] x : b) {
                float size = x[1], span = getHeight() + size * 2, cy = getHeight() + size - ((s * (9 + size * 0.34f) * x[3] + x[2] * 9) % span) + size / 2;
                float cx = x[0] * getWidth() + (float) Math.sin(s * 0.4 + x[2]) * 10 + size / 2;
                size *= grow;
                Rectangle2D r = new Rectangle2D.Float(cx - size / 2, cy - size / 2, size, size);
                if (where != null && !r.intersects(where)) continue;
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, 0.5f + 0.5f * x[1] / 104f)));
                g.drawImage(picture, new AffineTransform(size / picture.getWidth(), 0, 0, size / picture.getHeight(), r.getX(), r.getY()), null);
            }
            g.setComposite(AlphaComposite.SrcOver);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            back(g);
            bubbles(g, BUBBLE, 1f, null);
            g.dispose();
        }
    }
}
