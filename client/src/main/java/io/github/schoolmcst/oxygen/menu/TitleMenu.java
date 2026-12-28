package io.github.schoolmcst.oxygen.menu;

import com.mojang.realmsclient.RealmsMainScreen;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.servers.LastPlayed;
import io.github.schoolmcst.oxygen.servers.ServersScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Sky;
import io.github.schoolmcst.oxygen.ui.Ui;
import io.github.schoolmcst.oxygen.worlds.PacksScreen;
import io.github.schoolmcst.oxygen.worlds.WorldPacks;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;

import java.util.List;

/** The main menu: a small periodic table of everything you can do. */
public final class TitleMenu {
	private record Element(String symbol, int number, String name, int color, Runnable act) { }

	private static LastPlayed.Entry last;
	private static long shown;

	public final Ui ui = new Ui();
	private final Screen screen;
	private final Minecraft mc = Minecraft.getInstance();
	private final List<Element> table;

	public TitleMenu(Screen screen) {
		this.screen = screen;
		boolean modded = WorldPacks.current() != null;
		table = List.of(
				new Element("Sp", 1, "Singleplayer", Skin.MINT, () -> go(new SelectWorldScreen(screen))),
				new Element("Mp", 2, "Multiplayer", Skin.SKY, () -> go(new ServersScreen(screen))),
				modded ? new Element("Ex", 3, "Leave modded", Skin.SUN, () -> WorldPacks.leave(screen))
						: new Element("Mw", 3, "Modded worlds", Skin.SUN, () -> go(new PacksScreen(screen))),
				new Element("Co", 4, "Cosmetics", Skin.LILAC, () -> go(new ClientMenu(screen, ClientMenu.Page.COSMETICS))),
				new Element("Cl", 5, "Client", Skin.CORAL, () -> go(new ClientMenu(screen, ClientMenu.Page.FEATURES))),
				new Element("Op", 6, "Options", Skin.SAND, () -> go(new OptionsScreen(screen, mc.options))));
		LastPlayed.find(mc, e -> last = e);
		if (shown == 0) shown = System.nanoTime();
	}

	public static boolean enabled() { return Config.bool("look.title", true); }

	private void go(Screen s) { mc.gui.setScreen(s); }

	public void draw(GuiGraphicsExtractor g, int w, int h) {
		ui.begin(g);
		float in = Math.clamp((System.nanoTime() - shown) / 6e8f, 0f, 1f);

		boolean wide = w >= 400;
		int gap = 4, margin = wide ? Math.max(18, w / 18) : 12;
		boolean side = wide && (last != null || WorldPacks.current() != null);
		int tableW = side ? Math.min(450, (int) (w * 0.62)) : Math.min(520, w - margin * 2);
		int tileW = (tableW - gap * 2) / 3, tileH = Math.clamp((h - 118) / 2, 44, 104);
		int blockH = 50 + tileH * 2 + gap + 8;
		int top = Math.max(10, (h - 22 - blockH) / 2), x0 = margin;

		// ---- name plate
		int plate = 42;
		ui.panel(x0, top, plate, plate, Skin.accent(), 0);
		ui.heavy("8", x0 + 4, top + 4, Skin.INK);
		ui.center(Skin.symbol("O"), x0 + plate / 2, top + 21, Skin.INK);
		ui.text(Skin.logo("OXYGEN"), x0 + plate + 9, top + 18, Skin.TEXT);
		String who = "Hi " + mc.getUser().getName() + "  ·  Minecraft " + SharedConstants.getCurrentVersion().name();
		ui.text(ui.trim(who, tableW - plate - 12), x0 + plate + 10, top + 31, 0xE0F3F8FB);

		// ---- the table
		int y0 = top + 50;
		for (int i = 0; i < table.size(); i++) {
			float t = Math.clamp(in * 2.2f - i * 0.18f, 0f, 1f);
			tile(table.get(i), x0 + (i % 3) * (tileW + gap), y0 + (i / 3) * (tileH + gap), tileW, tileH, 1 - (1 - t) * (1 - t));
		}

		// ---- back to where you were
		WorldPacks.Pack pack = WorldPacks.current();
		if (last != null || pack != null) {
			int cw = side ? w - x0 - tableW - margin - 8 : 0, cx = x0 + tableW + 8;
			if (cw >= 92) card(cx, y0, Math.min(cw, 220), tileH * 2 + gap, pack);
		}

		// ---- bottom row
		boolean day = Sky.brightBelow();
		Ui.Kind plain = day ? Ui.Kind.DARK : Ui.Kind.GHOST;
		int by = h - 19, bx = x0 - 8;
		bx += ui.button("quit", "Quit", bx, by, 0, 15, plain, true, mc::stop);
		bx += ui.button("lang", "Language", bx, by, 0, 15, plain, true, () -> go(new LanguageSelectScreen(screen, mc.options, mc.getLanguageManager())));
		if (mc.allowsRealms()) bx += ui.button("realms", "Realms", bx, by, 0, 15, plain, true, () -> go(new RealmsMainScreen(screen)));
		int space = w - bx - margin - 6, soft = day ? 0xB40A1620 : 0xB4F3F8FB;
		for (String note : new String[]{"OXYGEN " + Oxygen.version() + "  ·  Minecraft © Mojang. Not an official Minecraft product", "Not an official Minecraft product  ·  " + Oxygen.version(), "Not an official Minecraft product"}) {
			if (ui.width(Skin.body(note)) > space) continue;
			ui.right(Skin.body(note), w - margin, by + 4, soft);
			break;
		}
		ui.end(w, h);
	}

	private void tile(Element e, int x, int y, int w, int h, float shownPart) {
		if (shownPart <= 0.01f) return;
		String id = "el:" + e.symbol;
		boolean hot = ui.hover(x, y, w, h) || ui.focused(id);
		float t = ui.anim(id, hot, 16);
		int lift = Math.round(2 * t) - Math.round((1 - shownPart) * 8);
		int yy = y - lift;
		int fill = Skin.alpha(Skin.mix(Skin.GLASS, e.color, t), shownPart), ink = Skin.alpha(Skin.mix(Skin.TEXT, Skin.INK, t), shownPart);
		ui.plate(x, yy, w, h, fill);
		ui.fill(x + 1, yy, w - 2, 2, Skin.alpha(e.color, shownPart));
		ui.heavy(String.valueOf(e.number), x + 6, yy + 7, Skin.alpha(Skin.mix(Skin.MUTED, Skin.INK, t), shownPart));
		boolean tall = h >= 56;
		ui.text(Skin.symbol(e.symbol), x + 6, yy + h - (tall ? 30 : 26), Skin.alpha(Skin.mix(e.color, Skin.INK, t), shownPart));
		ui.text(ui.trim(e.name, w - 10), x + 6, yy + h - 13, ink);
		if (ui.focused(id)) ui.edge(x - 1, yy - 1, w + 2, h + 2, Skin.TEXT);
		ui.zone(id, x, y - 2, w, h + 2, e.act);
	}

	private void card(int x, int y, int w, int h, WorldPacks.Pack pack) {
		ui.panel(x, y, w, h, Skin.GLASS, Skin.LINE);
		if (pack != null) {
			ui.text("Modded world", x + 9, y + 10, Skin.MUTED);
			ui.heavy(ui.trim(pack.name, w - 18), x + 9, y + 23, Skin.TEXT);
			ui.wrap(pack.mods.size() + " mods running. Your normal game is one click away.", x + 9, y + 38, w - 18, Skin.MUTED, 4);
			ui.button("resume", "Play", x + 9, y + h - 27, w - 18, 18, Ui.Kind.PRIMARY, true, () -> WorldPacks.enter(screen));
			return;
		}
		ui.text("Jump back in", x + 9, y + 10, Skin.MUTED);
		ui.heavy(ui.trim(last.name(), w - 18), x + 9, y + 23, Skin.TEXT);
		ui.wrap(last.detail(), x + 9, y + 38, w - 18, Skin.MUTED, 3);
		ui.button("resume", "Play", x + 9, y + h - 27, w - 18, 18, Ui.Kind.PRIMARY, true, () -> LastPlayed.play(mc, screen, last));
	}
}
