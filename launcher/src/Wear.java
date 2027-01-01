// What the player wears in the game, on the character on the bank: hat, pet, wings, what flies around them and what lies under their feet. The
// models and the pictures are the game's own (tools/wear.py, cloth.py, aura.py); which ones are worn stands in the settings of OXYGEN's menu in the game.

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Wear {
    /** Corners as in the game's models: a sixteenth of a block, y goes down, 0, 0, 0 is the neck (of a pet its middle), and the face looks to -z. */
    private record Box(double x0, double y0, double z0, double x1, double y1, double z1, int color, String how) {
        Box at(double x, double y, double z) { return new Box(x0 + x, y0 + y, z0 + z, x1 + x, y1 + y, z1 + z, color, how); }

        Box sized(double s, double x, double y, double z) { return new Box(x + (x0 - x) * s, y + (y0 - y) * s, z + (z0 - z) * s, x + (x1 - x) * s, y + (y1 - y) * s, z + (z1 - z) * s, color, how); }
    }

    private static final Path SETTINGS = Kit.MINECRAFT.resolve("config").resolve("oxygen.json");
    private static Map<String, List<Box>> things;

    private List<Box> hat = List.of(), pet = List.of();
    private String around = "", below = "";
    private BufferedImage wing, ground;
    private FileTime seen;
    private long asked;

    /** Looks now and then whether something else is worn. */
    void look() {
        long now = System.nanoTime();
        if (asked != 0 && now - asked < 2_000_000_000L) return;
        asked = now;
        try {
            FileTime t = Files.getLastModifiedTime(SETTINGS);
            if (t.equals(seen)) return;
            seen = t;
            Object all = Kit.Json.parse(Files.readString(SETTINGS));
            hat = thing("hats", name(all, "wear.hat"));
            pet = thing("pets", name(all, "wear.pet"));
            around = name(all, "wear.extra");
            String file = "wings_" + around + ".png";
            wing = around.isEmpty() || Wear.class.getResource("/" + file) == null ? null : Look.image(file);
            below = name(all, "wear.aura");
            ground = below.isEmpty() || Wear.class.getResource("/aura_" + below + ".png") == null ? null : Look.image("aura_" + below + ".png");
        } catch (IOException | RuntimeException e) { // not there yet, or just being written
            seen = null;
        }
    }

    private static String name(Object all, String key) { return Kit.Json.get(all, key) instanceof String s && s.matches("[a-z0-9]{1,24}") ? s : ""; }

    private static List<Box> thing(String kind, String id) throws IOException {
        if (things == null) {
            Map<String, List<Box>> m = new HashMap<>();
            try (InputStream in = Wear.class.getResourceAsStream("/wear.json")) {
                Object all = Kit.Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                for (String k : new String[]{"hats", "pets"}) for (Object t : (List<?>) Kit.Json.get(all, k)) {
                    List<Box> boxes = new ArrayList<>();
                    for (Object o : (List<?>) Kit.Json.get(t, "boxes")) {
                        List<?> b = (List<?>) o;
                        double[] v = new double[6];
                        for (int i = 0; i < 6; i++) v[i] = ((Number) b.get(i)).doubleValue();
                        String c = ((String) b.get(6)).substring(1);
                        boxes.add(new Box(v[0], v[1], v[2], v[3], v[4], v[5], (int) Long.parseLong(c.length() == 8 ? c : "FF" + c, 16), (String) b.get(7)));
                    }
                    m.put(k + "/" + Kit.Json.get(t, "id"), boxes);
                }
            }
            things = m;
        }
        return things.getOrDefault(kind + "/" + id, List.of());
    }

    /** How far the hat goes up above the head, in pixels of the skin. */
    double up() {
        double top = around.equals("halo") ? -12.3 : -8;
        for (Box b : hat) top = Math.min(top, b.y0);
        return -8 - top;
    }

    // ---------------------------------------------------------------- drawing: the same slanted view as You has

    private Graphics2D g;
    private double c, s, x, floor, n;

    private void begin(Graphics2D g, int x, int floor, int n, double turn) {
        this.g = g;
        this.x = x;
        this.floor = floor;
        this.n = n;
        c = Math.cos(turn);
        s = Math.sin(turn);
    }

    private int px(double at, double z) { return (int) Math.round(x + (at * c + z * s) * n); }

    private int py(double y) { return (int) Math.round(floor - (24 - y) * n); }

    /** How far away something is; 0 is the middle of the character. */
    private double far(Box b) { return (b.z0 + b.z1) / 2 * c - (b.x0 + b.x1) / 2 * s; }

    /** Everything that the character stands in front of. */
    void behind(Graphics2D g, int x, int floor, int n, double turn, double time) {
        begin(g, x, floor, n, turn);
        aura(time);
        if (wing != null) wings(time);
        orbit(time, true);
        if (!pet.isEmpty()) draw(pet, time, -11.2 + 0.5 * Math.sin(time), -6.7 + 0.8 * Math.sin(time * 2.2), 1.6);
        draw(hat.stream().filter(b -> !before(b)).toList(), time, 0, 0, 0);
    }

    /** And what is in front of it. */
    void front(Graphics2D g, int x, int floor, int n, double turn, double time) {
        begin(g, x, floor, n, turn);
        draw(hat.stream().filter(this::before).toList(), time, 0, 0, 0);
        if (around.equals("halo")) {
            List<Box> all = new ArrayList<>();
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8, hx = 4.3 * Math.sin(a), hz = 4.3 * Math.cos(a), hy = -11.8 + 0.25 * Math.sin(time * 1.6);
                all.add(new Box(hx - 0.8, hy - 0.4, hz - 0.8, hx + 0.8, hy + 0.4, hz + 0.8, i % 2 == 0 ? 0xFFFFD98A : 0xFFFFCB59, "glow"));
            }
            draw(all, time, 0, 0, 0);
        }
        orbit(time, false);
    }

    /** Parts of a hat that are next to the back of the head are hidden by it. */
    private boolean before(Box b) { return far(b) < 0.5 || b.y1 <= -8; }

    /** How fast the two halves of its picture turn, in degrees in a second: the same as in the game (cosmetics/Aura.java). */
    private static final Map<String, double[]> SPEED = Map.of("runes", new double[]{14, -22}, "sunrise", new double[]{11, -20}, "ripples", new double[]{0, 12}, "blossoms", new double[]{10, -26},
            "snow", new double[]{13, -9}, "flames", new double[]{32, -55}, "galaxy", new double[]{-30, -14}, "hearts", new double[]{17, -27}, "storm", new double[]{0, 0});
    private static final int[] LAMPS = {0xFF6F5E, 0xFFC533, 0x6FE3A1, 0x7CC8FF, 0xB79BFF, 0xF0529C};

    /** What lies on the ground, seen from the side. */
    private void aura(double time) {
        if (ground == null && !below.equals("floor")) return;
        AffineTransform was = g.getTransform();
        Composite before = g.getComposite();
        Object how = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.translate(x, floor);
        g.scale(1, 0.30);
        double r = 17.6 * n;
        if (ground == null) {
            int beat = (int) Math.floor(time * 2.1);
            double one = 2 * r * 0.9 / 6;
            for (int i = 0; i < 36; i++) {
                int mix = (i * 7 + beat * 5 + i / 6 * (beat % 3 + 1)) * 31 >>> 2;
                g.setColor(new Color(LAMPS[mix % 6] | (mix / 6 % 3 == 0 ? 0xF0 : 0xA0) << 24, true));
                g.fill(new java.awt.geom.Rectangle2D.Double(-3 * one + i % 6 * one + one * 0.05, -3 * one + i / 6 * one + one * 0.05, one * 0.9, one * 0.9));
            }
        } else if (below.equals("ripples")) {
            for (int i = 0; i < 3; i++) {
                double p = (time * 0.42 + i / 3.0) % 1;
                half(0, 0, r * (0.12 + 0.88 * p), Math.pow(Math.sin(Math.PI * p), 0.8));
            }
            half(1, time * 12, r * 0.9, 0.7);
        } else if (below.equals("storm")) {
            int now = (int) Math.floor(time * 11);
            half(0, now * 73 % 360, r, 0.55 + 0.45 * Math.abs(Math.sin(now * 2.3)));
            half(1, -now * 119 % 360, r * 0.95, 0.45 + 0.55 * Math.abs(Math.sin(now * 1.4)));
        } else {
            double[] v = SPEED.getOrDefault(below, new double[]{12, -18});
            half(0, time * v[0], r, 0.95);
            half(1, time * v[1], r, 0.95);
        }
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, how == null ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : how);
        g.setComposite(before);
        g.setTransform(was);
    }

    /** One half of its picture, turned. */
    private void half(int i, double degrees, double r, double much) {
        int side = ground.getHeight();
        double k = 2 * r * 1.41422 / side;
        AffineTransform t = AffineTransform.getRotateInstance(Math.toRadians(degrees));
        t.scale(k, k);
        t.translate(-side / 2.0, -side / 2.0);
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.clamp(much, 0, 1)));
        g.drawImage(ground.getSubimage(i * side, 0, side, side), t, null);
    }

    private void wings(double time) {
        double open = Math.toRadians(30 + 12 * Math.sin(time * 1.8)), wide = 15.2 * Math.cos(open), deep = 15.2 * Math.sin(open);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        for (int side = -1; side <= 1; side += 2)
            g.drawImage(wing, px(side * 0.8, 2.2), py(-6.7), px(side * (0.8 + wide), 2.2 + deep), py(14.9), 0, 0, wing.getWidth(), wing.getHeight(), null);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
    }

    private void orbit(double time, boolean behind) {
        if (!around.equals("orbit")) return;
        for (int i = 0; i < 2; i++) {
            double a = time * 2.2 + i * Math.PI, ox = 9.9 * Math.cos(a), oy = -3.5 + 1.9 * Math.sin(a / 2 + i), oz = 9.9 * Math.sin(a);
            Box b = new Box(ox - 1.4, oy - 1.4, oz - 1.4, ox + 1.4, oy + 1.4, oz + 1.4, 0xFFFF6257, "glow");
            if (far(b) > 0 == behind) box(b);
        }
    }

    /** From far to near. */
    private void draw(List<Box> all, double time, double dx, double dy, double dz) {
        if (all.isEmpty()) return;
        List<Box> l = new ArrayList<>(all);
        l.sort((a, b) -> Double.compare(far(b), far(a)));
        double tail = all.stream().filter(b -> b.how.equals("tail")).mapToDouble(b -> b.z0).min().orElse(0);
        int i = 0;
        for (Box o : l) {
            Box b = o.at(dx, dy, dz);
            double mx = (b.x0 + b.x1) / 2, my = (b.y0 + b.y1) / 2, mz = (b.z0 + b.z1) / 2;
            switch (o.how) {
                case "spin" -> {
                    double a = time * 5.3, at = mx - dx, half = (b.x1 - b.x0) / 2, thin = (b.z1 - b.z0) / 2, hx = Math.abs(half * Math.cos(a)) + Math.abs(thin * Math.sin(a)), hz = Math.abs(half * Math.sin(a)) + Math.abs(thin * Math.cos(a));
                    double cx = dx + at * Math.cos(a), cz = dz + at * Math.sin(a);
                    box(new Box(cx - hx, b.y0, cz - hz, cx + hx, b.y1, cz + hz, b.color, ""));
                }
                case "tail" -> box(b.at(Math.sin(0.35 * Math.sin(time * 2.6)) * (mz - dz - tail), 0, 0));
                case "left", "right" -> turned(b, o.how.equals("left") ? b.x1 : b.x0, b.y0, (o.how.equals("left") ? 1 : -1) * (18 + 22 * Math.sin(time * 9) * (0.35 + 0.65 * Math.max(0, Math.sin(time * 0.9)))));
                case "sway" -> turned(b, mx, b.y0, 11 * Math.sin(time * 2.2 + i++ * 0.9));
                case "drop" -> {
                    double down = (time * 0.9 + i++ * 0.37) % 1;
                    box(b.sized(1 - 0.7 * down, mx, my, mz).at(0, 6 * down, 0));
                }
                case "flame" -> box(b.sized(0.8 + 0.25 * Math.sin(time * 18), dx, b.y0, dz));
                default -> box(b);
            }
        }
    }

    /** Turned in the picture, around this point. */
    private void turned(Box b, double ax, double ay, double degrees) {
        AffineTransform was = g.getTransform();
        g.rotate(Math.toRadians(degrees), px(ax, (b.z0 + b.z1) / 2), py(ay));
        box(b);
        g.setTransform(was);
    }

    /** What you see of a box: its front, and the side to the right. */
    private void box(Box b) {
        int top = py(b.y0), high = Math.max(1, py(b.y1) - top), x0 = px(b.x0, b.z0), x1 = px(b.x1, b.z0), x2 = px(b.x1, b.z1);
        g.setColor(new Color(b.color, true));
        if (x1 > x0) g.fillRect(x0, top, x1 - x0, high);
        float light = b.how.equals("glow") ? 0.92f : 0.70f;
        g.setColor(new Color(Math.round((b.color >> 16 & 255) * light), Math.round((b.color >> 8 & 255) * light), Math.round((b.color & 255) * light), b.color >>> 24));
        if (x2 > x1) g.fillRect(x1, top, x2 - x1, high);
    }
}
