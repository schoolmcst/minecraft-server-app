package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.ui.Skin;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Your own crosshair instead of the game's plus sign. */
public final class Crosshair {
	private Crosshair() { }

	public static final String[] SHAPES = {"Cross", "Dot", "Cross + dot", "Ring", "Corners", "Arrow", "X"};

	public static boolean on() { return Config.bool("cross.on", false); }

	public static HudElement replace(HudElement original) {
		return g -> {
			Minecraft mc = Minecraft.getInstance();
			if (!on() || mc.player == null || mc.player.isSpectator()) {
				original.extractRenderState(g);
				return;
			}
			if (!mc.options.getCameraType().isFirstPerson()) return;
			int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
			draw(g, cx, cy, 1);
			float ready = mc.player.getAttackStrengthScale(0f);
			if (Config.bool("cross.cooldown", true) && ready < 1f) {
				g.fill(cx - 8, cy + 12, cx + 8, cy + 13, 0x80000000);
				g.fill(cx - 8, cy + 12, cx - 8 + Math.round(16 * ready), cy + 13, color());
			}
		};
	}

	static int color() { return Skin.ACCENTS[Math.floorMod(Config.integer("cross.color", 7), Skin.ACCENTS.length)]; }

	/** Draws the crosshair around a point, {@code zoom} times larger than in the game. */
	public static void draw(GuiGraphicsExtractor g, int cx, int cy, int zoom) {
		int size = Config.integer("cross.size", 4), gap = Config.integer("cross.gap", 2), thick = Config.integer("cross.thick", 1);
		int shape = Math.floorMod(Config.integer("cross.shape", 0), SHAPES.length);
		boolean outline = Config.bool("cross.outline", true);
		if (outline) shape(g, cx, cy, zoom, shape, size, gap, thick, 1, 0xB0000000);
		shape(g, cx, cy, zoom, shape, size, gap, thick, 0, color());
	}

	private static void shape(GuiGraphicsExtractor g, int cx, int cy, int z, int shape, int s, int gap, int t, int grow, int c) {
		int a = -(t / 2), b = a + t;
		switch (shape) {
			case 0 -> cross(g, cx, cy, z, s, gap, a, b, grow, c);
			case 1 -> px(g, cx, cy, z, a - 0, a - 0, b + 1, b + 1, grow, c);
			case 2 -> {
				cross(g, cx, cy, z, s, Math.max(gap, 2), a, b, grow, c);
				px(g, cx, cy, z, a, a, b, b, grow, c);
			}
			case 3 -> {
				int r = gap + s;
				for (int y = -r; y <= r; y++) {
					for (int x = -r; x <= r; x++) {
						double d = Math.sqrt(x * x + y * y);
						if (Math.abs(d - (r - t / 2.0 + 0.5)) <= t / 2.0 + 0.1) px(g, cx, cy, z, x, y, x + 1, y + 1, grow, c);
					}
				}
			}
			case 4 -> {
				int r = gap + s;
				for (int sx = -1; sx <= 1; sx += 2) {
					for (int sy = -1; sy <= 1; sy += 2) {
						int x0 = sx < 0 ? -r : r - s + 1, y0 = sy < 0 ? -r : r - t + 1;
						px(g, cx, cy, z, x0, y0, x0 + s, y0 + t, grow, c);
						int x1 = sx < 0 ? -r : r - t + 1, y1 = sy < 0 ? -r : r - s + 1;
						px(g, cx, cy, z, x1, y1, x1 + t, y1 + s, grow, c);
					}
				}
			}
			case 5 -> {
				for (int i = 0; i < s + 1; i++) {
					px(g, cx, cy, z, -i + a, i, -i + b, i + 1, grow, c);
					px(g, cx, cy, z, i + a, i, i + b, i + 1, grow, c);
				}
			}
			default -> {
				for (int i = gap; i < gap + s; i++) {
					px(g, cx, cy, z, i + a, i + a, i + b, i + b, grow, c);
					px(g, cx, cy, z, -i + a, i + a, -i + b, i + b, grow, c);
					px(g, cx, cy, z, i + a, -i + a, i + b, -i + b, grow, c);
					px(g, cx, cy, z, -i + a, -i + a, -i + b, -i + b, grow, c);
				}
			}
		}
	}

	private static void cross(GuiGraphicsExtractor g, int cx, int cy, int z, int s, int gap, int a, int b, int grow, int c) {
		if (gap == 0) {
			px(g, cx, cy, z, a - s, a, b + s, b, grow, c);
			px(g, cx, cy, z, a, a - s, b, b + s, grow, c);
			return;
		}
		px(g, cx, cy, z, a - gap - s + 1, a, a - gap + 1, b, grow, c);
		px(g, cx, cy, z, b + gap - 1, a, b + gap + s - 1, b, grow, c);
		px(g, cx, cy, z, a, a - gap - s + 1, b, a - gap + 1, grow, c);
		px(g, cx, cy, z, a, b + gap - 1, b, b + gap + s - 1, grow, c);
	}

	private static void px(GuiGraphicsExtractor g, int cx, int cy, int z, int x0, int y0, int x1, int y1, int grow, int c) {
		int e = grow * (z > 1 ? z / 2 : 1);
		g.fill(cx + x0 * z - e, cy + y0 * z - e, cx + x1 * z + e, cy + y1 * z + e, c);
	}
}
