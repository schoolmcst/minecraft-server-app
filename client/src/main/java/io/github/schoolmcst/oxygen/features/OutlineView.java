package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;

/** The block outline on a small island, for its settings: it goes to and fro between a stone and a crate, and looks as it will in the game. */
public final class OutlineView {
	private static final Identifier ISLAND = Oxygen.id("textures/gui/island.png"), STROKE = Oxygen.id("textures/gui/stroke.png");
	/** The numbers of tools/outline.py: how far one block goes on the picture along x, along z and up, where the zero point is, and how large it all is. */
	private static final float A = 84.852f, B = 42.432f, H = 103.92f, ZERO_X = 280, ZERO_Y = 128;
	private static final int SIZE = 560;
	private static final double E = 1 / 16.0;
	private static final double[] STONE = {0, 0, 2, 1, 1, 3}, CRATE = {1 + E, 0, E, 3 - E, 14 * E, 1 - E}, HALF = {1 + E, 0, E, 2, 14 * E, 1 - E};

	private final double[] now = STONE.clone();
	private double mined;
	private final long from = System.nanoTime();
	private long last = from;
	private Ui ui;
	private float k, left, top;
	/** The color where there is only one. */
	private int one;

	public void draw(Ui ui, int x, int y, int w, int h) {
		this.ui = ui;
		ui.slab(x, y, w, h, Skin.white(0.055f));
		ui.g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		boolean low = h < w * 0.75f; // then only what stands on the island has to be seen
		k = low ? Math.min(w / 560f, (h - 10) / 300f) : Math.min(w / 540f, (h - 12) / 450f);
		left = x + w / 2f - ZERO_X * k;
		top = low ? y + 7 - 82 * k : y + h / 2f - 296 * k;
		ui.g.pose().pushMatrix();
		ui.g.pose().translate(left, top);
		ui.g.pose().scale(k, k);
		ui.image(ISLAND, 0, 0, SIZE, SIZE, 0xFFFFFFFF);
		ui.g.pose().popMatrix();
		ui.g.nextStratum();
		outline();
		ui.g.disableScissor();
		ui.frame(x, y, w, h, Skin.white(0.07f));
	}

	private void outline() {
		long time = System.nanoTime();
		double dt = Math.clamp((time - last) / 1e9, 0, 0.1), t = (time - from) / 1e9, turn = t % 7.2;
		last = time;
		boolean on = Features.OUTLINE.on(), stone = turn < 3.6;
		double[] to = stone ? STONE : on && !Outline.whole() || !on ? HALF : CRATE;
		for (int i = 0; i < 6; i++) now[i] = on && Outline.glides() ? Outline.near(now[i], to[i], dt, 12) : to[i];
		mined = on && Outline.mines() && stone && turn > 1.4 && turn < 3.3 ? (turn - 1.4) / 1.9 : Outline.near(mined, 0, dt, 16);
		float[] size = new float[3];
		for (int i = 0; i < 3; i++) size[i] = (float) (now[i + 3] - now[i]);
		if (!on) { // the game's own
			for (float[] e : box()) line(e, 1f, 0, 0x99000000, false, 0, t);
			return;
		}
		int paint = Outline.paint(), style = Outline.style();
		one = paint == Outline.BLOCK ? stone ? 0xFF9FB0F0 : 0xFFF0B070 : Outline.chosen();
		float breath = Outline.breath(t), wide = 0.45f + 0.30f * Outline.wide();
		for (int axis = 0; axis < 3; axis++) {
			side(axis, 1, Skin.alpha(middle(paint, axis, t), Outline.fill() * breath));
			if (mined > 0.01) side(axis, (float) mined, Skin.alpha(middle(paint, axis, t), 0.20f + 0.25f * (float) mined));
		}
		if (style == Outline.FILL) return;
		float[][] edges = style == Outline.CORNERS ? Outline.corners(size) : box();
		if (style == Outline.NEON) {
			for (float[] e : edges) line(e, wide * 7, 1, Skin.white(0.42f * breath), true, 0, t);
			for (float[] e : edges) line(e, wide * 3.4f, 1, Skin.white(0.60f * breath), true, 0, t);
		}
		for (float[] e : edges) line(e, wide, 0, Skin.white(style == Outline.NEON ? 1 : breath), true, style == Outline.NEON ? 0.55f : 0, t);
	}

	private int middle(int paint, int axis, double t) { return Outline.color(paint, one, axis == 0 ? 1 : 0.5, axis == 1 ? 1 : 0.5, axis == 2 ? 1 : 0.5, t); }

	private static float[][] box() {
		float[][] all = new float[12][];
		for (int i = 0; i < 12; i++) {
			int axis = i / 4, u = (axis + 1) % 3, v = (axis + 2) % 3;
			float[] e = new float[6];
			e[axis + 3] = 1;
			e[u] = e[u + 3] = i & 1;
			e[v] = e[v + 3] = i >> 1 & 1;
			all[i] = e;
		}
		return all;
	}

	/** A place on the box, where 0 and 1 are its ends, on the screen. */
	private float[] at(double x, double y, double z) {
		double px = now[0] + x * (now[3] - now[0]), py = now[1] + y * (now[4] - now[1]), pz = now[2] + z * (now[5] - now[2]);
		return new float[]{left + (float) (ZERO_X + (px - pz) * A) * k, top + (float) (ZERO_Y + (px + pz) * B - py * H) * k};
	}

	/** An edge, if it can be seen: the three that meet at the far corner are behind the block. {@code ink} is only its strength when it is {@code colored}. */
	private void line(float[] e, float thick, int row, int ink, boolean colored, float white, double t) {
		int axis = e[0] != e[3] ? 0 : e[1] != e[4] ? 1 : 2;
		if (e[(axis + 1) % 3] == 0 && e[(axis + 2) % 3] == 0) return;
		int paint = Outline.paint();
		int n = colored && (paint == Outline.MENU || paint == Outline.RAINBOW) ? 6 : 1;
		for (int i = 0; i < n; i++) {
			float a = i / (float) n, b = (i + 1) / (float) n, m = (a + b) / 2;
			float[] p = at(e[0] + (e[3] - e[0]) * a, e[1] + (e[4] - e[1]) * a, e[2] + (e[5] - e[2]) * a), q = at(e[0] + (e[3] - e[0]) * b, e[1] + (e[4] - e[1]) * b, e[2] + (e[5] - e[2]) * b);
			int c = !colored ? ink : Skin.alpha(Skin.mix(Outline.color(paint, one, e[0] + (e[3] - e[0]) * m, e[1] + (e[4] - e[1]) * m, e[2] + (e[5] - e[2]) * m, t), 0xFFFFFFFF, white), (ink >>> 24) / 255f);
			float dx = q[0] - p[0], dy = q[1] - p[1], len = (float) Math.sqrt(dx * dx + dy * dy), more = row == 0 ? thick / 2 : 0; // so that the corners are closed
			if (len < 0.01f) continue;
			ui.g.pose().pushMatrix();
			ui.g.pose().translate(p[0], p[1]);
			ui.g.pose().rotate((float) Math.atan2(dy, dx));
			if (i == 0) ui.g.pose().translate(-more, 0);
			ui.g.pose().scale((len + (i == 0 ? more : 0) + (i == n - 1 ? more : 0)) / 64, thick / 24); // the line is 24 of 32 high on the picture
			ui.image(STROKE, 0, -16, 64, 32, 0, row * 32, 8, 32, 8, 64, c);
			ui.g.pose().popMatrix();
		}
	}

	/** One of the three sides that can be seen, or a piece in the middle of it. */
	private void side(int axis, float part, int color) {
		if (color >>> 24 < 2) return;
		float a = 0.5f - part / 2, b = 0.5f + part / 2;
		float[] o = axis == 0 ? at(1, a, a) : axis == 1 ? at(a, 1, a) : at(a, a, 1), u = axis == 0 ? at(1, b, a) : axis == 1 ? at(b, 1, a) : at(b, a, 1), v = axis == 0 ? at(1, a, b) : axis == 1 ? at(a, 1, b) : at(a, b, 1);
		ui.g.pose().pushMatrix();
		ui.g.pose().mul(new Matrix3x2f((u[0] - o[0]) / 64, (u[1] - o[1]) / 64, (v[0] - o[0]) / 64, (v[1] - o[1]) / 64, o[0], o[1]));
		ui.g.fill(0, 0, 64, 64, color);
		ui.g.pose().popMatrix();
	}
}
