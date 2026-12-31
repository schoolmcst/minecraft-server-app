package io.github.schoolmcst.oxygen.menu;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Dance;
import io.github.schoolmcst.oxygen.cosmetics.Person;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.Util;

/** Eight dances around the middle, as long as the key is held: move the mouse to one and let go. After a short tap it stays until a click. */
public final class DanceWheel extends OxScreen {
	private static final int GAP = 5;
	/** Column and row of each, clockwise from the top. */
	private static final int[][] PLACES = {{1, 0}, {2, 0}, {2, 1}, {2, 2}, {1, 2}, {0, 2}, {0, 1}, {0, 0}};
	private static int page;

	private final long since = Util.getMillis();
	private Dance pick;

	public DanceWheel() { super("Dances", null); }

	@Override
	public void extractBackground(GuiGraphicsExtractor g) { g.fill(0, 0, width, height, 0x6A080A16); }

	private static int pages() { return (Dance.ALL.size() + PLACES.length - 1) / PLACES.length; }

	@Override
	protected void paint(Ui ui) {
		int side = Math.clamp((height - 30 - 2 * GAP) / 3, 48, 92), x0 = (width - 3 * side) / 2 - GAP, y0 = (height - 3 * side) / 2 - GAP;
		float dx = ui.mx - width / 2f, dy = ui.my - height / 2f;
		int way = Math.hypot(dx, dy) < 14 ? -1 : Math.floorMod(Math.round(Math.toDegrees(Math.atan2(dx, -dy)) / 45), 8); // the direction is enough
		pick = null;
		for (int i = 0; i < PLACES.length && page * PLACES.length + i < Dance.ALL.size(); i++) {
			Dance d = Dance.ALL.get(page * PLACES.length + i);
			int x = x0 + PLACES[i][0] * (side + GAP), y = y0 + PLACES[i][1] * (side + GAP);
			boolean on = way == i;
			if (on) pick = d;
			ui.slab(x, y, side, side, 0xB0121528);
			ui.frame(x, y, side, side, Skin.white(0.10f));
			if (on) ui.lit(x, y, side, side, 0.34f, 1f);
			ui.g.enableScissor(x + 1, y + 1, x + side - 1, y + side - 14);
			Person.draw(ui.g, x + side / 2f, y + side - 17, side * 0.58f, d.view(), 0, 0, d);
			ui.g.disableScissor();
			ui.center(Skin.small(ui.trimSmall(d.name(), side - 4)), x + side / 2, y + side - 13, on ? Skin.TEXT : Skin.MUTED);
		}
		int mid = width / 2, my = height / 2;
		ui.slab(x0 + side + GAP, y0 + side + GAP, side, side, 0xB0121528);
		ui.center(Skin.heavy(pick == null ? "Pick one" : pick.name()), mid, my - 12, Skin.TEXT);
		ui.center(Skin.small("Scroll for more"), mid, my + 2, Skin.MUTED);
		for (int i = 0; i < pages(); i++) ui.slab(mid - pages() * 4 + i * 8 + 2, my + 15, 4, 4, 2, Skin.white(i == page ? 0.95f : 0.30f));
	}

	private void go() {
		onClose();
		if (pick != null) Dance.play(minecraft, pick);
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
		if (!Oxygen.danceKey.matches(e) || !held()) return false;
		go();
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (Oxygen.danceKey.matchesMouse(e) && held()) go();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (!Oxygen.danceKey.matches(e)) return super.keyPressed(e);
		if (!e.repeat()) go(); // it has stayed after a tap, and this is the next one
		return true;
	}
}
