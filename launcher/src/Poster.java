// The picture of a year: you on the bank of the lake, how long you played in large letters, six things worth telling, and the months.

import java.awt.*;
import java.awt.image.BufferedImage;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class Poster {
    private Poster() { }

    static final int W = 800, H = 450, LARGE = 1920;
    private static final int LEFT = 268, WIDE = 500, GAP = 8, TILE_W = (WIDE - 2 * GAP) / 3, TILE_H = 78, UP = 161, MONTHS = UP + 2 * (TILE_H + GAP);

    private record Fact(Look.Icon icon, String photo, String about, String value, String more) { }

    private static List<Fact> facts(Year y) {
        List<Fact> f = new ArrayList<>();
        if (!y.places.isEmpty()) {
            Year.Place p = y.places.get(0);
            f.add(new Fact(p.server() ? Look.Icon.RACK : Look.Icon.GLOBE, p.icon(), "Most played", p.name(), Year.span(p.seconds(), true)));
        }
        if (y.best != null) f.add(new Fact(Look.Icon.CLOCK, null, "Biggest day", DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH).format(y.best), Year.span(y.most, true)));
        if (y.deaths > 0) f.add(new Fact(Look.Icon.HEART, null, "Deaths", Servers.grouped(y.deaths), y.kills < 2 ? "Not bad" : Character.isUpperCase(y.killer.charAt(0)) ? y.killer + ": " + y.kills + " times" : "Mostly " + y.killer));
        if (y.walked >= 1000) f.add(new Fact(Look.Icon.BOOT, null, "On the move", Servers.grouped(y.walked / 1000) + " km", y.walked >= 84_400 ? y.walked / 42_195 + " marathons" : "In your worlds"));
        if (y.mined >= 100) f.add(new Fact(Look.Icon.PICKAXE, null, "Blocks mined", Servers.grouped(y.mined), y.block == null ? "In your worlds" : "Mostly " + y.block));
        if (y.streak >= 3) f.add(new Fact(Look.Icon.BOLT, null, "Longest streak", y.streak + " days", "One after the other"));
        int hour = 0;
        for (int i = 1; i < 24; i++) if (y.hours[i] > y.hours[hour]) hour = i;
        f.add(new Fact(Look.Icon.SUN, null, "Favorite time", (hour % 12 == 0 ? 12 : hour % 12) + (hour < 12 ? " AM" : " PM"), "That's when you play"));
        if (y.advancements > 0) f.add(new Fact(Look.Icon.STAR, null, "Advancements", Servers.grouped(y.advancements), y.advancements == 1 ? "The first one" : "New ones"));
        if (y.pictures > 0) f.add(new Fact(Look.Icon.PHOTO, null, "Screenshots", Servers.grouped(y.pictures), "Under Pictures"));
        return f.subList(0, Math.min(6, f.size()));
    }

    /** {@code wide} is how many pixels it gets from left to right. {@code then} runs when a picture on it has arrived, and it should be drawn again. */
    static BufferedImage draw(Year y, int wide, Runnable then) {
        double k = wide / (double) W;
        BufferedImage out = new BufferedImage(wide, (int) Math.round(H * k), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.scale(k, k);
        List<Fact> facts = facts(y);
        List<Look.Air.Glass> glass = new ArrayList<>();
        for (int i = 0; i < facts.size(); i++) glass.add(new Look.Air.Glass(new Rectangle(x(i), y(i), TILE_W, TILE_H), 14));
        glass.add(new Look.Air.Glass(new Rectangle(LEFT, MONTHS, WIDE, 86), 14));
        Look.Air air = new Look.Air(true);
        air.setSize(W, H);
        air.place(134, 372, 212, 216);
        air.glass(glass);
        air.paintComponent(g);

        Look.Pen p = new Look.Pen(g);
        p.g.setPaint(new GradientPaint(0, 0, new Color(14, 8, 34, 150), 0, p.px(130), new Color(14, 8, 34, 0)));
        p.g.fillRect(0, 0, wide, p.px(130));
        String name = y.player == null ? "Your" : y.player + (y.player.endsWith("s") ? "'" : "'s");
        float size = name.length() > 12 ? 24f : 29f;
        shadowed(p, name + " " + y.year, Look.BOLD, size, 30, 52, Look.TEXT);
        shadowed(p, "in Minecraft", Look.MEDIUM, 16f, 31, 75, Look.white(230));

        String[] big = Year.span(y.seconds, false).split(" ");
        double x = LEFT, w = 0;
        for (int i = 0; i < 2; i++) { // the pixel letters stand in the landscape, so they have a thick dark edge like the name
            String s = big[i].toUpperCase(Locale.ROOT);
            float high = i == 0 ? 70 : 40;
            w = p.wide(Look.CHUNKY, high, s);
            int d = Math.max(1, (int) Math.round(high * p.k / 10 / 2)), base = p.atY(111), at = p.atX(x);
            p.g.setFont(Look.CHUNKY.deriveFont(10f * Math.max(1, Math.round(high * p.k / 10))));
            p.g.setColor(new Color(0x1C0C22));
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 4; b++) p.g.drawString(s, at + a * d, base + b * d);
            p.g.setPaint(i == 0 ? p.sunrise(x, w, 1f) : Look.TEXT);
            p.g.drawString(s, at, base);
            x += w + 18;
        }
        shadowed(p, "on " + y.days + (y.days == 1 ? " day" : " days"), Look.MEDIUM, 16f, LEFT + 1, 147, Look.white(240));

        for (int i = 0; i < facts.size(); i++) {
            Fact f = facts.get(i);
            double fx = x(i) + 14, fy = y(i);
            boolean photo = f.photo != null && Pictures.get(f.photo, p.px(24), then) != null;
            if (photo) p.photo(f.photo, x(i) + TILE_W - 36, fy + 12, 24, f.icon, then);
            else p.icon(f.icon, x(i) + TILE_W - 21, fy + 19, 16, Look.white(170));
            p.text(f.about, Look.BODY, 11.5f, fx, fy + 23, Look.white(180), 0);
            p.text(p.trim(f.value, Look.BOLD, 18f, TILE_W - (photo ? 54 : 26)), Look.BOLD, 18f, fx, fy + 46, Look.TEXT, 0);
            p.text(p.trim(f.more, Look.BODY, 11.5f, TILE_W - 26), Look.BODY, 11.5f, fx, fy + 64, Look.white(205), 0);
        }

        long most = 1;
        int top = 0;
        for (int i = 0; i < 12; i++) if (y.months[i] > most) most = y.months[top = i];
        double step = (WIDE - 28) / 12.0;
        for (int i = 0; i < 12; i++) {
            double high = Math.max(3, 50.0 * y.months[i] / most), bx = LEFT + 14 + i * step + 5;
            p.round(bx, MONTHS + 62 - high, step - 10, high, 4, i == top ? p.sunrise(bx, step - 10, 1f) : Look.white(y.months[i] == 0 ? 36 : 104));
            p.text("JFMAMJJASOND".substring(i, i + 1), Look.MEDIUM, 10.5f, bx + (step - 10) / 2, MONTHS + 77, Look.white(i == top ? 255 : 170), 0.5);
        }
        p.picture(Look.WORDMARK, W - 74, 14, 1);
        p.text("Not an official Minecraft product", Look.BODY, 8.5f, W - 14, H - 9, Look.white(150), 1);
        p.done();
        g.dispose();
        return out;
    }

    /** Gets the pictures on the large one, so that they are there when somebody copies or saves it. */
    static void ahead(Year y) {
        for (Fact f : facts(y)) if (f.photo != null) Pictures.get(f.photo, (int) Math.round(24.0 * LARGE / W), () -> { });
    }

    private static int x(int i) { return LEFT + i % 3 * (TILE_W + GAP); }

    private static int y(int i) { return UP + i / 3 * (TILE_H + GAP); }

    /** Smooth letters on the landscape need a soft edge to be readable. */
    private static void shadowed(Look.Pen p, String s, Font f, float size, double x, double base, Color c) {
        for (double[] d : new double[][]{{0, 1.5}, {1, 1}, {-1, 1}, {0, 2.5}}) p.text(s, f, size, x + d[0], base + d[1], new Color(14, 6, 30, 90), 0);
        p.text(s, f, size, x, base, c, 0);
    }
}
