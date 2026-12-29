// Colors, lettering and the few controls of the launcher. They match OXYGEN's menus in the game: dark slabs with stepped corners in
// front of a pixel landscape, white signs, and the colors of a sunrise for what matters. The pictures come from tools/art.py.

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Random;
import javax.imageio.ImageIO;
import javax.swing.*;

final class Look {
    private Look() { }

    static final Color TEXT = Color.WHITE, MUTED = white(190), WARN = new Color(0xFFB3A8), MINT = new Color(0x5CE08A);
    private static final Color NIGHT = new Color(0x0A0D1C), GOLD = new Color(0xFFC533), WOOD = new Color(0x1C0C12);
    /** Lettering for texts, for names, and for large words. The last two are made of squares, a tenth of their size each. */
    static final Font BODY = font("regular.ttf"), PIXEL = font("pixel.ttf"), CHUNKY = font("chunky.ttf");
    static final BufferedImage ICON = image("icon.png"), WORDMARK = image("wordmark.png");
    private static final BufferedImage SIGNS = image("signs.png"), GRADIENTS = image("gradients.png"), EXPLORER = image("explorer.png");

    /** The signs the launcher uses, by their place on the sheet; tools/signs.py has them all. */
    enum Sign {
        GEAR(7), PLAY(8), PLUS(12), SEARCH(15), FOLDER(19), CHECK(20), HOME(23), MINUS(54);

        final int place;

        Sign(int place) { this.place = place; }
    }

    static Color white(int a) { return new Color(255, 255, 255, a); }

    static Color night(int a) { return new Color(NIGHT.getRed(), NIGHT.getGreen(), NIGHT.getBlue(), a); }

    static Color mix(Color a, Color b, float t) {
        t = Math.clamp(t, 0f, 1f);
        return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t), Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t), Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    private static final Color BRIGHT_INK = mix(GOLD, WOOD, 0.80f), RIM = mix(GOLD, WOOD, 0.86f);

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

    // ------------------------------------------------------------------ drawing

    /** How many real pixels one of Swing's is, where this component is shown. */
    static double scale(Component c) {
        GraphicsConfiguration g = c.getGraphicsConfiguration();
        return g == null ? 1 : g.getDefaultTransform().getScaleX();
    }

    /** The size a font of squares has to have so that its squares are whole pixels. */
    private static float sharp(Font f, float size, double k) { return f == BODY ? (float) (size * k) : 10f * Math.max(1, Math.round(size * k / 10)); }

    /** How wide this will be, in Swing's pixels. */
    static int wide(Component c, Font f, float size, String s) {
        double k = scale(c);
        return (int) Math.ceil(f.deriveFont(sharp(f, size, k)).getStringBounds(s, new java.awt.font.FontRenderContext(null, true, true)).getWidth() / k);
    }

    /**
     * Draws in real pixels, whatever Windows enlarges by, so that every line is exactly as thick as every other. Places are given in
     * Swing's pixels from the corner of the component; {@code d} is how large a square of the drawing is.
     */
    static final class Pen {
        final Graphics2D g;
        final double k;
        final int d;

        Pen(Graphics g0) {
            g = (Graphics2D) g0.create();
            AffineTransform t = g.getTransform();
            k = t.getScaleX();
            d = Math.max(1, (int) Math.round(2 * k));
            g.setTransform(AffineTransform.getTranslateInstance(Math.round(t.getTranslateX()), Math.round(t.getTranslateY())));
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        }

        int px(double v) { return (int) Math.round(v * k); }

        double wide(Font f, float size, String s) { return f.deriveFont(sharp(f, size, k)).getStringBounds(s, g.getFontRenderContext()).getWidth() / k; }

        void done() { g.dispose(); }

        private void rect(int x0, int y0, int x1, int y1, Color c) {
            if (x1 <= x0 || y1 <= y0) return;
            g.setColor(c);
            g.fillRect(x0, y0, x1 - x0, y1 - y0);
        }

        /** The same in the colors of the sunrise, which runs from x0 of the shape to its x1. */
        private void glow(int ax, int ay, int bx, int by, int from, int to, float a) {
            if (bx <= ax || by <= ay) return;
            Composite was = g.getComposite();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.clamp(a, 0f, 1f)));
            Shape clip = g.getClip();
            g.clipRect(ax, ay, bx - ax, by - ay);
            g.drawImage(GRADIENTS, from, ay, to, by, 0, 0, GRADIENTS.getWidth(), 1, null);
            g.setClip(clip);
            g.setComposite(was);
        }

        private int steps(int w, int h) { return Math.min(w, h) >= 13 * d ? 2 : Math.min(w, h) >= 6 * d ? 1 : 0; }

        private void body(int x0, int y0, int x1, int y1, int n, Color c, float glow) {
            for (int i = 0; i <= n; i++) {
                int in = (n - i) * d, a = y0 + i * d, b = y1 - i * d;
                if (i == n) {
                    if (c == null) glow(x0, a, x1, b, x0, x1, glow);
                    else rect(x0, a, x1, b, c);
                } else if (c == null) {
                    glow(x0 + in, a, x1 - in, a + d, x0, x1, glow);
                    glow(x0 + in, b - d, x1 - in, b, x0, x1, glow);
                } else {
                    rect(x0 + in, a, x1 - in, a + d, c);
                    rect(x0 + in, b - d, x1 - in, b, c);
                }
            }
        }

        private void line(int x0, int y0, int x1, int y1, int n, Color c, float glow) {
            int in = n * d, side = Math.max(in, d), a = Math.round(255 * Math.clamp(glow, 0f, 1f));
            Color l = c != null ? c : new Color(0xFF, 0xC5, 0x33, a), r = c != null ? c : new Color(0xF0, 0x52, 0x9C, a);
            if (c == null) {
                glow(x0 + in, y0, x1 - in, y0 + d, x0, x1, glow);
                glow(x0 + in, y1 - d, x1 - in, y1, x0, x1, glow);
            } else {
                rect(x0 + in, y0, x1 - in, y0 + d, c);
                rect(x0 + in, y1 - d, x1 - in, y1, c);
            }
            rect(x0, y0 + side, x0 + d, y1 - side, l);
            rect(x1 - d, y0 + side, x1, y1 - side, r);
            if (n < 2) return;
            rect(x0 + d, y0 + d, x0 + 2 * d, y0 + 2 * d, l);
            rect(x0 + d, y1 - 2 * d, x0 + 2 * d, y1 - d, l);
            rect(x1 - 2 * d, y0 + d, x1 - d, y0 + 2 * d, r);
            rect(x1 - 2 * d, y1 - 2 * d, x1 - d, y1 - d, r);
        }

        /** A flat shape with stepped corners. */
        void slab(double x, double y, double w, double h, Color c) {
            int x0 = px(x), y0 = px(y), x1 = px(x + w), y1 = px(y + h);
            body(x0, y0, x1, y1, steps(x1 - x0, y1 - y0), c, 0);
        }

        /** Only its outline. */
        void frame(double x, double y, double w, double h, Color c) {
            int x0 = px(x), y0 = px(y), x1 = px(x + w), y1 = px(y + h);
            line(x0, y0, x1, y1, steps(x1 - x0, y1 - y0), c, 0);
        }

        /** What is chosen, or under the mouse: the colors of the sunrise, see-through, with a solid outline. */
        void lit(double x, double y, double w, double h, float fill, float outline) {
            int x0 = px(x), y0 = px(y), x1 = px(x + w), y1 = px(y + h), n = steps(x1 - x0, y1 - y0);
            if (fill > 0) body(x0, y0, x1, y1, n, null, fill);
            if (outline > 0) line(x0, y0, x1, y1, n, null, outline);
        }

        /** A dark slab with a thin light line. */
        void pane(double x, double y, double w, double h) {
            int x0 = px(x), y0 = px(y), x1 = px(x + w), y1 = px(y + h), n = steps(x1 - x0, y1 - y0);
            body(x0, y0, x1, y1, n, night(196), 0);
            rect(x0 + n * d, y0 + d, x1 - n * d, y0 + 2 * d, white(18));
            line(x0, y0, x1, y1, n, white(56), 0);
        }

        /** The bright button with a thick lower edge. */
        void bright(double x, double y, double w, double h, boolean hot, boolean on) {
            int x0 = px(x), y0 = px(y), x1 = px(x + w), y1 = px(y + h), n = steps(x1 - x0, y1 - y0), in = Math.max(0, n - 1), edge = (y1 - y0 >= 24 * d ? 3 : 2) * d;
            Color face = mix(GOLD, on ? Color.WHITE : new Color(0x6A6474), on ? hot ? 0.22f : 0 : 0.72f), low = mix(face, RIM, 0.34f);
            body(x0, y0, x1, y1, n, RIM, 0);
            x0 += d;
            y0 += d;
            x1 -= d;
            y1 -= d;
            body(x0, y0, x1, y1, in, face, 0);
            rect(x0 + in * d, y0, x1 - in * d, y0 + d, mix(face, Color.WHITE, on ? 0.62f : 0.2f));
            rect(x0, y1 - edge, x1, y1 - in * d, low);
            rect(x0 + in * d, y1 - in * d, x1 - in * d, y1, low);
        }

        /** A sign with its middle at cx, cy; its squares are always whole pixels. */
        void sign(Sign s, double cx, double cy, double size, Color c) {
            int n = Math.max(1, (int) Math.round(size * k / 12)), w = 12 * n, x = px(cx) - w / 2, y = px(cy) - w / 2, u = s.place % 8 * 24, v = s.place / 8 * 24;
            if (c.getRGB() == 0xFFFFFFFF) {
                g.drawImage(SIGNS, x, y, x + w, y + w, u, v, u + 12, v + 12, null);
                return;
            }
            g.setColor(c);
            for (int j = 0; j < 12; j++) for (int i = 0; i < 12; i++) if (SIGNS.getRGB(u + i, v + j) >>> 24 > 127) g.fillRect(x + i * n, y + j * n, n, n);
        }

        /** Lettering; {@code base} is the line it stands on, {@code side} is 0 when x is its left end, 0.5 for the middle and 1 for the right end. Returns how wide it is. */
        double text(String s, Font f, float size, double x, double base, Color c, double side) {
            g.setFont(f.deriveFont(sharp(f, size, k)));
            double w = g.getFont().getStringBounds(s, g.getFontRenderContext()).getWidth();
            g.setColor(c);
            g.drawString(s, (float) Math.round(x * k - w * side), px(base));
            return w / k;
        }

        /** The same with a hard shadow, for lettering that stands in the landscape. */
        double textOnSky(String s, Font f, float size, double x, double base, Color c, double side) {
            text(s, f, size, x, base + size / 10, new Color(4, 6, 15, 150), side);
            return text(s, f, size, x, base, c, side);
        }

        /** A pixel picture, every pixel of it about {@code size} large. */
        void picture(BufferedImage p, double x, double y, double size) {
            int n = Math.max(1, (int) Math.round(size * k));
            g.drawImage(p, px(x), px(y), p.getWidth() * n, p.getHeight() * n, null);
        }
    }

    // ------------------------------------------------------------------ controls

    static class Btn extends JButton {
        private final boolean main;
        private final Sign sign;
        String below = ""; // a second line, only on the main one
        boolean usual;     // the answer most people want

        Btn(String text, Sign sign, boolean main, Runnable act) {
            super(text);
            this.main = main;
            this.sign = sign;
            setFont(PIXEL.deriveFont(20f));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(0, 0, 0, 0));
            addActionListener(e -> act.run());
        }

        @Override
        public Dimension getPreferredSize() {
            int text = getText().isEmpty() ? 0 : wide(this, PIXEL, 20, getText()), side = sign == null ? 0 : getText().isEmpty() ? 24 : 32;
            return new Dimension(getText().isEmpty() ? 36 : text + side + 28, 36);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Pen p = new Pen(g0);
            boolean on = isEnabled(), hot = on && getModel().isRollover();
            int w = getWidth(), h = getHeight();
            if (main) {
                p.bright(0, 0, w, h, hot, on);
                Color ink = on ? BRIGHT_INK : new Color(0x2C2836);
                if (sign != null) p.sign(sign, 42, h / 2.0 - 3, 30, ink);
                p.text(getText(), CHUNKY, 30, 74, h / 2.0 + 3, ink, 0);
                p.text(below, BODY, 14.5f, 75, h / 2.0 + 21, ink, 0);
            } else {
                if (usual) p.bright(0, 0, w, h, hot, on);
                else {
                    p.slab(0, 0, w, h, night(on ? 150 : 90));
                    if (hot) p.lit(0, 0, w, h, 0.40f, 1f);
                    else p.frame(0, 0, w, h, white(on ? 70 : 26));
                }
                Color ink = usual ? BRIGHT_INK : on ? TEXT : white(96);
                double tw = getText().isEmpty() ? 0 : wide(this, PIXEL, 20, getText()), sw = sign == null ? 0 : tw == 0 ? 24 : 32, x = (w - tw - sw) / 2;
                if (sign != null) p.sign(sign, x + 12, h / 2.0, 24, ink);
                if (tw > 0) p.text(getText(), PIXEL, 20, x + sw, h / 2.0 + (usual ? 5 : 7), ink, 0);
            }
            if (isFocusOwner() && !hot && !usual) p.frame(main ? 5 : 0, main ? 5 : 0, w - (main ? 10 : 0), h - (main ? 14 : 0), main ? new Color(28, 12, 18, 130) : white(210));
            p.done();
        }
    }

    static class Switch extends JToggleButton {
        Switch(String text, boolean on, java.util.function.Consumer<Boolean> change) {
            super(text, on);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setForeground(TEXT);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(e -> change.accept(isSelected()));
        }

        @Override
        public Dimension getPreferredSize() { return new Dimension(wide(this, BODY, 14.5f, getText()) + 58, 36); }

        @Override
        protected void paintComponent(Graphics g0) {
            Pen p = new Pen(g0);
            double y = (getHeight() - 22) / 2.0;
            boolean on = isSelected() && isEnabled();
            p.slab(2, y, 40, 22, night(150));
            if (on) p.lit(2, y, 40, 22, 1f, 0f);
            p.frame(2, y, 40, 22, on ? new Color(28, 12, 18, 190) : white(isEnabled() ? 110 : 44));
            double kx = on ? 24 : 6;
            p.slab(kx, y + 4, 14, 14, white(isEnabled() ? 255 : 110));
            if (isFocusOwner()) p.frame(-1, y - 3, 46, 28, white(200));
            p.text(getText(), BODY, 14.5f, 52, getHeight() / 2.0 + 5.2, getForeground(), 0);
            p.done();
        }
    }

    /** A question with two answers in a small window of our own. True for {@code yes}; {@code usual} says whether that is what most people want. */
    static boolean ask(Frame over, String text, String yes, String no, boolean usual) {
        boolean[] said = {false};
        JDialog w = new JDialog(over, "OXYGEN", true);
        String[] lines = text.split("\n");
        JPanel all = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics g0) {
                Pen p = new Pen(g0);
                p.g.setColor(new Color(0x10142A));
                p.g.fillRect(0, 0, p.px(getWidth()), p.px(getHeight()));
                for (int i = 0; i < lines.length; i++) p.text(lines[i], BODY, 14.5f, 24, 38 + i * 22, i == 0 ? TEXT : MUTED, 0);
                p.done();
            }
        };
        int wide = 0;
        for (String l : lines) wide = Math.max(wide, wide(over, BODY, 14.5f, l));
        Btn a = new Btn(yes, null, false, () -> {
            said[0] = true;
            w.dispose();
        }), b = new Btn(no, null, false, w::dispose), first = usual ? a : b;
        first.usual = true;
        Dimension x = a.getPreferredSize(), y = b.getPreferredSize();
        int fullW = Math.max(wide, x.width + y.width + 10) + 48, fullH = lines.length * 22 + 36 + 62;
        a.setBounds(fullW - 24 - x.width, fullH - 24 - 36, x.width, 36);
        b.setBounds(fullW - 24 - x.width - 10 - y.width, fullH - 24 - 36, y.width, 36);
        all.add(a);
        all.add(b);
        all.setPreferredSize(new Dimension(fullW, fullH));
        w.setContentPane(all);
        w.getRootPane().setDefaultButton(first);
        w.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) { first.requestFocusInWindow(); }
        });
        w.getRootPane().registerKeyboardAction(e -> w.dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        w.setIconImage(ICON);
        w.setResizable(false);
        w.pack();
        w.setLocationRelativeTo(over);
        w.setVisible(true);
        return said[0];
    }

    // ------------------------------------------------------------------ the landscape

    /** The same place as in the game: a lake between mountains at sunrise, northern lights, bubbles, and you on the bank, or an explorer. */
    static class Air extends JPanel {
        private static final int W = 1010, H = 452, HORIZON = 236, NEAR_H = 440, STAND = 800, FLOOR = 200, STRIP_W = 505, STRIP_H = 100, STRIP_UP = 206;
        private static final String[] LIGHTS = {"dawn", "day", "dusk", "night"};
        /** How strong the two curtains of northern lights are in each light; Sky.java in the game has the same numbers. */
        private static final float[][] NORTH = {{0.78f, 0.30f}, {0, 0}, {0.36f, 0.10f}, {0.95f, 0.85f}};
        private final int light = Math.clamp(Integer.getInteger("oxygen.light", 0), 0, 3);
        private final BufferedImage strips = image("aurora.png"), bubble = image("bubbles.png");
        private final float[][] b = new float[8][];
        private final long start = System.nanoTime();
        private final You you = You.find();
        private int standX = 500, floorY = 330, sunX = 430, tall = 200; // in Swing's pixels, set by whoever puts something onto the bank
        private boolean calm;
        private int beat;

        // painted once for the size of the window, in real pixels
        private BufferedImage back, clouds, mirrored, front;
        private int s, x, y, madeW, madeH, madeStand, madeFloor;

        Air() {
            super(new BorderLayout());
            Random r = new Random(8); // oxygen's number in the periodic table
            for (int i = 0; i < b.length; i++) b[i] = new float[]{(i + r.nextFloat()) / b.length, 14 + r.nextFloat() * 14, r.nextFloat() * 1000};
            new Timer(75, e -> {
                java.awt.Window w = SwingUtilities.getWindowAncestor(this);
                if (isShowing() && w != null && w.isActive() && (!calm || ++beat % 3 == 0)) repaint(); // it rests while another window is in front
            }).start();
        }

        /** Moves less while there is real work to do. */
        void calm(boolean on) { calm = on; }

        /** Where you stand and the sun comes up, from the corner of this panel. {@code tall} is the room above the bank, 0 for nobody there. */
        void place(int stand, int floor, int sun, int tall) {
            standX = stand;
            floorY = floor;
            sunX = sun;
            this.tall = tall;
        }

        private static BufferedImage sheet(int w, int h, boolean solid) { return new BufferedImage(Math.max(1, w), Math.max(1, h), solid ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB_PRE); }

        private void prepare(Pen p) {
            int w = p.px(getWidth()), h = p.px(getHeight()), stand = p.px(standX), floor = p.px(floorY);
            if (back != null && madeW == w && madeH == h && madeStand == stand && madeFloor == floor) return;
            madeW = w;
            madeH = h;
            madeStand = stand;
            madeFloor = floor;
            int sun = p.px(sunX), horizon = floor - p.px(44);
            s = Math.max(1, (int) Math.round(2 * p.k));
            while (W / 2 * s < Math.max(sun, w - sun) || HORIZON * s < horizon || (H - HORIZON) * s < h - horizon) s++;
            x = sun - W / 2 * s;
            y = horizon - HORIZON * s;
            String l = LIGHTS[light];
            back = sheet(w, h, true);
            Graphics2D g = pen(back);
            g.drawImage(image("back_" + l + ".png"), x, y, W * s, H * s, null);
            g.dispose();
            BufferedImage c = image("clouds_" + l + ".png");
            clouds = sheet(W * s, HORIZON * s, false);
            g = pen(clouds);
            g.drawImage(c, 0, 0, W * s, HORIZON * s, null);
            g.dispose();
            mirrored = sheet(W * s, HORIZON * s, false);
            g = pen(mirrored);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.20f));
            g.drawImage(c, 0, HORIZON * s, W * s, -HORIZON * s, null);
            g.dispose();
            front = sheet(w, h, false);
            g = pen(front);
            BufferedImage land = image("land_" + l + ".png"), near = image("near_" + l + ".png");
            g.drawImage(land, x, y, land.getWidth() * s, land.getHeight() * s, null);
            int nx = stand - STAND * s, ny = floor - FLOOR * s;
            g.drawImage(near, nx, ny, near.getWidth() * s, near.getHeight() * s, null);
            if (ny + NEAR_H * s < h) {
                g.setColor(new Color(0x0B0A14));
                g.fillRect(0, ny + NEAR_H * s, w, h);
            }
            g.dispose();
        }

        private static Graphics2D pen(BufferedImage of) {
            Graphics2D g = of.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            return g;
        }

        /** Two strips in narrow columns, every one of which moves and glows a little differently from its neighbor; the lake shows them upside down. */
        private void northernLights(Graphics2D g, float time) {
            int cell = 2 * s, col = 5 * cell, water = y + (HORIZON + 2) * s;
            for (int c = 0; c < 2; c++) {
                float strong = NORTH[light][c];
                if (strong == 0) continue;
                int shift = Math.round(time * (c == 0 ? 0.7f : -0.5f) * cell), from = Math.floorDiv(shift - x, col), up = y + (HORIZON - STRIP_UP) * s, high = STRIP_H * cell;
                for (int j = from; x + j * col - shift < madeW; j++) {
                    int px = x + j * col - shift, u = Math.floorMod(j * 5, STRIP_W), v = c * STRIP_H;
                    int top = up + Math.round((3.2f * (float) Math.sin(j * 0.11f + time * 0.23f + c * 2) + 4 * (float) Math.sin(j * 0.043f - time * 0.16f + c)) * s);
                    float a = strong * (0.80f + 0.20f * (float) Math.sin(j * 0.27f + time * 0.5f + c * 1.7f));
                    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
                    g.drawImage(strips, px, top, px + col, top + high, u, v, u + 5, v + STRIP_H, null);
                    int low = 2 * water - top - high;
                    if (low >= madeH) continue;
                    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a * 0.30f));
                    g.drawImage(strips, px, low, px + col, low + high, u, v + STRIP_H, u + 5, v, null);
                }
            }
            g.setComposite(AlphaComposite.SrcOver);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Pen p = new Pen(g0);
            prepare(p);
            Graphics2D g = p.g;
            float time = (System.nanoTime() - start) / 1e9f;
            g.drawImage(back, 0, 0, null);
            northernLights(g, time);
            int drift = Math.floorMod(Math.round(time * 0.8f * s), W * s);
            for (int i = -1; i < 1; i++) {
                g.drawImage(clouds, x + drift + i * W * s, y, null);
                g.drawImage(mirrored, x + drift + i * W * s, y + (HORIZON + 2) * s, null);
            }
            g.drawImage(front, 0, 0, null);
            for (int i = 0; i < b.length; i++) {
                int size = 16 * s, kind = i % 3;
                float span = madeH + 2 * size, gone = (time * b[i][1] * (float) p.k + b[i][2] * 9) % span;
                int by = Math.round(madeH + size - gone), bx = Math.round(b[i][0] * madeW + (float) Math.sin(time * 0.4f + b[i][2]) * 7 * s);
                g.drawImage(bubble, bx, by, bx + size, by + size, kind * 16, 0, kind * 16 + 16, 16, null);
            }
            if (tall > 0 && you == null) explorer(p, time);
            else if (tall > 0) {
                int n = Math.max(1, (int) Math.round(Math.clamp(tall / 33, 1, 6) * p.k));
                g.setColor(new Color(4, 6, 15, 110));
                g.fillRect(madeStand - 6 * n, madeFloor - n / 3, 12 * n, n * 2 / 3);
                you.draw(g, madeStand, madeFloor, n, 0.38 + 0.12 * Math.sin(time * 0.6));
            }
            p.done();
        }

        /** Breathes, blinks and looks around a little. */
        private void explorer(Pen p, float time) {
            int n = Math.max(1, (int) Math.round(Math.clamp(tall / 44, 1, 4) * p.k)), w = EXPLORER.getWidth(), up = Math.sin(time * 2.1) > 0.35 ? 1 : 0, legs = 34;
            int px = madeStand - w * n / 2 - n, py = madeFloor - 44 * n;
            Graphics2D g = p.g;
            g.setColor(new Color(4, 6, 15, 110));
            g.fillRect(px + 7 * n, madeFloor - n / 2, 15 * n, n);
            g.drawImage(EXPLORER, px, py + legs * n, px + w * n, py + EXPLORER.getHeight() * n, 0, legs, w, EXPLORER.getHeight(), null);
            g.drawImage(EXPLORER, px, py - up * n / 2, px + w * n, py + legs * n, 0, 0, w, legs, null);
            if (time % 4.3f < 0.16f) {
                g.setColor(new Color(0xEFC7A4));
                g.fillRect(px + 11 * n, py + 12 * n - up * n / 2, 2 * n, n);
                g.fillRect(px + 16 * n, py + 12 * n - up * n / 2, 2 * n, n);
            }
        }
    }
}
