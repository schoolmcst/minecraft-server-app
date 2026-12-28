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
    private static final Font REGULAR = font("regular.ttf"), MEDIUM = font("medium.ttf");
    static final BufferedImage ICON = image("icon.png"), WORDMARK = image("wordmark.png");
    private static final BufferedImage BUBBLE = image("bubble.png"), SOFT = image("bubble_soft.png");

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

    /** Lays a pane of frosted glass over the whole of a component: the landscape behind it, out of focus, with light on top. */
    static void pane(Graphics g, JComponent c, int r) { pane(g, c, 0, 0, c.getWidth(), c.getHeight(), r); }

    static void pane(Graphics g0, JComponent c, int x, int y, int w, int h, int r) {
        Air air = (Air) SwingUtilities.getAncestorOfClass(Air.class, c);
        Graphics2D g = smooth(g0);
        g.translate(x, y);
        if (air != null) {
            Point p = SwingUtilities.convertPoint(c, x, y, air);
            Graphics2D b = (Graphics2D) g.create();
            b.clip(round(0.5, 0.5, w - 1, h - 1, r));
            b.translate(-p.x, -p.y);
            air.soft(b);
            air.bubbles(b, SOFT, 1.5f, new Rectangle(p.x, p.y, w, h));
            b.dispose();
            Color t = air.tint();
            g.setColor(new Color(t.getRed(), t.getGreen(), t.getBlue(), 118));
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

    /** The landscape behind everything, the same as in the game: in the light of your own time of day, with bubbles drifting up. */
    static class Air extends JPanel {
        private static final String[] LIGHTS = {"night", "dawn", "day", "dusk"};
        private static final Color[] GLASS = {new Color(0x0A1C44), new Color(0x35345E), new Color(0x11386E), new Color(0x3C2356)};
        /** Pairs of hours; in between, the light turns into dawn, day, dusk and night. */
        private static final float[] TURNS = {4.4f, 5.8f, 7f, 8.6f, 16.4f, 18f, 19.4f, 20.8f};
        private final BufferedImage[] sharp = new BufferedImage[4], soft = new BufferedImage[4];
        private final float[][] b = new float[14][];
        private final long start = System.nanoTime();
        private BufferedImage back, blurred; // the landscape in the size of the window; it only changes slowly
        private long drawn;
        private int now, next;
        private float part;

        Air() {
            super(new BorderLayout());
            Random r = new Random(8);
            for (int i = 0; i < b.length; i++) b[i] = new float[]{r.nextFloat(), 8 + r.nextFloat() * r.nextFloat() * 40, r.nextFloat() * 1000, 0.6f + r.nextFloat() * 0.6f};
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

        Color tint() { return mix(GLASS[now], GLASS[next], part); }

        private void light() {
            float h = hour();
            now = next = 0;
            part = 0;
            for (int i = 0; i < 4; i++) {
                if (h >= TURNS[i * 2 + 1]) now = (i + 1) % 4;
                else if (h > TURNS[i * 2]) {
                    next = (i + 1) % 4;
                    part = (h - TURNS[i * 2]) / (TURNS[i * 2 + 1] - TURNS[i * 2]);
                }
            }
            if (part == 0) next = now;
        }

        private BufferedImage picture(BufferedImage[] of, int which, String end) {
            if (of[which] == null) of[which] = image("far_" + LIGHTS[which] + end + ".jpg");
            return of[which];
        }

        private void prepare(Graphics2D g) {
            double k = g.getDeviceConfiguration() == null ? 1 : g.getDeviceConfiguration().getDefaultTransform().getScaleX();
            int w = (int) Math.ceil(getWidth() * k), h = (int) Math.ceil(getHeight() * k);
            if (w < 1 || h < 1 || back != null && back.getWidth() == w && back.getHeight() == h && System.nanoTime() - drawn < 60_000_000_000L) return;
            drawn = System.nanoTime();
            light();
            back = fill(w, h, sharp, "");
            blurred = fill(w, h, soft, "_soft");
        }

        /** The picture for this hour, large enough to cover everything. */
        private BufferedImage fill(int w, int h, BufferedImage[] of, String end) {
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = smooth(out.createGraphics());
            for (int i = 0; i < (part > 0 ? 2 : 1); i++) {
                BufferedImage p = picture(of, i == 0 ? now : next, end);
                double s = Math.max(w / (double) p.getWidth(), h / (double) p.getHeight());
                if (i == 1) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, part));
                g.drawImage(p, new AffineTransform(s, 0, 0, s, 0, (h - p.getHeight() * s) / 2), null); // from the left, so that the tree in the bubble is next to the card
            }
            g.dispose();
            return out;
        }

        void soft(Graphics2D g) {
            prepare(g);
            g.drawImage(blurred, 0, 0, getWidth(), getHeight(), null);
        }

        void bubbles(Graphics2D g, BufferedImage picture, float grow, Rectangle where) {
            float s = (System.nanoTime() - start) / 1e9f;
            for (float[] x : b) {
                float size = x[1], span = getHeight() + size * 2, cy = getHeight() + size - ((s * (9 + size * 0.34f) * x[3] + x[2] * 9) % span) + size / 2;
                float cx = x[0] * getWidth() + (float) Math.sin(s * 0.4 + x[2]) * 10 + size / 2;
                size *= grow;
                Rectangle2D r = new Rectangle2D.Float(cx - size / 2, cy - size / 2, size, size);
                if (where != null && !r.intersects(where)) continue;
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));
                g.drawImage(picture, new AffineTransform(size / picture.getWidth(), 0, 0, size / picture.getHeight(), r.getX(), r.getY()), null);
            }
            g.setComposite(AlphaComposite.SrcOver);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            prepare(g);
            g.drawImage(back, 0, 0, getWidth(), getHeight(), null);
            bubbles(g, BUBBLE, 1f, null);
            g.dispose();
        }
    }
}
