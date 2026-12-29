// The player's own character on the bank, turned a little to the side. OXYGEN's menu in the game leaves a copy of the skin in
// .minecraft/oxygen; until it has been there once, the explorer stands here.

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;

final class You {
    /** One part of the body: where it is, how large, and where its front and its left side are on the skin and on the layer above it. */
    private record Part(double x0, int y0, int wide, int high, int deep, int frontU, int frontV, int overU, int overV) { }

    private final BufferedImage skin;
    private final List<Part> parts; // from far to near

    private You(BufferedImage skin, boolean slim) {
        this.skin = skin;
        boolean old = skin.getHeight() < 64; // skins from before 2014 have only one arm and one leg
        int w = slim ? 3 : 4;
        parts = List.of(
                new Part(-4 - w, 12, w, 12, 4, 44, 20, 44, old ? -1 : 36), // right arm
                new Part(-4, 0, 4, 12, 4, 4, 20, 4, old ? -1 : 36), new Part(0, 0, 4, 12, 4, old ? 4 : 20, old ? 20 : 52, 4, old ? -1 : 52), // legs
                new Part(-4, 12, 8, 12, 4, 20, 20, 20, old ? -1 : 36), new Part(-4, 24, 8, 8, 8, 8, 8, 40, 8), // body and head
                new Part(4, 12, w, 12, 4, old ? 44 : 36, old ? 20 : 52, 52, old ? -1 : 52)); // left arm
    }

    /** Null if the game hasn't left a skin yet. */
    static You find() {
        for (boolean slim : new boolean[]{false, true}) {
            Path f = Kit.MINECRAFT.resolve("oxygen").resolve(slim ? "you-slim.png" : "you.png");
            if (!Files.exists(f)) continue;
            try {
                BufferedImage i = ImageIO.read(f.toFile());
                if (i != null && i.getWidth() == 64 && i.getHeight() >= 32) return new You(i, slim);
            } catch (Exception ignored) { } // then the explorer
        }
        return null;
    }

    /** With the feet at x, floor; {@code n} is how large a pixel of the skin becomes. */
    void draw(Graphics2D g, int x, int floor, int n, double turn) {
        double c = Math.cos(turn) * n, s = Math.sin(turn) * n;
        for (Part p : parts) {
            double front = p.x0 * c - p.deep / 2.0 * s, side = (p.x0 + p.wide) * c - p.deep / 2.0 * s;
            int top = floor - (p.y0 + p.high) * n;
            face(g, x + side, s, top, p.deep, p.high, n, p.frontU + p.wide, p.frontV, 0.70f, false);
            face(g, x + front, c, top, p.wide, p.high, n, p.frontU, p.frontV, 1f, false);
            if (p.overV < 0) continue;
            face(g, x + side, s, top, p.deep, p.high, n, p.overU + p.wide, p.overV, 0.70f, true);
            face(g, x + front, c, top, p.wide, p.high, n, p.overU, p.overV, 1f, true);
        }
    }

    private void face(Graphics2D g, double x, double step, int top, int wide, int high, int n, int u, int v, float light, boolean over) {
        for (int i = 0; i < wide; i++) {
            int a = (int) Math.round(x + i * step), b = (int) Math.round(x + (i + 1) * step);
            if (b <= a) continue;
            for (int j = 0; j < high; j++) {
                int p = skin.getRGB(u + i, v + j);
                if (over && p >>> 24 < 128) continue;
                g.setColor(new Color(Math.round((p >> 16 & 255) * light), Math.round((p >> 8 & 255) * light), Math.round((p & 255) * light)));
                g.fillRect(a, top + j * n, b - a, n);
            }
        }
    }
}
