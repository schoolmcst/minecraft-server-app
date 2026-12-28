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
		ui.panel(x, y, w, h, Skin.GLASS, Skin.LINE);
		header(ui, "Saved places", "Press B in the game to add one", x + 10, y + 10);
		List<Waypoints.Point> all = List.copyOf(Waypoints.here(minecraft));
		int ly = y + 38, lh = h - 48;
		if (all.isEmpty()) {
			ui.center(Skin.body(minecraft.level == null ? "Join a world first." : "Nothing saved here yet."), width / 2, y + h / 2, Skin.MUTED);
			return;
		}
		int off = ui.startScroll("points", x + 10, ly, w - 20, lh), ry = ly - off;
		for (int i = 0; i < all.size(); i++) {
			Waypoints.Point p = all.get(i);
			ui.plate(x + 10, ry, w - 26, 24, Skin.WELL);
			ui.plate(x + 17, ry + 9, 6, 6, Skin.ACCENTS[Math.floorMod(p.color, Skin.ACCENTS.length)]);
			ui.heavy(ui.trim(p.name, 110), x + 29, ry + 4, p.hidden ? Skin.MUTED : Skin.TEXT);
			ui.text(p.x + "  " + p.y + "  " + p.z + "   " + p.dimension.replace("minecraft:", "").replace('_', ' '), x + 29, ry + 14, Skin.MUTED);
			ui.button("hide" + i, p.hidden ? "Show" : "Hide", x + w - 112, ry + 4, 40, 16, Ui.Kind.GHOST, true, () -> Waypoints.toggle(p));
			ui.button("del" + i, "Delete", x + w - 70, ry + 4, 48, 16, Ui.Kind.DANGER, true, () -> Waypoints.remove(minecraft, p));
			ry += 27;
		}
		ui.endScroll("points", x + 10, ly, w - 20, lh, all.size() * 27);
	}
}
