// Colors, lettering and the few controls of the launcher. The landscape, the name and Play are made of pixels; everything there is to
// read or to set is smooth: dark glass with round corners, thin lines, and the colors of a sunrise for what matters. OXYGEN's menus in
// the game look the same. The pictures and icons come from tools/art.py.

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.imageio.ImageIO;
import javax.swing.*;

final class Look {
    private Look() { }

    static final Color TEXT = Color.WHITE, MUTED = white(178), WARN = new Color(0xFFB3A8), MINT = new Color(0x5CE08A), INK = new Color(0x2A0F1C);
    static final Color GOLD = new Color(0xFFC533), CORAL = new Color(0xFF6F5E), ROSE = new Color(0xF0529C);
    private static final Color NIGHT = new Color(0x0A0D1C), WOOD = new Color(0x1C0C12);
    /** Lettering for texts, for names and buttons, for headings, and the pixel one for Play. */
    static final Font BODY = font("regular.ttf"), MEDIUM = font("medium.ttf"), BOLD = font("bold.ttf"), CHUNKY = font("chunky.ttf");
    private static final Font OTHER = new Font(Font.SANS_SERIF, Font.PLAIN, 12); // for alphabets that these don't have
    static final BufferedImage ICON = image("icon.png"), WORDMARK = image("wordmark.png");
    private static final BufferedImage TOOLS = image("tools.png"), EXPLORER = image("explorer.png");

    /** The icons the launcher uses, by their name in tools/icons.py. */
    enum Icon {
        PLAY(3), GLOBE(4), PLUS(7), MINUS(8), NEXT(10), SEARCH(11), REFRESH(12), TRASH(13), FOLDER(14), CHECK(15), CROSS(16), CUBE(19), CHIP(36), BOLT(43),
        BUBBLES(44), SPOOL(45), ANVIL(46), HAMMER(47), LAYERS(48), PUZZLE(49), PHOTO(50), SAVE(51), COPY(52), RACK(35), BRUSH(42), PICKAXE(0), CLOCK(32), SUN(33), BOOT(37), HEART(64), STAR(73), SPARKLE(53), BARS(54), USER(55), SHARE(72);

        final int place;

        Icon(int place) { this.place = place; }
    }

    private static final int[] SIZES = {12, 16, 20, 24, 30, 36, 42, 48, 60, 72};
    private static final Map<Integer, BufferedImage> SHEETS = new HashMap<>();
    private static final Map<List<Integer>, BufferedImage> TINTED = new HashMap<>();

    static Color white(int a) { return new Color(255, 255, 255, a); }

    static Color night(int a) { return new Color(NIGHT.getRed(), NIGHT.getGreen(), NIGHT.getBlue(), a); }

    static Color mix(Color a, Color b, float t) {
        t = Math.clamp(t, 0f, 1f);
        return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t), Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t), Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    private static Color alpha(Color c, float a) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(255 * Math.clamp(a, 0f, 1f))); }

    private static final Color BRIGHT_INK = mix(GOLD, WOOD, 0.80f), RIM = mix(GOLD, WOOD, 0.86f);

    private static Font font(String n) {
        try (InputStream in = Look.class.getResourceAsStream("/" + n)) {
            return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (Exception e) {
            return new Font(Font.SANS_SERIF, Font.PLAIN, 12);
        }
    }

    static BufferedImage image(String n) {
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

    /** The font in real pixels. The pixel one is made of squares, a tenth of its size each, and those have to be whole pixels. */
    private static Font sized(Font f, float size, double k, String s) {
        if (f == CHUNKY) return f.deriveFont(10f * Math.max(1, Math.round(size * k / 10)));
        return (f.canDisplayUpTo(s) < 0 ? f : OTHER).deriveFont((float) (size * k));
    }

    /** How wide this will be, in Swing's pixels. */
    static int wide(Component c, Font f, float size, String s) {
        double k = scale(c);
        return (int) Math.ceil(sized(f, size, k, s).getStringBounds(s, new java.awt.font.FontRenderContext(null, true, true)).getWidth() / k);
    }

    /**
     * Draws in real pixels, whatever Windows enlarges by, so that every edge lies between two pixels. Places are given in Swing's pixels
     * from the corner of the component. A place in the window is always the same real pixel, whichever component draws there.
     */
    static final class Pen {
        final Graphics2D g;
        final double k;
        /** A thin line, and one square of the pixel things. */
        final int thin, d;
        private double fx, fy; // what is left over between the real corner of the component and the pixel it starts at

        Pen(Graphics g0) {
            g = (Graphics2D) g0.create();
            AffineTransform t = g.getTransform();
            k = t.getScaleX();
            thin = Math.max(1, (int) Math.floor(k + 0.3));
            d = Math.max(1, (int) Math.round(2 * k));
            double x = Math.ceil(t.getTranslateX() - 0.5), y = Math.ceil(t.getTranslateY() - 0.5); // the first pixel that Swing lets it draw on
            fx = t.getTranslateX() - x;
            fy = t.getTranslateY() - y;
            g.setTransform(AffineTransform.getTranslateInstance(x, y));
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        }

        /** How many pixels that is. */
        int px(double v) { return (int) Math.round(v * k); }

        /** Which pixel that place is, from the left and from the top. */
        int atX(double v) { return (int) Math.ceil(v * k + fx - 0.5); }

        int atY(double v) { return (int) Math.ceil(v * k + fy - 0.5); }

        /** From now on places count from there. */
        void move(double x, double y) {
            int i = atX(x), j = atY(y);
            g.translate(i, j);
            fx += x * k - i;
            fy += y * k - j;
        }

        double wide(Font f, float size, String s) { return sized(f, size, k, s).getStringBounds(s, g.getFontRenderContext()).getWidth() / k; }

        void done() { g.dispose(); }

        /** Shorter until it fits. */
        String trim(String s, Font f, float size, double most) {
            if (wide(f, size, s) <= most) return s;
            int n = s.length();
            while (n > 1 && wide(f, size, s.substring(0, n).stripTrailing() + "…") > most) n--;
            return s.substring(0, n).stripTrailing() + "…";
        }

        // -------------------------------------------------------------- smooth things

        private RoundRectangle2D shape(double x, double y, double w, double h, double r, double in) {
            int x0 = atX(x), y0 = atY(y), x1 = atX(x + w), y1 = atY(y + h);
            double d = Math.max(0, 2 * (r * k - in));
            return new RoundRectangle2D.Double(x0 + in, y0 + in, x1 - x0 - 2 * in, y1 - y0 - 2 * in, d, d);
        }

        /** A flat shape with round corners. */
        void round(double x, double y, double w, double h, double r, Paint c) {
            g.setPaint(c);
            g.fill(shape(x, y, w, h, r, 0));
        }

        /** A thin line, along or down. */
        void along(double x, double y, double w, Paint c) {
            g.setPaint(c);
            g.fillRect(atX(x), atY(y), atX(x + w) - atX(x), thin);
        }

        void down(double x, double y, double h, Paint c) {
            g.setPaint(c);
            g.fillRect(atX(x), atY(y), thin, atY(y + h) - atY(y));
        }

        /** Only its outline, {@code t} thin lines thick. */
        void ring(double x, double y, double w, double h, double r, int t, Paint c) {
            g.setPaint(c);
            g.setStroke(new BasicStroke(t * thin));
            g.draw(shape(x, y, w, h, r, t * thin / 2.0));
        }

        /** The colors of the sunrise from x to x + w. */
        Paint sunrise(double x, double w, float a) {
            return new LinearGradientPaint(atX(x), 0, Math.max(atX(x) + 1, atX(x + w)), 0, new float[]{0, 0.5f, 1}, new Color[]{alpha(GOLD, a), alpha(CORAL, a), alpha(ROSE, a)});
        }

        /** What is chosen, or under the mouse: the colors of the sunrise, see-through, with a stronger outline. */
        void lit(double x, double y, double w, double h, double r, float fill, float outline) {
            if (fill > 0) round(x, y, w, h, r, sunrise(x, w, fill));
            if (outline > 0) ring(x, y, w, h, r, 1, sunrise(x, w, outline));
        }

        /** A tile on a page, with its corner at 0, 0: soft glass, brighter under the mouse, in the colors of the sunrise when it is the chosen one. */
        void tile(double w, double h, boolean over, boolean now, boolean keys) {
            round(0, 0, w, h, 15, white(over ? 34 : 17));
            if (now) lit(0, 0, w, h, 15, 0.36f, 1f);
            else ring(0, 0, w, h, 15, 1, white(over ? 90 : 24));
            if (keys) ring(0, 0, w, h, 15, 2, white(210));
        }

        /** A small round button drawn on a tile; true when the mouse is on it. */
        boolean dot(Icon i, double cx, double cy, Point at, boolean warm) {
            boolean over = at != null && at.x >= 0 && Math.hypot(at.x - cx, at.y - cy) <= 16;
            round(cx - 15, cy - 15, 30, 30, 15, white(over ? 40 : 20));
            if (warm) lit(cx - 15, cy - 15, 30, 30, 15, over ? 0.9f : 0.6f, 1f);
            else ring(cx - 15, cy - 15, 30, 30, 15, 1, white(over ? 120 : 44));
            icon(i, cx, cy, 15, white(over || warm ? 255 : 190));
            return over;
        }

        /** A picture with round corners that comes from the internet or a file; until it is there, a soft square with an icon. */
        void photo(String from, double x, double y, double size, Icon instead, Runnable then) {
            int n = px(size);
            BufferedImage i = Pictures.get(from, n, then);
            if (i != null) g.drawImage(i, atX(x), atY(y), null);
            else {
                round(x, y, size, size, size * 0.22, white(16));
                icon(instead, x + size / 2, y + size / 2, size < 30 ? size * 0.7 : size * 0.42, white(size < 30 ? 190 : 90));
            }
        }

        /** The little corner on a pane that points at whoever says it. */
        void tail(double x, double y, double size) {
            int left = atX(x);
            java.awt.geom.Path2D q = new java.awt.geom.Path2D.Double();
            q.moveTo(left + thin, (y - size) * k + fy);
            q.lineTo((x - size) * k + fx, y * k + fy);
            q.lineTo(left + thin, (y + size) * k + fy);
            q.closePath();
            g.setColor(new Color(0x25, 0x22, 0x3C, 235));
            g.fill(q);
            g.setStroke(new BasicStroke(thin));
            g.setColor(white(58));
            g.draw(new java.awt.geom.Line2D.Double(left, (y - size) * k + fy, (x - size) * k + fx, y * k + fy));
            g.draw(new java.awt.geom.Line2D.Double((x - size) * k + fx, y * k + fy, left, (y + size) * k + fy));
        }

        /** A small ring that fills up while something is on its way. */
        void pie(double cx, double cy, double r, double far) {
            g.setStroke(new BasicStroke((float) (3 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setPaint(white(50));
            g.draw(new java.awt.geom.Ellipse2D.Double((cx - r) * k, (cy - r) * k, 2 * r * k, 2 * r * k));
            g.setPaint(sunrise(cx - r, 2 * r, 1f));
            g.draw(new java.awt.geom.Arc2D.Double((cx - r) * k, (cy - r) * k, 2 * r * k, 2 * r * k, 90, -360 * Math.max(0.04, Math.min(1, far)), java.awt.geom.Arc2D.OPEN));
        }

        /** Text over several lines at most; returns how many it took. {@code side} is like in {@link #text}. */
        int lines(String s, Font f, float size, double x, double base, double w, double step, int most, Paint c, double side) {
            int n = 0;
            StringBuilder line = new StringBuilder();
            List<String> words = List.of(s.split(" "));
            for (int i = 0; i < words.size(); i++) {
                String next = line.isEmpty() ? words.get(i) : line + " " + words.get(i);
                if (wide(f, size, next) <= w || line.isEmpty()) {
                    line = new StringBuilder(next);
                    if (i < words.size() - 1) continue;
                    text(trim(line.toString(), f, size, w), f, size, x, base + step * n++, c, side);
                    return n;
                }
                boolean last = n == most - 1;
                text(last ? trim(line + " " + String.join(" ", words.subList(i, words.size())), f, size, w) : line.toString(), f, size, x, base + step * n++, c, side);
                if (last) return n;
                line = new StringBuilder(words.get(i));
                if (i == words.size() - 1) {
                    text(trim(line.toString(), f, size, w), f, size, x, base + step * n++, c, side);
                    return n;
                }
            }
            return n;
        }

        /** An icon with its middle at cx, cy. */
        void icon(Icon i, double cx, double cy, double size, Color c) {
            int n = (int) Math.round(size * k), s = SIZES[SIZES.length - 1];
            for (int q = SIZES.length - 1; q >= 0 && SIZES[q] >= n; q--) s = SIZES[q];
            int sheet = s;
            BufferedImage one = TINTED.computeIfAbsent(List.of(i.place, sheet, c.getRGB()), key -> {
                BufferedImage all = SHEETS.computeIfAbsent(sheet, q -> image("icons" + q + ".png")), o = new BufferedImage(sheet, sheet, BufferedImage.TYPE_INT_ARGB_PRE);
                Graphics2D t = o.createGraphics();
                t.drawImage(all, -(i.place % 8) * sheet, -(i.place / 8) * sheet, null);
                t.setComposite(AlphaComposite.SrcIn);
                t.setColor(c);
                t.fillRect(0, 0, sheet, sheet);
                t.dispose();
                return o;
            });
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(one, (int) Math.round(cx * k + fx - n / 2.0), (int) Math.round(cy * k + fy - n / 2.0), n, n, null);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        }

        /** Lettering; {@code base} is the line it stands on, {@code side} is 0 when x is its left end, 0.5 for the middle and 1 for the right end. Returns how wide it is. */
        double text(String s, Font f, float size, double x, double base, Paint c, double side) {
            g.setFont(sized(f, size, k, s));
            double w = g.getFont().getStringBounds(s, g.getFontRenderContext()).getWidth();
            g.setPaint(c);
            g.drawString(s, (float) Math.round(x * k + fx - w * side), atY(base));
            return w / k;
        }

        /** A cube seen from one of its corners; the colors are for its top, its left and its right side. */
        void cube(double cx, double cy, double size, Color[] c) {
            double x = cx * k + fx, y = cy * k + fy, a = size * k * 0.43, b = size * k * 0.25;
            double[][] sides = {{0, -2 * b, a, -b, 0, 0, -a, -b}, {-a, -b, 0, 0, 0, 2 * b, -a, b}, {a, -b, 0, 0, 0, 2 * b, a, b}};
            for (int i = 0; i < 3; i++) {
                java.awt.geom.Path2D q = new java.awt.geom.Path2D.Double();
                for (int j = 0; j < 8; j += 2) {
                    if (j == 0) q.moveTo(x + sides[i][0], y + sides[i][1]);
                    else q.lineTo(x + sides[i][j], y + sides[i][j + 1]);
                }
                q.closePath();
                g.setColor(c[i]);
                g.fill(q);
                g.setStroke(new BasicStroke((float) (size * k * 0.06), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); // soft corners, and no gaps between the sides
                g.draw(q);
            }
        }

        // -------------------------------------------------------------- pixel things

        private void rect(int x0, int y0, int x1, int y1, Color c) {
            if (x1 <= x0 || y1 <= y0) return;
            g.setColor(c);
            g.fillRect(x0, y0, x1 - x0, y1 - y0);
        }

        /** A shape whose corners have {@code n} steps. */
        private void steps(int x0, int y0, int x1, int y1, int n, Color c) {
            for (int i = 0; i < n; i++) {
                int in = (n - i) * d;
                rect(x0 + in, y0 + i * d, x1 - in, y0 + (i + 1) * d, c);
                rect(x0 + in, y1 - (i + 1) * d, x1 - in, y1 - i * d, c);
            }
            rect(x0, y0 + n * d, x1, y1 - n * d, c);
        }

        /** The gold button on the bank: it belongs to the landscape, so it is made of squares and has a thick lower edge. */
        void gold(double x, double y, double w, double h, boolean hot, boolean on) {
            int x0 = atX(x), y0 = atY(y), x1 = atX(x + w), y1 = atY(y + h), edge = 3 * d;
            Color face = mix(GOLD, on ? Color.WHITE : new Color(0x6A6474), on ? hot ? 0.22f : 0 : 0.72f), low = mix(face, RIM, 0.34f);
            steps(x0, y0, x1, y1, 2, RIM);
            x0 += d;
            y0 += d;
            x1 -= d;
            y1 -= d;
            steps(x0, y0, x1, y1, 1, face);
            rect(x0 + d, y0, x1 - d, y0 + d, mix(face, Color.WHITE, on ? 0.62f : 0.2f));
            rect(x0, y1 - edge, x1, y1 - d, low);
            rect(x0 + d, y1 - d, x1 - d, y1, low);
        }

        /** The pixel triangle on it. */
        void play(double cx, double cy, double size, Color c) {
            int n = Math.max(1, (int) Math.round(size * k / 12)), x = atX(cx) - 6 * n, y = atY(cy) - 6 * n;
            g.setColor(c);
            for (int j = 0; j < 12; j++) for (int i = 0; i < 12; i++) if (TOOLS.getRGB(4 * 24 + i, j) >>> 24 > 127) g.fillRect(x + i * n, y + j * n, n, n);
        }

        /** A pixel picture with its middle at cx, every pixel of it about {@code size} large. */
        void picture(BufferedImage p, double cx, double y, double size) {
            int n = Math.max(1, (int) Math.round(size * k));
            g.drawImage(p, atX(cx) - p.getWidth() * n / 2, atY(y), p.getWidth() * n, p.getHeight() * n, null);
        }
    }

    // ------------------------------------------------------------------ controls

    private static void plain(AbstractButton b) {
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setOpaque(false);
        b.setMargin(new Insets(0, 0, 0, 0));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        ring(b);
    }

    /** From now on {@link #keys} knows whether the keyboard is on this button. After a click it isn't, and no ring around it says so. */
    static void ring(AbstractButton b) {
        b.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) { b.putClientProperty("keys", e.getCause() != FocusEvent.Cause.MOUSE_EVENT); }
        });
    }

    static boolean keys(AbstractButton b) { return b.isFocusOwner() && Boolean.TRUE.equals(b.getClientProperty("keys")); }

    static class Btn extends JButton {
        private static final float SIZE = 14f;
        private final boolean main;
        private final Icon icon;
        String below = ""; // a second line, only on the main one
        boolean usual;     // the answer most people want

        Btn(String text, Icon icon, boolean main, Runnable act) {
            super(text);
            this.main = main;
            this.icon = icon;
            plain(this);
            addActionListener(e -> act.run());
        }

        @Override
        public Dimension getPreferredSize() { return getText().isEmpty() ? new Dimension(32, 32) : new Dimension(wide(this, MEDIUM, SIZE, getText()) + (icon == null ? 34 : 58), 38); }

        @Override
        protected void paintComponent(Graphics g0) {
            Pen p = new Pen(g0);
            boolean on = isEnabled(), hot = on && getModel().isRollover();
            int w = getWidth(), h = getHeight();
            if (main) {
                p.gold(0, 0, w, h, hot, on);
                Color ink = on ? BRIGHT_INK : new Color(0x2C2836);
                String say = p.trim(below, MEDIUM, 14f, w - 84);
                double x = Math.max(20, (w - 46 - Math.max(p.wide(CHUNKY, 30, getText()), p.wide(MEDIUM, 14f, say))) / 2);
                p.play(x + 15, h / 2.0 - 3, 30, ink);
                p.text(getText(), CHUNKY, 30, x + 46, h / 2.0 + 3, ink, 0);
                p.text(say, MEDIUM, 14f, x + 47, h / 2.0 + 21, ink, 0);
                if (keys(this) && !hot) p.ring(6, 6, w - 12, h - 16, 2, 1, new Color(28, 12, 18, 130));
            } else {
                double r = Math.min(12, h / 2.0);
                if (usual) p.round(0, 0, w, h, r, hot ? mix(GOLD, Color.WHITE, 0.25f) : GOLD);
                else {
                    p.round(0, 0, w, h, r, white(on ? 26 : 12));
                    if (hot) p.lit(0, 0, w, h, r, 0.42f, 1f);
                    else p.ring(0, 0, w, h, r, 1, white(on ? 44 : 20));
                }
                Color ink = usual ? INK : on ? TEXT : white(90);
                double tw = getText().isEmpty() ? 0 : wide(this, MEDIUM, SIZE, getText()), sw = icon == null ? 0 : tw == 0 ? 16 : 24, x = (w - tw - sw) / 2;
                if (icon != null) p.icon(icon, x + 8, h / 2.0, 16, ink);
                if (tw > 0) p.text(getText(), MEDIUM, SIZE, x + sw, h / 2.0 + 5, ink, 0);
                if (keys(this) && !hot) p.ring(0, 0, w, h, r, 2, usual ? white(230) : white(200));
            }
            p.done();
        }
    }

    /** Opens the page with all versions or all modpacks. It has the cube or the picture of the chosen one, and lies on a pane of glass. */
    static class Drop extends JButton {
        Color[] cube = {white(120), white(80), white(50)};
        String photo; // in place of the cube

        Drop(String text, Runnable act) {
            super(text);
            plain(this);
            addActionListener(e -> act.run());
        }

        @Override
        public Dimension getPreferredSize() { return new Dimension(wide(this, MEDIUM, 14f, getText()) + 86, 42); }

        @Override
        protected void paintComponent(Graphics g0) {
            Pen p = new Pen(g0);
            int w = getWidth(), h = getHeight();
            boolean on = isEnabled(), hot = on && getModel().isRollover();
            if (hot) p.lit(0, 0, w, h, h / 2.0, 0.42f, 1f);
            if (photo == null) p.cube(25, h / 2.0, 20, cube);
            else p.photo(photo.isEmpty() ? null : photo, 14, h / 2.0 - 11, 22, Icon.LAYERS, this::repaint);
            p.text(getText(), MEDIUM, 14f, 44, h / 2.0 + 5, on ? TEXT : white(100), 0);
            p.g.rotate(Math.PI / 2, p.atX(w - 24), p.atY(h / 2.0));
            p.icon(Icon.NEXT, w - 24, h / 2.0, 14, white(!on ? 80 : hot ? 255 : 170));
            p.g.rotate(-Math.PI / 2, p.atX(w - 24), p.atY(h / 2.0));
            if (keys(this) && !hot) p.ring(0, 0, w, h, h / 2.0, 2, white(200));
            p.done();
        }
    }

    /** One of the things to play with, under Play: an icon and a name on a small pane of glass. The chosen one has the colors of the sunrise. */
    static final class Pick extends JToggleButton {
        private final Icon icon;

        Pick(Icon icon, String name, Runnable act) {
            super(name);
            this.icon = icon;
            plain(this);
            addActionListener(e -> act.run());
        }

        @Override
        public Dimension getPreferredSize() { return new Dimension(wide(this, MEDIUM, 14f, getText()) + 54, 42); }

        @Override
        protected void paintComponent(Graphics g0) {
            Pen p = new Pen(g0);
            int w = getWidth(), h = getHeight();
            boolean on = isEnabled(), now = isSelected(), hot = on && getModel().isRollover();
            if (now) p.lit(0, 0, w, h, 14, on ? 0.62f : 0.25f, on ? 1f : 0.4f);
            else if (hot) p.round(0, 0, w, h, 14, white(28));
            p.icon(icon, 23, h / 2.0, 18, white(!on ? 90 : now || hot ? 255 : 200));
            p.text(getText(), MEDIUM, 14f, 39, h / 2.0 + 5, on ? now || hot ? TEXT : white(215) : white(100), 0);
            if (keys(this) && !hot) p.ring(0, 0, w, h, 14, 2, white(200));
            p.done();
        }
    }

    /** A way straight into something, next to Play: its picture, its name and how it is there. It lies on a pane of glass. */
    static final class Go extends JButton {
        static final int H = 64;
        private final Icon instead;
        String photo, below = ""; // the picture of a world or a server
        Color dot;                // in front of what is below the name; null for none

        Go(Icon instead, Runnable act) {
            super("");
            this.instead = instead;
            plain(this);
            addActionListener(e -> act.run());
        }

        void show(String name, String below, Color dot, String photo) {
            setText(name);
            this.below = below;
            this.dot = dot;
            this.photo = photo;
            getAccessibleContext().setAccessibleDescription(below);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Pen p = new Pen(g0);
            int w = getWidth();
            boolean on = isEnabled(), hot = on && getModel().isRollover();
            if (hot) p.lit(0, 0, w, H, 16, 0.38f, 1f);
            p.photo(photo, 10, 10, 44, instead, this::repaint);
            if (hot) {
                p.round(10, 10, 44, 44, 10, new Color(8, 8, 20, 150));
                p.icon(Icon.PLAY, 33, 32, 20, TEXT);
            }
            double room = w - 64 - 40;
            p.text(p.trim(getText(), MEDIUM, 14.5f, room), MEDIUM, 14.5f, 64, 29, on ? TEXT : white(110), 0);
            if (dot != null) p.round(64, 40, 7, 7, 3.5, on ? dot : white(60));
            p.text(p.trim(below, BODY, 12.5f, room - (dot == null ? 0 : 13)), BODY, 12.5f, dot == null ? 64 : 77, 47.5, white(on ? 185 : 90), 0);
            if (keys(this) && !hot) p.ring(0, 0, w, H, 16, 2, white(200));
            p.done();
        }
    }

    /** Only an icon that lights up under the mouse, for the end of something else. */
    static final class Tiny extends JButton {
        private final Icon icon;

        Tiny(Icon icon, String name, Runnable act) {
            super("");
            this.icon = icon;
            plain(this);
            setToolTipText(name);
            getAccessibleContext().setAccessibleName(name);
            addActionListener(e -> act.run());
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Pen p = new Pen(g0);
            int w = getWidth(), h = getHeight();
            boolean on = isEnabled(), hot = on && getModel().isRollover();
            if (hot) p.round(0, 0, w, h, Math.min(w, h) / 2.0, white(46));
            p.icon(icon, w / 2.0, h / 2.0, 15, white(!on ? 60 : hot ? 255 : 160));
            if (keys(this) && !hot) p.ring(0, 0, w, h, Math.min(w, h) / 2.0, 2, white(200));
            p.done();
        }
    }

    /** One setting on the bar at the bottom: an icon, its name, and how it is set. As a switch it goes on and off, otherwise it opens something. */
    static class Cell extends JToggleButton {
        private final Icon icon;
        private final boolean turns;
        String value = "";
        private float knob;

        Cell(Icon icon, String name, boolean turns, boolean on, Runnable act) {
            super(name, on);
            this.icon = icon;
            this.turns = turns;
            knob = on ? 1 : 0;
            plain(this);
            Timer t = new Timer(15, null);
            t.addActionListener(e -> {
                float to = isSelected() ? 1 : 0;
                knob += (to - knob) * 0.35f;
                if (Math.abs(to - knob) < 0.02f) {
                    knob = to;
                    t.stop();
                }
                repaint();
            });
            addActionListener(e -> {
                if (!turns) setSelected(false);
                else t.start();
                act.run();
            });
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Pen p = new Pen(g0);
            int w = getWidth(), h = getHeight();
            boolean on = isEnabled(), hot = on && getModel().isRollover();
            if (hot) p.round(0, 0, w, h, 14, white(16));
            boolean arrow = !turns && w >= 172; // on a narrow bar the words need the room
            face(p, icon, getText(), value, w, h, on, on && turns && isSelected(), turns ? 58 : arrow ? 34 : 4);
            if (turns) toggle(p, w - 50, h / 2.0 - 11, knob, on);
            else if (arrow) p.icon(Icon.NEXT, w - 20, h / 2.0, 16, white(!on ? 60 : hot ? 255 : 150));
            if (keys(this)) p.ring(0, 0, w, h, 14, 1, white(200));
            p.done();
        }
    }

    /** The left part of a setting: its icon in a soft square, and two lines. {@code taken} is what its switch or buttons need on the right. */
    static void face(Pen p, Icon icon, String name, String value, int w, int h, boolean on, boolean strong, int taken) {
        boolean tight = w < 205;
        double y = h / 2.0, s = tight ? 30 : 36, x = tight ? 4 : 8, tx = x + s + (tight ? 9 : 10), most = w - taken - tx;
        p.round(x, y - s / 2, s, s, s * 0.3, white(on ? 22 : 12));
        if (strong) p.lit(x, y - s / 2, s, s, s * 0.3, 0.9f, 0);
        p.icon(icon, x + s / 2, y, s / 2, strong ? INK : white(on ? 235 : 90));
        p.text(p.trim(name, MEDIUM, 14f, most), MEDIUM, 14f, tx, y - 2, on ? TEXT : white(110), 0);
        p.text(p.trim(value, BODY, 12.5f, most), BODY, 12.5f, tx, y + 14.5, white(on ? 170 : 90), 0);
    }

    /** The on/off switch; {@code t} is how far it is on. */
    static void toggle(Pen p, double x, double y, float t, boolean on) {
        p.round(x, y, 40, 22, 11, white(on ? 40 : 20));
        if (t > 0) p.round(x, y, 40, 22, 11, p.sunrise(x, 40, on ? t : 0.35f * t));
        p.round(x + 3 + 18 * t, y + 3, 16, 16, 8, white(on ? 255 : 120));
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
                p.g.setColor(new Color(0x12162C));
                p.g.fillRect(0, 0, p.px(getWidth()) + 1, p.px(getHeight()) + 1);
                for (int i = 0; i < lines.length; i++) p.text(lines[i], i == 0 ? MEDIUM : BODY, i == 0 ? 14.5f : 14f, 24, 40 + i * 23, i == 0 ? TEXT : MUTED, 0);
                p.done();
            }
        };
        int wide = 0;
        for (String l : lines) wide = Math.max(wide, wide(over, MEDIUM, 14.5f, l));
        Btn a = new Btn(yes, null, false, () -> {
            said[0] = true;
            w.dispose();
        }), b = new Btn(no, null, false, w::dispose), first = usual ? a : b;
        first.usual = true;
        Dimension x = a.getPreferredSize(), y = b.getPreferredSize();
        int fullW = Math.max(wide, x.width + y.width + 10) + 48, fullH = lines.length * 23 + 36 + 68;
        a.setBounds(fullW - 24 - x.width, fullH - 24 - x.height, x.width, x.height);
        b.setBounds(fullW - 24 - x.width - 10 - y.width, fullH - 24 - y.height, y.width, y.height);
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
        private final boolean party = party();
        private final int light = party ? 3 : light();
        private final BufferedImage strips = image("aurora.png"), bubble = image("bubbles.png");
        private final float[][] b = new float[8][];
        private final long start = System.nanoTime() - 1_000_000_000L;
        private final You you = You.find();
        private final Wear wear = new Wear();
        private int standX = 500, floorY = 330, sunX = 430, tall = 200; // in Swing's pixels, set by whoever puts something onto the bank
        private boolean calm, asleep;
        private int beat;

        // painted once for the size of the window, in real pixels
        private BufferedImage back, clouds, mirrored, front, soft, far;
        private int s, x, y, madeW, madeH, madeStand, madeFloor;

        /** A pane of dark glass: where it is, and how round its corners are. */
        record Glass(Rectangle at, int round) { }

        private List<Glass> glass = List.of();
        private final Map<Glass, BufferedImage> panes = new HashMap<>();

        Air() { this(false); }

        /** A still one is only painted into a picture. */
        Air(boolean still) {
            super(new BorderLayout());
            Random r = new Random(8); // oxygen's number in the periodic table
            for (int i = 0; i < b.length; i++) b[i] = new float[]{(i + r.nextFloat()) / b.length, 14 + r.nextFloat() * 14, r.nextFloat() * 1000};
            if (!still) new Timer(party ? 50 : 75, e -> {
                java.awt.Window w = SwingUtilities.getWindowAncestor(this);
                if (!asleep && isShowing() && w != null && w.isActive() && (!calm || ++beat % 3 == 0)) repaint(); // it rests while another window is in front
            }).start();
        }

        /** The last day of the year and the first one. */
        static boolean party() {
            String s = System.getProperty("oxygen.party");
            java.time.LocalDate d = java.time.LocalDate.now();
            return s != null ? s.equals("true") : d.getMonthValue() == 12 && d.getDayOfMonth() == 31 || d.getDayOfYear() == 1;
        }

        /** The time of day that is chosen for OXYGEN's menus in the game. */
        private static int light() {
            Integer i = Integer.getInteger("oxygen.light");
            if (i == null) try {
                i = Kit.Json.get(Kit.Json.parse(java.nio.file.Files.readString(Kit.MINECRAFT.resolve("config").resolve("oxygen.json"))), "look.sky") instanceof Number n ? n.intValue() : 0;
                int h = java.time.LocalTime.now().getHour();
                if (i == 4) i = h < 5 || h >= 20 ? 3 : h < 8 ? 0 : h < 17 ? 1 : 2; // by the clock
            } catch (IOException | RuntimeException e) {
                i = 0;
            }
            return i >= 0 && i < LIGHTS.length ? i : 0;
        }

        /** Moves less while there is real work to do. */
        void calm(boolean on) { calm = on; }

        /** Stands still, because a page covers all of it. */
        void sleep(boolean on) { asleep = on; }

        /** The whole view out of focus and darker, in real pixels: what is behind a page that covers the window. */
        BufferedImage softly(Pen p) {
            prepare(p); // nobody sees this panel now, so it would not do that by itself when the window gets larger
            if (far == null || far.getWidth() != madeW || far.getHeight() != madeH) {
                far = sheet(madeW, madeH, true);
                Graphics2D g = far.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.drawImage(soft, -COARSE, -COARSE, (soft.getWidth() + 2) * COARSE, (soft.getHeight() + 2) * COARSE, null); // its edges would fade to black
                g.setColor(night(120));
                g.fillRect(0, 0, madeW, madeH);
                g.dispose();
            }
            return far;
        }

        /** Where you stand and the sun comes up, from the corner of this panel. {@code tall} is the room above the bank, 0 for nobody there. */
        void place(int stand, int floor, int sun, int tall) {
            standX = stand;
            floorY = floor;
            sunX = sun;
            this.tall = tall;
        }

        /** Which panes lie on the landscape now. What is behind them shows through, but soft. */
        void glass(List<Glass> now) {
            if (now.equals(glass)) return;
            glass = List.copyOf(now);
            panes.keySet().retainAll(glass);
            repaint();
        }

        private static BufferedImage sheet(int w, int h, boolean solid) { return new BufferedImage(Math.max(1, w), Math.max(1, h), solid ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB_PRE); }

        private void prepare(Pen p) {
            int w = p.px(getWidth()), h = p.px(getHeight()), stand = p.atX(standX), floor = p.atY(floorY);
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
            blurred();
        }

        private static final int COARSE = 8, AIR = 28;

        /** The whole view very small and soft, for the glass. */
        private void blurred() {
            panes.clear();
            far = null;
            BufferedImage all = sheet(madeW, madeH, true);
            Graphics2D g = pen(all);
            g.drawImage(back, 0, 0, null);
            northernLights(g, 0);
            g.drawImage(clouds, x, y, null);
            g.drawImage(mirrored, x, y + (HORIZON + 2) * s, null);
            g.drawImage(front, 0, 0, null);
            g.dispose();
            for (int n = 2; n <= COARSE; n *= 2) {
                BufferedImage half = sheet((madeW + n - 1) / n, (madeH + n - 1) / n, true);
                g = half.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(all, 0, 0, half.getWidth(), half.getHeight(), null);
                g.dispose();
                all = half;
            }
            soft = all;
            int[] p = ((DataBufferInt) soft.getRaster().getDataBuffer()).getData(), q = new int[p.length];
            for (int i = 0; i < 3; i++) {
                smear(p, q, soft.getWidth(), soft.getHeight(), 1, soft.getWidth());
                smear(q, p, soft.getHeight(), soft.getWidth(), soft.getWidth(), 1);
            }
        }

        /** Every pixel becomes the average of its neighbors along one direction. */
        private static void smear(int[] from, int[] to, int n, int rows, int step, int row) {
            int r = 2;
            for (int j = 0; j < rows; j++) {
                for (int i = 0; i < n; i++) {
                    int a = 0, b = 0, c = 0;
                    for (int q = -r; q <= r; q++) {
                        int v = from[j * row + Math.clamp(i + q, 0, n - 1) * step];
                        a += v >> 16 & 255;
                        b += v >> 8 & 255;
                        c += v & 255;
                    }
                    int w = 2 * r + 1;
                    to[j * row + i * step] = a / w << 16 | b / w << 8 | c / w;
                }
            }
        }

        private BufferedImage pane(Glass q, Pen p) {
            int x0 = p.atX(q.at.x), y0 = p.atY(q.at.y), w = p.atX(q.at.x + q.at.width) - x0, h = p.atY(q.at.y + q.at.height) - y0, m = p.px(AIR);
            double r = Math.min(q.round * p.k, Math.min(w, h) / 2.0);
            BufferedImage out = sheet(w + 2 * m, h + 2 * m, false), body = sheet(w, h, true);
            int[] o = ((DataBufferInt) out.getRaster().getDataBuffer()).getData();
            double drop = 6 * p.k, wide = 13 * p.k;
            for (int j = 0; j < out.getHeight(); j++) for (int i = 0; i < out.getWidth(); i++) { // its shadow
                double qx = Math.abs(i + 0.5 - m - w / 2.0) - (w / 2.0 - r), qy = Math.abs(j + 0.5 - m - drop - h / 2.0) - (h / 2.0 - r);
                double far = Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0) - r;
                if (far > 0) o[j * out.getWidth() + i] = (int) (92 * Math.exp(-(far / wide) * (far / wide)) * Math.min(1, (m - far) / m)) << 24;
                else o[j * out.getWidth() + i] = 92 << 24;
            }
            Graphics2D g = body.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(soft, -x0, -y0, soft.getWidth() * COARSE, soft.getHeight() * COARSE, null);
            g.setColor(night(176));
            g.fillRect(0, 0, w, h);
            g.setPaint(new GradientPaint(0, 0, white(14), 0, Math.min(h, p.px(160)), white(0)));
            g.fillRect(0, 0, w, h);
            g.dispose();
            Pen t = new Pen(out.createGraphics());
            t.g.setPaint(new TexturePaint(body, new Rectangle(m, m, w, h)));
            t.g.fill(new RoundRectangle2D.Double(m, m, w, h, 2 * r, 2 * r));
            t.g.setPaint(new GradientPaint(0, m, white(62), 0, m + h, white(30)));
            t.g.setStroke(new BasicStroke(p.thin));
            t.g.draw(new RoundRectangle2D.Double(m + p.thin / 2.0, m + p.thin / 2.0, w - p.thin, h - p.thin, 2 * r - p.thin, 2 * r - p.thin));
            t.done();
            return out;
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

        private static final Color[] SPARKS = {GOLD, CORAL, ROSE, MINT, new Color(0x7CD7FF), new Color(0xC7A6FF), new Color(0xFFF3D0)};
        private static final float EVERY = 0.5f;

        /** For New Year: a light goes up from the lake, flies apart into bright streaks, and they sink and go out. All of it follows from the time, so nothing is kept. */
        private void fireworks(Graphics2D g, float time) {
            int now = (int) (time / EVERY), water = y + (HORIZON + 2) * s;
            for (int i = now; i > now - 8 && i >= 0; i--) {
                Random r = new Random(i * 7919L + 17);
                r.nextInt();
                float age = time - i * EVERY, up = 0.7f + 0.4f * r.nextFloat(), side = 0.03f + 0.35f * r.nextFloat();
                float cx = madeW * (i % 5 == 4 ? 0.40f + 0.2f * r.nextFloat() : i % 2 == 0 ? side : 1 - side), cy = water * (0.13f + 0.45f * r.nextFloat()), size = (40 + 38 * r.nextFloat()) * s;
                Color a = SPARKS[r.nextInt(SPARKS.length)], b = SPARKS[r.nextInt(SPARKS.length)];
                if (age < up) {
                    float e = 1 - (1 - age / up) * (1 - age / up);
                    for (int j = 0; j < 8; j++) spark(g, cx + (j % 3 == 1 ? s : 0), water - (water - cy) * e + 3 * j * s, j < 3 ? 2 * s : s, SPARKS[6], 1 - j / 8f, water);
                    continue;
                }
                float t = (age - up) / 2.6f;
                if (t > 1) continue;
                float glow = 0.42f * (1 - t) * (1 - t);
                for (int half = 0; half < 2; half++) { // it lights up the sky, and a little the lake
                    float gy = half == 0 ? cy : 2 * water - cy, wide = size * 1.8f;
                    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, half == 0 ? glow : glow * 0.4f));
                    g.setPaint(new RadialGradientPaint(cx, gy, wide, new float[]{0, 1}, new Color[]{a, new Color(a.getRed(), a.getGreen(), a.getBlue(), 0)}));
                    if (half == 0) g.fillRect((int) (cx - wide), (int) (gy - wide), (int) (2 * wide), (int) Math.min(2 * wide, water - gy + wide));
                    else g.fillRect((int) (cx - wide), water, (int) (2 * wide), (int) Math.max(0, gy + wide - water));
                }
                if (t < 0.05f) spark(g, cx - 4 * s, cy - 4 * s, 8 * s, Color.WHITE, 0.95f, water);
                int n = 16 + r.nextInt(7);
                for (int j = 0; j < 2 * n; j++) { // long streaks, and shorter ones between them
                    boolean inner = j >= n;
                    double way = 2 * Math.PI * (j % n + (inner ? 0.5 : 0)) / n;
                    float far = size * (inner ? 0.62f : 0.88f + 0.12f * r.nextFloat()), shine = t < 0.55f ? 1 : (1 - t) / 0.45f, dx = (float) Math.cos(way), dy = (float) Math.sin(way);
                    int parts = 9;
                    for (int q = 0; q < parts; q++) {
                        float u = Math.max(0, t - q * 0.034f), flown = (float) (1 - Math.pow(1 - u, 2.8)), light = shine * (1 - 0.85f * q / parts);
                        if (t > 0.5f && ((int) (time * 10) + j + q) % 3 == 0) light *= 0.2f;
                        spark(g, cx + dx * far * flown, cy + dy * far * flown + 36 * s * u * u, q < 3 && t < 0.7f ? 2 * s : s, q == 0 && t < 0.4f ? Color.WHITE : inner ? b : a, light, water);
                    }
                }
            }
            g.setComposite(AlphaComposite.SrcOver);
        }

        /** One square of light, on the squares of the landscape, and the lake shows it weakly. */
        private void spark(Graphics2D g, float px, float py, int size, Color c, float a, int water) {
            int qx = Math.floorDiv((int) px - x, s) * s + x, qy = Math.floorDiv((int) py - y, s) * s + y;
            if (a <= 0.02f || qy + size > water) return;
            g.setColor(c);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1, a)));
            g.fillRect(qx, qy, size, size);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1, a) * 0.26f));
            g.fillRect(qx, 2 * water - qy - size, size, size);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Pen p = new Pen(g0);
            prepare(p);
            Graphics2D g = p.g;
            float time = (System.nanoTime() - start) / 1e9f;
            g.drawImage(back, 0, 0, null);
            northernLights(g, time);
            if (party) fireworks(g, time);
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
                wear.look();
                int n = Math.max(1, (int) Math.round(Math.clamp(Math.min((int) (tall / (33 + wear.up())), 4 + tall / 100), 1, 9) * p.k));
                g.setColor(new Color(4, 6, 15, 110));
                g.fillRect(madeStand - 6 * n, madeFloor - n / 3, 12 * n, n * 2 / 3);
                double turn = 0.38 + 0.12 * Math.sin(time * 0.6);
                wear.behind(g, madeStand, madeFloor, n, turn, time);
                you.draw(g, madeStand, madeFloor, n, turn);
                wear.front(g, madeStand, madeFloor, n, turn, time);
            }
            for (Glass q : glass) g.drawImage(panes.computeIfAbsent(q, z -> pane(z, p)), p.atX(q.at.x) - p.px(AIR), p.atY(q.at.y) - p.px(AIR), null);
            p.done();
        }

        /** Breathes, blinks and looks around a little. */
        private void explorer(Pen p, float time) {
            int n = Math.max(1, (int) Math.round(Math.clamp(Math.min(tall / 44, 2 + tall / 100), 1, 6) * p.k)), w = EXPLORER.getWidth(), up = Math.sin(time * 2.1) > 0.35 ? 1 : 0, legs = 34;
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
