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

	private static final Identifier BUBBLE = Oxygen.id("textures/gui/bubble.png");
	private static final int BUBBLES = 24, STARS = 70;
	private static final float[] BX = new float[BUBBLES], BS = new float[BUBBLES], BV = new float[BUBBLES], BP = new float[BUBBLES];
	private static final float[] SX = new float[STARS], SY = new float[STARS], SP = new float[STARS];
	private static final long START = System.nanoTime();

	static {
		Random r = new Random(8); // oxygen's number in the periodic table
		for (int i = 0; i < BUBBLES; i++) {
			BX[i] = r.nextFloat();
			BS[i] = 4 + r.nextFloat() * r.nextFloat() * 26;
			BV[i] = 5 + BS[i] * 0.55f + r.nextFloat() * 4;
			BP[i] = r.nextFloat() * 1000;
		}
		for (int i = 0; i < STARS; i++) {
			SX[i] = r.nextFloat();
			SY[i] = r.nextFloat() * 0.7f;
			SP[i] = r.nextFloat() * 6.28f;
		}
	}

	/** hour, top, middle, bottom, how visible the stars are */
	private static final Object[][] HOURS = {
			{0f, 0xFF050914, 0xFF0B1730, 0xFF183153, 1f},
			{4.5f, 0xFF081024, 0xFF15254A, 0xFF33507A, 0.9f},
			{6f, 0xFF1D2C55, 0xFF7B5D87, 0xFFF0A27C, 0.25f},
			{8f, 0xFF3C7FB8, 0xFF86BFDD, 0xFFF1DDBB, 0f},
			{12f, 0xFF2C78BA, 0xFF69B3DC, 0xFFCBEAF1, 0f},
			{16.5f, 0xFF2F70AE, 0xFF7DB4D2, 0xFFF3DDAF, 0f},
			{18.5f, 0xFF25295A, 0xFF99506F, 0xFFF58E5E, 0.15f},
			{20.5f, 0xFF0B122B, 0xFF252C58, 0xFF5D4A75, 0.8f},
			{24f, 0xFF050914, 0xFF0B1730, 0xFF183153, 1f},
	};

	private static float testHour = -1;

	/** Only for the picture tests. */
	public static void pretendHour(float h) { testHour = h; }

	public static float hour() {
		if (testHour >= 0) return testHour;
		if (!Config.bool("look.clockSky", true)) return 12.5f;
		LocalTime t = LocalTime.now();
		return t.getHour() + t.getMinute() / 60f;
	}

	/** True while the lower part of the sky is bright, so lettering on it has to be dark. */
	public static boolean brightBelow() {
		float h = hour();
		return h > 6.4f && h < 18f;
	}

	public static void draw(GuiGraphicsExtractor g, int w, int h) {
		float hour = hour();
		int i = 0;
		while (i < HOURS.length - 2 && (float) HOURS[i + 1][0] <= hour) i++;
		Object[] a = HOURS[i], b = HOURS[i + 1];
		float t = (hour - (float) a[0]) / ((float) b[0] - (float) a[0]);
		int top = Skin.mix((int) a[1], (int) b[1], t), mid = Skin.mix((int) a[2], (int) b[2], t), low = Skin.mix((int) a[3], (int) b[3], t);
		float stars = (float) a[4] + ((float) b[4] - (float) a[4]) * t;
		int split = Math.round(h * 0.62f);
		g.fillGradient(0, 0, w, split, top, mid);
		g.fillGradient(0, split, w, h, mid, low);

		float time = (System.nanoTime() - START) / 1e9f;
		if (stars > 0.02f) {
			for (int s = 0; s < STARS; s++) {
				float tw = 0.55f + 0.45f * (float) Math.sin(time * 0.9f + SP[s] * 3);
				int x = Math.round(SX[s] * w), y = Math.round(SY[s] * h);
				g.fill(x, y, x + 1, y + 1, Skin.alpha(0xFFE6F2FF, stars * tw * (0.35f + 0.6f * (s % 3) / 2f)));
			}
		}
		g.nextStratum();
		for (int k = 0; k < BUBBLES; k++) {
			float s = BS[k], span = h + 2 * s + 20;
			float y = h + s - ((time * BV[k] + BP[k] * 7) % span);
			float x = BX[k] * w + (float) Math.sin(time * 0.5f + BP[k]) * (3 + s * 0.3f);
			int size = Math.max(3, Math.round(s));
			g.pose().pushMatrix();
			g.pose().translate(x, y);
			g.blit(GuiPipeline.TEXTURED, BUBBLE, 0, 0, 0f, 0f, size, size, 64, 64, 64, 64, Skin.alpha(0xFFFFFFFF, 0.28f + 0.4f * (s / 30f)));
			g.pose().popMatrix();
		}
		g.nextStratum();
	}
}
