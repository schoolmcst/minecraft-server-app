package io.github.schoolmcst.oxygen.worlds;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/** All modded worlds. */
public final class PacksScreen extends OxScreen {
	private List<WorldPacks.Pack> packs = List.of();
	private WorldPacks.Pack asking;

	public PacksScreen(Screen back) { super("Modded worlds", back); }

	@Override
	protected void init() { packs = WorldPacks.list(); }

	@Override
	protected void paint(Ui ui) {
		int w = Math.min(420, width - 24), x = (width - w) / 2, top = Math.max(10, height / 2 - 130), h = height - top * 2;
		ui.panel(x, top, w, h, Skin.GLASS, Skin.LINE);
		header(ui, "Modded worlds", "Each one has its own mods", x + 10, top + 10);
		ui.button("new", "New modded world", x + w - 126, top + 10, 116, 18, Ui.Kind.PRIMARY, true, () -> minecraft.gui.setScreen(new ModPickerScreen(this, null)));
		int ly = top + 38, lh = h - 48;
		if (packs.isEmpty()) {
			ui.center(Skin.heavy("Make your first one"), width / 2, top + h / 2 - 12, Skin.TEXT);
			ui.center(Skin.body("Name it, pick mods from Modrinth, and play. No files to move around."), width / 2, top + h / 2 + 3, Skin.MUTED);
			return;
		}
		int off = ui.startScroll("packs", x + 10, ly, w - 20, lh), y = ly - off;
		for (int i = 0; i < packs.size(); i++) {
			WorldPacks.Pack p = packs.get(i);
			boolean old = !WorldPacks.gameVersion().equals(p.minecraft), here = WorldPacks.current() != null && WorldPacks.current().id.equals(p.id);
			boolean hot = ui.hover(x + 10, y, w - 26, 34);
			ui.panel(x + 10, y, w - 26, 34, hot ? Skin.GLASS_UP : Skin.WELL, here ? Skin.accent() : Skin.LINE);
			ui.heavy(ui.trim(p.name, w - 220), x + 20, y + 8, Skin.TEXT);
			ui.text(p.mods.size() + (p.mods.size() == 1 ? " mod" : " mods") + "  ·  Minecraft " + p.minecraft, x + 20, y + 20, old ? Skin.SUN : Skin.MUTED);
			int bx = x + w - 24;
			if (asking == p) {
				ui.button("yes" + i, "Remove", bx - 58, y + 8, 58, 18, Ui.Kind.DANGER, true, () -> {
					try {
						WorldPacks.remove(p);
					} catch (Exception e) {
						Oxygen.LOG.warn("Could not remove {}", p.id, e);
					}
					asking = null;
					packs = WorldPacks.list();
				});
				ui.button("no" + i, "Keep", bx - 110, y + 8, 48, 18, Ui.Kind.GLASS, true, () -> asking = null);
			} else {
				ui.button("play" + i, here ? "Open" : old ? "Update" : "Play", bx - 58, y + 8, 58, 18, Ui.Kind.PRIMARY, true, () -> {
					if (here) WorldPacks.enter(this);
					else if (old) minecraft.gui.setScreen(new ModPickerScreen(this, p));
					else minecraft.gui.setScreen(new RestartScreen(this, p));
				});
				if (!here) {
					ui.button("mods" + i, "Mods", bx - 108, y + 8, 46, 18, Ui.Kind.GLASS, true, () -> minecraft.gui.setScreen(new ModPickerScreen(this, p)));
					ui.button("del" + i, "×", bx - 130, y + 8, 18, 18, Ui.Kind.GHOST, true, () -> asking = p);
				}
			}
			y += 38;
		}
		ui.endScroll("packs", x + 10, ly, w - 20, lh, packs.size() * 38);
	}
}
