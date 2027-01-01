package io.github.schoolmcst.oxygen.menu;

import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.Util;

/** Eight things around the middle, as long as the key is held: move the mouse to one and let go. After a short tap it stays until a click. */
abstract class Wheel extends OxScreen {
	private static final int GAP = 5;
	static final int AROUND = 8;
	/** Column and row of each, clockwise from the top. */
	private static final int[][] PLACES = {{1, 0}, {2, 0}, {2, 1}, {2, 2}, {1, 2}, {0, 2}, {0, 1}, {0, 0}};

	private final long since = Util.getMillis();
	private final KeyMapping key;
	protected int page;
	private int pick = -1;

	Wheel(String name, KeyMapping key) {
		super(name, null);
		this.key = key;
	}

	/** How many there are. */
	abstract int count();

	abstract String name(int i);

	/** What is on its tile, which is {@code side} wide and high. */
	abstract void tile(Ui ui, int i, int x, int y, int side, boolean on);

	abstract void take(int i);

	@Override
	public void extractBackground(GuiGraphicsExtractor g) { g.fill(0, 0, width, height, 0x6A080A16); }

	private int pages() { return Math.max(1, (count() + AROUND - 1) / AROUND); }

	@Override
	protected void paint(Ui ui) {
		int side = Math.clamp((height - 30 - 2 * GAP) / 3, 48, 92), x0 = (width - 3 * side) / 2 - GAP, y0 = (height - 3 * side) / 2 - GAP;
		float dx = ui.mx - width / 2f, dy = ui.my - height / 2f;
		int way = Math.hypot(dx, dy) < 14 ? -1 : Math.floorMod(Math.round(Math.toDegrees(Math.atan2(dx, -dy)) / 45), 8); // the direction is enough
		pick = -1;
		for (int i = 0; i < AROUND && page * AROUND + i < count(); i++) {
			int x = x0 + PLACES[i][0] * (side + GAP), y = y0 + PLACES[i][1] * (side + GAP), n = page * AROUND + i;
			boolean on = way == i;
			if (on) pick = n;
			ui.slab(x, y, side, side, 0xB0121528);
			ui.frame(x, y, side, side, Skin.white(0.10f));
			if (on) ui.lit(x, y, side, side, 0.34f, 1f);
			tile(ui, n, x, y, side, on);
		}
		int mid = width / 2, my = height / 2;
		boolean more = pages() > 1;
		ui.slab(x0 + side + GAP, y0 + side + GAP, side, side, 0xB0121528);
		ui.center(Skin.heavy(ui.trimHeavy(pick < 0 ? "Pick one" : name(pick), side - 6)), mid, my - (more ? 12 : 4), Skin.TEXT);
		if (!more) return;
		ui.center(Skin.small("Scroll for more"), mid, my + 2, Skin.MUTED);
		for (int i = 0; i < pages(); i++) ui.slab(mid - pages() * 4 + i * 8 + 2, my + 15, 4, 4, 2, Skin.white(i == page ? 0.95f : 0.30f));
	}

	private void go() {
		int n = pick;
		onClose();
		if (n >= 0) take(n);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		if (v != 0) page = Math.floorMod(page + (v < 0 ? 1 : -1), pages());
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
		go();
		return true;
	}

	/** Whether the key was held, not only tapped. */
	private boolean held() { return Util.getMillis() - since > 250; }

	@Override
	public boolean keyReleased(KeyEvent e) {
		if (!key.matches(e) || !held()) return false;
		go();
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (key.matchesMouse(e) && held()) go();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (!key.matches(e)) return super.keyPressed(e);
		if (!e.repeat()) go(); // it has stayed after a tap, and this is the next one
		return true;
	}
}
