package io.github.schoolmcst.oxygen.menu;

import io.github.schoolmcst.oxygen.features.Waypoints;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/** The places saved in this world or on this server. */
public final class WaypointsScreen extends OxScreen {
	public WaypointsScreen(Screen back) { super("Saved places", back); }

	@Override
	protected void paint(Ui ui) {
		int w = Math.min(340, width - 24), h = Math.min(230, height - 24), x = (width - w) / 2, y = (height - h) / 2;
		ui.page(x, y, w, h);
		header(ui, "Saved places", "Press B in the game to add one", x + 12, y + 11);
		List<Waypoints.Point> all = List.copyOf(Waypoints.here(minecraft));
		int ly = y + 40, lh = h - 41;
		if (all.isEmpty()) {
			ui.center(Skin.body(minecraft.level == null ? "Join a world first." : "Nothing saved here yet."), width / 2, y + h / 2, Skin.MUTED);
			return;
		}
		int off = ui.startScroll("points", x + 12, ly, w - 24, lh), ry = ly - off;
		for (int i = 0; i < all.size(); i++) {
			Waypoints.Point p = all.get(i);
			ui.card("point" + i, x + 12, ry, w - 31, 30);
			ui.slab(x + 22, ry + 10, 9, 9, 4.5f, Skin.ACCENTS[Math.floorMod(p.color, Skin.ACCENTS.length)]);
			ui.heavy(ui.trimHeavy(p.name, w - 176), x + 38, ry + 5, p.hidden ? Skin.MUTED : Skin.TEXT);
			ui.small(p.x + "  " + p.y + "  " + p.z + "   " + p.dimension.replace("minecraft:", "").replace('_', ' '), x + 38, ry + 17, Skin.MUTED);
			ui.button("hide" + i, p.hidden ? "Show" : "Hide", x + w - 121, ry + 6, 42, 18, Ui.Kind.GHOST, true, () -> Waypoints.toggle(p));
			ui.button("del" + i, "Delete", x + w - 77, ry + 6, 50, 18, Ui.Kind.DANGER, true, () -> Waypoints.remove(minecraft, p));
			ry += 34;
		}
		ui.endScroll("points", x + 12, ly, w - 24, lh, all.size() * 34 - 4, 10);
	}
}
