package io.github.schoolmcst.oxygen.ui;

import com.mojang.blaze3d.platform.Window;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;

/**
 * The background of every OXYGEN menu: a lake between mountains, islands in the sky and northern lights, painted in squares by
 * tools/scene/pixel.py. A painted square is always a whole number of real pixels, so everything is sharp in every window. The main
 * menu adds the bank you stand on; the other menus show the same place darker, so that lists on it are easy to read.
 */
public final class Sky {
	private Sky() { }

	/** {@code high} and {@code low} say how strong the two curtains of northern lights are; tools/scene/pixel.py has the same numbers. */
	private enum Light {
		NIGHT("night", 0.95f, 0.85f, 0xFFDCEBFF), DAWN("dawn", 0.78f, 0.30f, 0xFFFFF6D2), DAY("day", 0, 0, 0xFFFFFFFF), DUSK("dusk", 0.36f, 0.10f, 0xFFFFE9B0);

		final float high, low;
		final int glint;
		final Identifier back, clouds, land, near, softFar, softNear;

		Light(String name, float high, float low, int glint) {
			this.high = high;
			this.low = low;
			this.glint = glint;
			back = picture("back_" + name);
			clouds = picture("clouds_" + name);
			land = picture("land_" + name);
			near = picture("near_" + name);
			softFar = picture("soft_far_" + name);
			softNear = picture("soft_near_" + name);
		}
	}

	private static Identifier picture(String name) { return Oxygen.id("textures/scene/" + name + ".png"); }

	/** The choices in Client, Look. */
	public static final List<String> TIMES = List.of("Daybreak", "Day", "Sunset", "Night", "My clock");
	private static final float[] CHOSEN = {6.4f, 12.5f, 18.6f, 23};
	/** Pairs of hours; in between, the light turns into the next one of {@link #NEXT}. */
	private static final float[] TURNS = {4.4f, 5.8f, 7f, 8.6f, 16.4f, 18f, 19.4f, 20.8f};
	private static final Light[] NEXT = {Light.DAWN, Light.DAY, Light.DUSK, Light.NIGHT};

	/** Sizes of the pictures in painted squares. The sun is in the middle of the far ones, you stand at STAND on row FLOOR of the near one. */
	private static final int W = 1010, H = 452, HORIZON = 236, NEAR_W = 1340, NEAR_H = 440, STAND = 800, FLOOR = 200;
	/** The strips of northern lights: a square of theirs is two painted ones, and they begin this far above the horizon. */
	private static final int STRIP_W = 505, STRIP_H = 100, STRIP_UP = 206, COLUMN = 5;
	private static final Identifier STRIPS = picture("aurora"), BUBBLES = picture("bubbles"), FADE = Oxygen.id("textures/gui/fade.png");
	/** What the landscape is darkened with. */
	private static final int DARK = 0xFF0A0D1C;

	private static final int STARS = 26, RISING = 9;
	private static final float[] SX = new float[STARS], SY = new float[STARS], SP = new float[STARS];
	private static final float[] BX = new float[RISING], BV = new float[RISING], BP = new float[RISING];
	private static final long START = System.nanoTime();

	static {
		Random r = new Random(8); // oxygen's number in the periodic table
		for (int i = 0; i < STARS; i++) {
			SX[i] = r.nextFloat() * W;
			SY[i] = r.nextFloat() * HORIZON * 0.55f;
			SP[i] = r.nextFloat() * 6.3f;
		}
		for (int i = 0; i < RISING; i++) {
			BX[i] = (i + r.nextFloat()) / RISING;
			BV[i] = 0.018f + r.nextFloat() * 0.022f;
			BP[i] = r.nextFloat() * 60;
		}
	}

	private static final Set<Identifier> shown = new HashSet<>();
	private static float testHour = -1;

	// this frame, in real pixels
	private static int width, height, s = 3; // s is how large one painted square is
	private static int x, y, nearX, nearY; // where the far pictures and the near one begin
	private static int shadeW = 1; // how far the darkness on the left reaches
	private static float dots = 1, time, part, lookX, lookY;
	private static Light now = Light.DAWN, next = Light.DAWN;
	private static long last;

	/** Only for the picture tests. */
	public static void pretendHour(float h) { testHour = h; }

	public static float hour() {
		if (testHour >= 0) return testHour;
		if (party()) return 23;
		int chosen = Math.floorMod(Config.integer("look.sky", 0), TIMES.size());
		if (chosen < CHOSEN.length) return CHOSEN[chosen];
		LocalTime t = LocalTime.now();
		return t.getHour() + t.getMinute() / 60f;
	}

	/** The background of all menus but the main one. */
	public static void draw(GuiGraphicsExtractor g, int w, int h) {
		Window win = Minecraft.getInstance().getWindow();
		start(g, Math.min(win.getWidth() / 480f, win.getHeight() / 270f), 0.5f * win.getWidth(), 0.55f * win.getHeight());
		paper(g, () -> {
			scene(g);
			g.fill(0, 0, width, height, Skin.alpha(DARK, 0.55f));
		});
		g.nextStratum();
	}

	/**
	 * The main menu. {@code unit} is one of its units in real pixels, the rest is given in these units: where the sun stands over the
	 * water, and where you stand. It is darker toward {@code left}, where the buttons are, and toward the bottom.
	 */
	public static void title(GuiGraphicsExtractor g, float unit, float sun, float horizon, float stand, float floor, float left) {
		start(g, unit, sun * unit, horizon * unit);
		int nx = nearX = Math.round(stand * unit + swayX()) - STAND * s, ny = nearY = Math.round(floor * unit + swayY()) - FLOOR * s;
		paper(g, () -> {
			scene(g);
			both(g, l -> l.near, nx, ny, NEAR_W, NEAR_H);
			if (ny + NEAR_H * s < height) g.fill(0, ny + NEAR_H * s, width, height, 0xFF0B0A14);
			int reach = shadeW = Math.round((left + 226) * unit);
			g.blit(GuiPipeline.TEXTURED, seen(FADE), 0, 0, 0f, 0f, reach, height, 256, 1, 256, 1, Skin.alpha(DARK, 0.66f));
			g.fillGradient(0, Math.round(height * 0.70f), width, height, Skin.alpha(DARK, 0), Skin.alpha(DARK, 0.52f));
		});
		g.nextStratum();
	}

	/** What lies behind a pane of glass on the main menu, softly; the pane is given in real pixels, with corners as round as {@code r}. */
	static void frost(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int r, float a) {
		int dark = Skin.alpha(DARK, 0.60f * a * (float) Math.pow(Math.clamp(1 - (x0 + x1) / 2f / Math.max(1, shadeW), 0f, 1f), 1.25));
		Ui.rows(y0, y1, r, (in, top, bottom) -> {
			for (int i = 0; i < (part > 0 ? 2 : 1); i++) {
				Light l = i == 0 ? now : next;
				int c = Skin.white(i == 0 ? a : a * part);
				piece(g, l.softFar, x, y, W, H, x0 + in, top, x1 - in, bottom, c);
				piece(g, l.softNear, nearX, nearY, NEAR_W, NEAR_H, x0 + in, top, x1 - in, bottom, c);
			}
			g.fill(x0 + in, top, x1 - in, bottom, dark);
		});
	}

	/** The part of a picture that lies between these edges. */
	private static void piece(GuiGraphicsExtractor g, Identifier tex, int px, int py, int w, int h, int ax, int ay, int bx, int by, int color) {
		ax = Math.max(ax, px);
		ay = Math.max(ay, py);
		bx = Math.min(bx, px + w * s);
		by = Math.min(by, py + h * s);
		if (bx > ax && by > ay) g.blit(GuiPipeline.TEXTURED, seen(tex), ax, ay, ax - px, ay - py, bx - ax, by - ay, bx - ax, by - ay, w * s, h * s, color);
	}

	/** How far the bank, and whoever stands on it, is moved by the mouse right now, in real pixels. */
	public static float swayX() { return -lookX * width * 0.010f; }

	public static float swayY() { return -lookY * height * 0.006f; }

	private static void start(GuiGraphicsExtractor g, float unit, float sunX, float horizon) {
		Window win = Minecraft.getInstance().getWindow();
		width = win.getWidth();
		height = win.getHeight();
		dots = win.getGuiScale();
		long t = System.nanoTime();
		time = (t - START) / 1e9f;
		float dt = Math.min(0.1f, (t - last) / 1e9f), ease = 1 - (float) Math.exp(-5 * dt);
		last = t;
		// the view follows the mouse a little, the bank more than what is far away
		lookX += (Math.clamp(g.mouseX() * dots / width * 2 - 1, -1f, 1f) - lookX) * ease;
		lookY += (Math.clamp(g.mouseY() * dots / height * 2 - 1, -1f, 1f) - lookY) * ease;
		float moveX = width * 0.004f, moveY = height * 0.003f;
		s = Math.max(1, Math.round(unit * 0.75f)); // three real pixels on a 1920 by 1080 screen, more where the pictures would not reach
		while (s < 40 && (W / 2 * s < Math.max(sunX, width - sunX) + moveX + 1 || HORIZON * s < horizon + moveY + 1 || (H - HORIZON) * s < height - horizon + moveY + 1)) s++;
		x = Math.round(sunX - lookX * moveX) - W / 2 * s;
		y = Math.round(horizon - lookY * moveY) - HORIZON * s;

		float h = hour();
		now = next = Light.NIGHT;
		part = 0;
		for (int i = 0; i < NEXT.length; i++) {
			if (h >= TURNS[i * 2 + 1]) now = NEXT[i];
			else if (h > TURNS[i * 2]) {
				float p = (h - TURNS[i * 2]) / (TURNS[i * 2 + 1] - TURNS[i * 2]);
				next = NEXT[i];
				part = p * p * (3 - 2 * p);
			}
		}
		if (part == 0) next = now;
	}

	// ---------------------------------------------------------------- the parts of the landscape, from far to near

	private static void scene(GuiGraphicsExtractor g) {
		both(g, l -> l.back, x, y, W, H);
		stars(g);
		northernLights(g);
		if (party()) fireworks(g);
		int drift = Math.floorMod(Math.round(time * 0.8f * s), W * s), water = y + (HORIZON + 2) * s;
		for (int i = -1; i < 1; i++) {
			int cx = x + drift + i * W * s;
			both(g, l -> l.clouds, cx, y, W, HORIZON);
			mirrored(g, now.clouds, cx, water, 0.20f * (1 - part));
			if (part > 0) mirrored(g, next.clouds, cx, water, 0.20f * part);
		}
		both(g, l -> l.land, x, y, W, HORIZON + 1);
		glitter(g);
		bubbles(g);
	}

	private static void stars(GuiGraphicsExtractor g) {
		float strong = Math.min(1, light(now.high, next.high) * 1.15f);
		if (strong < 0.05f) return;
		for (int i = 0; i < STARS; i++) {
			float a = (float) Math.sin(time * (0.5f + i % 5 * 0.13f) + SP[i]);
			if (a <= 0.2f) continue;
			int px = x + Math.round(SX[i]) * s, py = y + Math.round(SY[i]) * s, c = Skin.white(strong * a * a * (1 - SY[i] / HORIZON));
			dot(g, px, py, 1, c);
			if (a < 0.8f) continue;
			int soft = Skin.alpha(c, (a - 0.8f) * 3);
			dot(g, px - s, py, 1, soft);
			dot(g, px + s, py, 1, soft);
			dot(g, px, py - s, 1, soft);
			dot(g, px, py + s, 1, soft);
		}
	}

	/** Two strips in narrow columns, every one of which moves and glows a little differently from its neighbor; the lake shows them upside down. */
	private static void northernLights(GuiGraphicsExtractor g) {
		int cell = 2 * s, col = COLUMN * cell, water = y + (HORIZON + 2) * s;
		for (int c = 0; c < 2; c++) {
			float strong = c == 0 ? light(now.high, next.high) : light(now.low, next.low);
			if (strong < 0.02f) continue;
			int shift = Math.round(time * (c == 0 ? 0.7f : -0.5f) * cell), from = Math.floorDiv(shift - x, col), up = y + (HORIZON - STRIP_UP) * s;
			for (int j = from; x + j * col - shift < width; j++) {
				int px = x + j * col - shift, u = Math.floorMod(j * COLUMN, STRIP_W);
				int off = Math.round((3.2f * (float) Math.sin(j * 0.11f + time * 0.23f + c * 2) + 4 * (float) Math.sin(j * 0.043f - time * 0.16f + c)) * s);
				float a = strong * (0.80f + 0.20f * (float) Math.sin(j * 0.27f + time * 0.5f + c * 1.7f));
				g.blit(GuiPipeline.TEXTURED, seen(STRIPS), px, up + off, u, c * STRIP_H, col, STRIP_H * cell, COLUMN, STRIP_H, STRIP_W, 2 * STRIP_H, Skin.white(a));
				int top = 2 * water - (up + off + STRIP_H * cell);
				if (top < height) g.blit(GuiPipeline.TEXTURED, STRIPS, px, top, u, (c + 1) * STRIP_H, col, STRIP_H * cell, COLUMN, -STRIP_H, STRIP_W, 2 * STRIP_H, Skin.white(a * 0.30f));
			}
		}
	}

	private static Boolean testParty;
	private static LocalDate today;
	private static boolean newYear;

	/** Only for the picture tests. */
	public static void pretendParty(Boolean yes) { testParty = yes; }

	/** The last day of the year and the first one. */
	public static boolean party() {
		if (testParty != null) return testParty;
		LocalDate d = LocalDate.now();
		if (!d.equals(today)) {
			today = d;
			newYear = d.getMonthValue() == 12 && d.getDayOfMonth() == 31 || d.getDayOfYear() == 1;
		}
		return newYear;
	}

	private static final int[] SPARKS = {0xFFFFC533, 0xFFFF6F5E, 0xFFF0529C, 0xFF5CE08A, 0xFF7CD7FF, 0xFFC7A6FF, 0xFFFFF3D0};
	private static final float EVERY = 0.55f;

	/** For New Year: a light goes up from the lake, flies apart into bright streaks, and they sink and go out. All of it follows from the time, so nothing is kept. */
	private static void fireworks(GuiGraphicsExtractor g) {
		int first = (int) (time / EVERY), water = y + (HORIZON + 2) * s;
		for (int i = first; i > first - 7 && i >= 0; i--) {
			Random r = new Random(i * 7919L + 17);
			r.nextInt();
			float age = time - i * EVERY, up = 0.7f + 0.4f * r.nextFloat(), side = 0.03f + 0.40f * r.nextFloat();
			float cx = width * (i % 2 == 0 ? side : 1 - side), cy = water * (0.13f + 0.45f * r.nextFloat()), size = (40 + 38 * r.nextFloat()) * s;
			int a = SPARKS[r.nextInt(SPARKS.length)], b = SPARKS[r.nextInt(SPARKS.length)];
			if (age < up) {
				float e = 1 - (1 - age / up) * (1 - age / up);
				for (int j = 0; j < 7; j++) spark(g, cx + (j % 3 == 1 ? s : 0), water - (water - cy) * e + 3 * j * s, j < 3 ? 2 : 1, Skin.alpha(SPARKS[6], 1 - j / 7f), 0);
				continue;
			}
			float t = (age - up) / 2.6f;
			if (t > 1) continue;
			if (t < 0.05f) spark(g, cx - 4 * s, cy - 4 * s, 8, 0xF2FFFFFF, water);
			int n = 14 + r.nextInt(6);
			for (int j = 0; j < 2 * n; j++) { // long streaks, and shorter ones between them
				boolean inner = j >= n;
				double way = 2 * Math.PI * (j % n + (inner ? 0.5 : 0)) / n;
				float far = size * (inner ? 0.62f : 0.88f + 0.12f * r.nextFloat()), shine = t < 0.55f ? 1 : (1 - t) / 0.45f, dx = (float) Math.cos(way), dy = (float) Math.sin(way);
				for (int q = 0; q < 6; q++) {
					float u = Math.max(0, t - q * 0.045f), flown = (float) (1 - Math.pow(1 - u, 2.8)), light = shine * (1 - 0.85f * q / 6);
					if (t > 0.5f && ((int) (time * 10) + j + q) % 3 == 0) light *= 0.2f;
					if (light > 0.04f) spark(g, cx + dx * far * flown, cy + dy * far * flown + 36 * s * u * u, q < 3 && t < 0.7f ? 2 : 1, Skin.alpha(q == 0 && t < 0.4f ? 0xFFFFFFFF : inner ? b : a, light), q == 0 ? water : 0);
				}
			}
		}
	}

	/** One square of light, on the squares of the landscape; with {@code water} the lake shows it weakly. */
	private static void spark(GuiGraphicsExtractor g, float px, float py, int n, int c, int water) {
		int qx = Math.floorDiv((int) px - x, s) * s + x, qy = Math.floorDiv((int) py - y, s) * s + y;
		if (qy + n * s > y + (HORIZON + 2) * s) return;
		dot(g, qx, qy, n, c);
		if (water > 0) dot(g, qx, 2 * water - qy - n * s, n, Skin.alpha(c, 0.26f));
	}

	/** Short lines of light that come and go on the water below the sun. */
	private static void glitter(GuiGraphicsExtractor g) {
		int c = Skin.mix(now.glint, next.glint, part);
		for (int i = 0; i < 30; i++) {
			float beat = time * 0.9f + i * 0.37f, a = (float) Math.sin((beat % 1) * Math.PI);
			int turn = (int) beat * 31 + i * 17, deep = 3 + i * 3 + hash(turn) % 3;
			int wide = 2 + hash(turn + 7) % (3 + deep / 8), off = (hash(turn + 3) % 200 - 100) * (5 + deep / 3) / 100;
			g.fill(x + (W / 2 + off - wide) * s, y + (HORIZON + deep) * s, x + (W / 2 + off + wide) * s, y + (HORIZON + deep + 1) * s, Skin.alpha(c, 0.55f * a));
		}
	}

	private static int hash(int i) {
		i *= 0x9E3779B1;
		return (i ^ i >>> 15) >>> 8;
	}

	private static void bubbles(GuiGraphicsExtractor g) {
		for (int i = 0; i < RISING; i++) {
			int kind = i % 3, size = 16 * s;
			float way = height * 1.1f + 2 * size, gone = (time * BV[i] + BP[i]) * height % way;
			int py = Math.round(height + size - gone), px = Math.round(BX[i] * width + (float) Math.sin(time * 0.4f + BP[i]) * 7 * s);
			g.blit(GuiPipeline.TEXTURED, seen(BUBBLES), px, py, kind * 16, 0f, size, size, 16, 16, 48, 16, Skin.white(0.75f));
		}
	}

	// ---------------------------------------------------------------- pieces

	private static float light(float a, float b) { return a + (b - a) * part; }

	private static void dot(GuiGraphicsExtractor g, int px, int py, int n, int c) { g.fill(px, py, px + n * s, py + n * s, c); }

	/** Runs {@code r} with one unit being one real pixel of the window. */
	private static void paper(GuiGraphicsExtractor g, Runnable r) {
		g.pose().pushMatrix();
		g.pose().identity().scale(1 / dots);
		r.run();
		g.pose().popMatrix();
	}

	/** A picture in the light of the hour: while one light turns into the next, the next one lies over it. */
	private static void both(GuiGraphicsExtractor g, Function<Light, Identifier> which, int px, int py, int w, int h) {
		put(g, which.apply(now), px, py, w, h, 0xFFFFFFFF);
		if (part > 0) put(g, which.apply(next), px, py, w, h, Skin.white(part));
	}

	/** Only what lies inside of the window is drawn. */
	private static void put(GuiGraphicsExtractor g, Identifier tex, int px, int py, int w, int h, int color) {
		int x0 = Math.max(0, px), y0 = Math.max(0, py), x1 = Math.min(width, px + w * s), y1 = Math.min(height, py + h * s);
		if (x1 <= x0 || y1 <= y0) return;
		g.blit(GuiPipeline.TEXTURED, seen(tex), x0, y0, x0 - px, y0 - py, x1 - x0, y1 - y0, x1 - x0, y1 - y0, w * s, h * s, color);
	}

	/** The clouds in the water. */
	private static void mirrored(GuiGraphicsExtractor g, Identifier tex, int px, int water, float a) {
		int x0 = Math.max(0, px), x1 = Math.min(width, px + W * s), h = Math.min(height - water, HORIZON * s);
		if (x1 <= x0 || h <= 0 || a < 0.01f) return;
		g.blit(GuiPipeline.TEXTURED, seen(tex), x0, water, x0 - px, HORIZON * s, x1 - x0, h, x1 - x0, -h, W * s, HORIZON * s, Skin.white(a));
	}

	private static Identifier seen(Identifier id) {
		shown.add(id);
		return id;
	}

	/** In a world nobody sees the pictures, so after a few seconds they make room. */
	public static void rest() {
		if (shown.isEmpty() || System.nanoTime() - last < 5_000_000_000L) return;
		for (Identifier id : shown) Minecraft.getInstance().getTextureManager().release(id);
		shown.clear();
	}
}
