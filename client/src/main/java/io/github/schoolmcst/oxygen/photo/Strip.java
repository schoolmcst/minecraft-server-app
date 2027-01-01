package io.github.schoolmcst.oxygen.photo;

import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;

import java.util.function.IntConsumer;

/** A row of tiles that goes on to both sides. The wheel moves it, and the arrows at its ends. */
final class Strip {
	interface Tile { void draw(int i, int x, int y); }

	private float at, to;
	private int x, y, w, h, most;

	/** {@code n} tiles, {@code tw} wide and {@code th} high, one of them chosen. */
	void draw(Ui ui, String id, int n, int chosen, int x, int y, int w, int tw, int th, Tile tile, IntConsumer pick) {
		this.y = y;
		this.h = th;
		int gap = 4, all = n * (tw + gap) - gap, side = all > w ? 17 : 0, in = w - 2 * side;
		if (side == 0) { // they all fit: in the middle
			x += (w - all) / 2;
			in = all;
		}
		this.x = x;
		this.w = in + 2 * side;
		most = Math.max(0, all - in);
		to = Math.clamp(to, 0, most);
		at = Math.abs(to - at) < 0.5f ? to : at + (to - at) * ui.ease(18);
		if (side > 0) {
			arrow(ui, id + "<", Sign.BACK, x, to > 0, -in * 0.8f);
			arrow(ui, id + ">", Sign.NEXT, x + this.w - 14, to < most, in * 0.8f);
		}
		ui.clip(x + side, y, in, th);
		for (int i = 0; i < n; i++) {
			int tx = x + side + i * (tw + gap) - Math.round(at), k = i;
			if (tx + tw <= x + side || tx >= x + side + in) continue;
			ui.card(id + i, tx, y, tw, th);
			if (i == chosen) ui.lit(tx, y, tw, th, 0.30f, 1f);
			tile.draw(i, tx, y);
			ui.focus(id + i, tx, y, tw, th);
			ui.zone(id + i, tx, y, tw, th, () -> pick.accept(k));
		}
		ui.unclip();
	}

	private void arrow(Ui ui, String id, Sign s, int ax, boolean on, float by) {
		float t = ui.anim("s:" + id, on && ui.hover(ax, y, 14, h), 18);
		if (t > 0) ui.slab(ax, y, 14, h, Skin.white(0.12f * t));
		ui.sign(s, ax + 7, y + h / 2f, 10, Skin.white(on ? 0.75f + 0.25f * t : 0.22f));
		if (on) ui.zone(id, ax, y, 14, h, () -> to += by);
	}

	boolean over(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }

	boolean scroll(double amount) {
		if (most == 0) return false;
		to = Math.clamp(to - (float) amount * 70, 0, most);
		return true;
	}

	/** So that the chosen one can be seen when it opens. */
	void show(int i, int tw, int width) { at = to = Math.max(0, i * (tw + 4) - width / 2f + tw / 2f); }
}
