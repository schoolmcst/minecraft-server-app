package io.github.schoolmcst.oxygen.worlds;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Sign;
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
		int w = Math.min(430, width - 24), x = (width - w) / 2, top = Math.max(10, height / 2 - 130), h = height - top * 2;
		ui.page(x, top, w, h);
		header(ui, "Modded worlds", "Each one has its own mods", x + 12, top + 11);
		ui.button("new", Sign.PLUS, "New modded world", x + w - 136, top + 11, 124, 19, Ui.Kind.PRIMARY, true, () -> minecraft.gui.setScreen(new ModPickerScreen(this, null)));
		int ly = top + 40, lh = h - 41;
		if (packs.isEmpty()) {
			ui.sign(Sign.PICKAXE, width / 2f, top + h / 2f - 26, 32, Skin.white(0.5f));
			ui.center(Skin.heavy("Make your first one"), width / 2, top + h / 2 + 2, Skin.TEXT);
			ui.center(Skin.small("Name it, pick mods from Modrinth, and play. No files to move around."), width / 2, top + h / 2 + 16, Skin.MUTED);
			return;
		}
		int off = ui.startScroll("packs", x + 12, ly, w - 24, lh), y = ly - off;
		for (int i = 0; i < packs.size(); i++) {
			WorldPacks.Pack p = packs.get(i);
			boolean old = !WorldPacks.gameVersion().equals(p.minecraft), here = WorldPacks.current() != null && WorldPacks.current().id.equals(p.id);
			float t = ui.anim("pack" + i, ui.hover(x + 12, y, w - 31, 34), 16);
			ui.card("pack" + i, x + 12, y, w - 31, 34);
			if (here) ui.lit(x + 12, y, w - 31, 34, 0.22f, 1f);
			ui.slab(x + 17, y + 5, 24, 24, 5.8f, Skin.white(0.09f));
			ui.sign(Sign.PICKAXE, x + 29, y + 17, 14, Skin.TEXT);
			ui.heavy(ui.trimHeavy(p.name, w - 252), x + 49, y + 7, Skin.TEXT);
			ui.small(p.mods.size() + (p.mods.size() == 1 ? " mod" : " mods") + "  ·  Minecraft " + p.minecraft, x + 49, y + 19, old ? Skin.SUN : Skin.MUTED);
			int bx = x + w - 27;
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
				ui.rowButton("play" + i, here ? "Open" : old ? "Update" : "Play", bx - 58, y + 8, 58, 18, t, true, () -> {
					if (here) WorldPacks.enter(this);
					else if (old) minecraft.gui.setScreen(new ModPickerScreen(this, p));
					else minecraft.gui.setScreen(new RestartScreen(this, p));
				});
				if (!here) {
					ui.button("mods" + i, "Mods", bx - 108, y + 8, 46, 18, Ui.Kind.GHOST, true, () -> minecraft.gui.setScreen(new ModPickerScreen(this, p)));
					ui.button("del" + i, Sign.TRASH, null, bx - 130, y + 8, 18, 18, Ui.Kind.GHOST, true, () -> asking = p);
				}
			}
			y += 38;
		}
		ui.endScroll("packs", x + 12, ly, w - 24, lh, packs.size() * 38 - 4, 10);
	}
}
