package io.github.schoolmcst.oxygen.ui;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

import java.time.LocalTime;
import java.util.Random;

/** The background of every OXYGEN menu: a sky in the colors of your own time of day, with bubbles drifting up. */
public final class Sky {
	private Sky() { }

	private static final Identifier BUBBLE = Oxygen.id("textures/gui/bubble.png"), SOFT = Oxygen.id("textures/gui/bubble_soft.png"), GLOW = Oxygen.id("textures/gui/glow.png");
	private static final int BUBBLES = 22, STARS = 70;
	private static final float[] BX = new float[BUBBLES], BS = new float[BUBBLES], BV = new float[BUBBLES], BP = new float[BUBBLES];
	private static final float[] SX = new float[STARS], SY = new float[STARS], SP = new float[STARS];
	private static final long START = System.nanoTime();

	static {
		Random r = new Random(8); // oxygen's number in the periodic table
		for (int i = 0; i < BUBBLES; i++) {
			BX[i] = r.nextFloat();
			BS[i] = 5 + r.nextFloat() * r.nextFloat() * 42;
			BV[i] = 4 + BS[i] * 0.34f + r.nextFloat() * 3;
			BP[i] = r.nextFloat() * 1000;
		}
		for (int i = 0; i < STARS; i++) {
			SX[i] = r.nextFloat();
			SY[i] = r.nextFloat() * 0.7f;
			SP[i] = r.nextFloat() * 6.28f;
		}
	}

	/** hour, top, middle, bottom, light, how strong the light is, how visible the stars are. Never so bright that white lettering gets lost. */
	private static final Object[][] HOURS = {
			{0f, 0xFF040817, 0xFF0C1938, 0xFF1D3864, 0xFFA9C8FF, 0.22f, 1f},
			{4.5f, 0xFF070E26, 0xFF182A55, 0xFF39507F, 0xFFA9C8FF, 0.16f, 0.85f},
			{6f, 0xFF1D2D62, 0xFF6C5586, 0xFFC97F72, 0xFFFFC08F, 0.44f, 0.2f},
			{8f, 0xFF21599E, 0xFF3F84BC, 0xFF5F98B8, 0xFFFFEBCB, 0.36f, 0f},
			{12f, 0xFF1C58A4, 0xFF2C78BC, 0xFF4893C6, 0xFFFFFFFF, 0.32f, 0f},
			{16.5f, 0xFF1F559C, 0xFF3C7DB4, 0xFF6697B0, 0xFFFFE6BE, 0.36f, 0f},
			{18.5f, 0xFF232757, 0xFF6E4274, 0xFFC2635A, 0xFFFFB888, 0.46f, 0.12f},
			{20.5f, 0xFF0A1130, 0xFF232C5C, 0xFF4F4674, 0xFFB9C8FF, 0.18f, 0.7f},
			{24f, 0xFF040817, 0xFF0C1938, 0xFF1D3864, 0xFFA9C8FF, 0.22f, 1f},
	};

	private static float testHour = -1;

	// the sky of this frame, so glass can show the same one behind it
	private static int width, height, top, mid, low, light;
	private static float strength, stars, sunX, sunY, day, time;

	/** Only for the picture tests. */
	public static void pretendHour(float h) { testHour = h; }

	public static float hour() {
		if (testHour >= 0) return testHour;
		if (!Config.bool("look.clockSky", true)) return 12.5f;
		LocalTime t = LocalTime.now();
		return t.getHour() + t.getMinute() / 60f;
	}

	/** What glass is tinted with: a deep version of the sky, so panes keep its color. */
	public static int tint() { return Skin.mix(top, 0xFF000000, 0.26f); }

	public static void draw(GuiGraphicsExtractor g, int w, int h) {
		width = w;
		height = h;
		time = (System.nanoTime() - START) / 1e9f;
		float hour = hour();
		int i = 0;
		while (i < HOURS.length - 2 && (float) HOURS[i + 1][0] <= hour) i++;
		Object[] a = HOURS[i], b = HOURS[i + 1];
		float t = (hour - (float) a[0]) / ((float) b[0] - (float) a[0]);
		top = Skin.mix((int) a[1], (int) b[1], t);
		mid = Skin.mix((int) a[2], (int) b[2], t);
		low = Skin.mix((int) a[3], (int) b[3], t);
		light = Skin.mix((int) a[4], (int) b[4], t);
		strength = (float) a[5] + ((float) b[5] - (float) a[5]) * t;
		stars = (float) a[6] + ((float) b[6] - (float) a[6]) * t;
		// the sun crosses the sky from left to right; at night the light stays up on the right
		day = Math.clamp(Math.min(hour - 4.8f, 20.2f - hour) / 1.2f, 0f, 1f);
		float p = (hour - 5.5f) / 14f;
		sunX = 0.10f + 0.80f * p;
		sunY = 0.94f - 1.10f * (float) Math.sin(Math.PI * Math.clamp(p, 0f, 1f));

		back(g);
		if (stars > 0.02f) {
			for (int s = 0; s < STARS; s++) {
				float tw = 0.55f + 0.45f * (float) Math.sin(time * 0.9f + SP[s] * 3);
				int x = Math.round(SX[s] * w), y = Math.round(SY[s] * h);
				g.fill(x, y, x + 1, y + 1, Skin.alpha(0xFFE6F2FF, stars * tw * (0.35f + 0.6f * (s % 3) / 2f)));
			}
		}
		g.nextStratum();
		bubbles(g, BUBBLE, 1f, 0, 0, w, h);
		g.nextStratum();
	}

	private static void back(GuiGraphicsExtractor g) {
		int split = Math.round(height * 0.56f);
		g.fillGradient(0, 0, width, split, top, mid);
		g.fillGradient(0, split, width, height, mid, low);
		if (day > 0.01f) glow(g, sunX, sunY, 0.85f, Skin.alpha(light, strength * day));
		if (day < 0.99f) glow(g, 0.82f, 0.02f, 0.7f, Skin.alpha(light, strength * (1 - day)));
		glow(g, 0.14f, 1.02f, 0.8f, Skin.alpha(Skin.mix(low, 0xFFFFFFFF, 0.45f), 0.20f));
	}

	private static void glow(GuiGraphicsExtractor g, float x, float y, float size, int color) {
		int s = Math.round(width * size);
		g.blit(GuiPipeline.TEXTURED, GLOW, Math.round(x * width - s / 2f), Math.round(y * height - s / 2f), 0f, 0f, s, s, 1, 1, 1, 1, color);
	}

	private static void bubbles(GuiGraphicsExtractor g, Identifier picture, float grow, int x0, int y0, int x1, int y1) {
		for (int k = 0; k < BUBBLES; k++) {
			float s = BS[k], span = height + 2 * s + 20;
			float cy = height + s - ((time * BV[k] + BP[k] * 7) % span) + s / 2;
			float cx = BX[k] * width + (float) Math.sin(time * 0.4f + BP[k]) * (3 + s * 0.3f) + s / 2;
			int size = Math.max(3, Math.round(s * grow));
			float x = cx - size / 2f, y = cy - size / 2f;
			if (x > x1 || y > y1 || x + size < x0 || y + size < y0) continue;
			g.pose().pushMatrix();
			g.pose().translate(x, y);
			g.blit(GuiPipeline.TEXTURED, picture, 0, 0, 0f, 0f, size, size, 1, 1, 1, 1, Skin.white(0.5f + 0.5f * (s / 47f)));
			g.pose().popMatrix();
		}
	}

	/** What frosted glass at this place shows: the same sky with its bubbles out of focus. */
	static void frost(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		if (width == 0) return;
		int last = -1; // overlapping strips that follow the round corners
		for (float part : new float[]{0f, 0.1f, 0.3f, 0.6f}) {
			int dy = Math.round(r * part), dx = Math.round(r - (float) Math.sqrt(r * r - (r - dy) * (r - dy)));
			if (dx == last) continue;
			frost(g, x + dx, y + dy, w - 2 * dx, h - 2 * dy);
			last = dx;
		}
		frost(g, x, y + r, w, h - 2 * r);
	}

	private static void frost(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (w <= 0 || h <= 0) return;
		g.enableScissor(x, y, x + w, y + h);
		back(g);
		bubbles(g, SOFT, 1.5f, x, y, x + w, y + h);
		g.disableScissor();
	}
}
