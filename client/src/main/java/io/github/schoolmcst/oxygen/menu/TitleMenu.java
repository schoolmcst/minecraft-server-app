package io.github.schoolmcst.oxygen.menu;

import com.mojang.realmsclient.RealmsMainScreen;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.servers.LastPlayed;
import io.github.schoolmcst.oxygen.servers.ServersScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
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
import net.minecraft.network.chat.Component;

import java.util.List;

/** The main menu: one row of glass with everything you can do, and a way back to where you were. */
public final class TitleMenu {
	private record Element(String symbol, String name, Runnable act) { }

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
				new Element("Sp", "Singleplayer", () -> go(new SelectWorldScreen(screen))),
				new Element("Mp", "Multiplayer", () -> go(new ServersScreen(screen))),
				modded ? new Element("Ex", "Exit mods", () -> WorldPacks.leave(screen)) : new Element("Mw", "Modded", () -> go(new PacksScreen(screen))),
				new Element("Co", "Cosmetics", () -> go(new ClientMenu(screen, ClientMenu.Page.COSMETICS))),
				new Element("Cl", "Client", () -> go(new ClientMenu(screen, ClientMenu.Page.FEATURES))),
				new Element("Op", "Options", () -> go(new OptionsScreen(screen, mc.options))));
		LastPlayed.find(mc, e -> last = e);
		if (shown == 0) shown = System.nanoTime();
	}

	public static boolean enabled() { return Config.bool("look.title", true); }

	private void go(Screen s) { mc.gui.setScreen(s); }

	public void draw(GuiGraphicsExtractor g, int w, int h) {
		ui.begin(g);
		float in = Math.clamp((System.nanoTime() - shown) / 7e8f, 0f, 1f);
		WorldPacks.Pack pack = WorldPacks.current();
		boolean resume = last != null || pack != null;

		// one row where it fits, two on narrow windows
		int gap = 7, margin = 22, per = w >= 370 ? 6 : 3, rows = 6 / per;
		int tileW = Math.min(82, (w - margin * 2 - gap * (per - 1)) / per), tileH = per == 6 ? Math.round(tileW * 1.09f) : 46;
		int rowW = tileW * per + gap * (per - 1), x0 = (w - rowW) / 2;
		float size = Math.clamp(Math.min(w / 427f, h / 240f), 0.8f, 1.45f);
		int name = Math.round(32 * size), pill = 28;
		int tall = name + 15 + 16 + tileH * rows + gap * (rows - 1) + (resume ? 10 + pill : 0);
		int y = Math.max(8, (h - 22 - tall) / 2);

		ui.wordmark(w / 2, y + name / 2, size, in);
		y += name + 2;
		ui.center(Skin.body(ui.trim("Hi " + mc.getUser().getName() + "  ·  Minecraft " + SharedConstants.getCurrentVersion().name(), w - 20)), w / 2, y, Skin.white(0.80f * in));
		y += 29;
		for (int i = 0; i < table.size(); i++) {
			float t = Math.clamp(in * 2.2f - i * 0.18f, 0f, 1f);
			tile(table.get(i), x0 + (i % per) * (tileW + gap), y + (i / per) * (tileH + gap), tileW, tileH, 1 - (1 - t) * (1 - t));
		}
		y += tileH * rows + gap * (rows - 1) + 10;
		if (resume) resume(x0, y, rowW, pill, pack, in);

		// ---- bottom row
		int edge = x0 - margin < 8 ? x0 : margin, by = h - 20, bx = edge - 10;
		bx += ui.button("quit", "Quit", bx, by, 0, 15, Ui.Kind.GHOST, true, mc::stop);
		bx += ui.button("lang", "Language", bx, by, 0, 15, Ui.Kind.GHOST, true, () -> go(new LanguageSelectScreen(screen, mc.options, mc.getLanguageManager())));
		if (mc.allowsRealms()) bx += ui.button("realms", "Realms", bx, by, 0, 15, Ui.Kind.GHOST, true, () -> go(new RealmsMainScreen(screen)));
		for (String note : new String[]{"Not an official Minecraft product  ·  " + Oxygen.version(), "Not an official Minecraft product"}) {
			if (ui.width(Skin.small(note)) > w - bx - edge - 4) continue;
			ui.right(Skin.small(note), w - edge, by + 4, Skin.white(0.72f));
			break;
		}
		ui.end(w, h);
	}

	private void tile(Element e, int x, int y, int w, int h, float part) {
		if (part <= 0.01f) return;
		String id = "el:" + e.symbol;
		float t = ui.anim(id, ui.hover(x, y, w, h) || ui.focused(id), 14);
		int ink = Skin.alpha(Skin.mix(Skin.TEXT, Skin.INK, t), part);
		ui.g.pose().pushMatrix();
		ui.g.pose().translate(0, (1 - part) * 8 - 2.5f * t);
		ui.pane(x, y, w, h, 11, part, t);
		float big = Math.clamp(h / 64f, 1f, 1.35f);
		Skin.zoom(big);
		ui.g.pose().pushMatrix();
		ui.g.pose().translate(x + w / 2f, y + (h < 56 ? h / 2f + 2 : h * 0.52f));
		ui.g.pose().scale(big, big);
		ui.center(Skin.symbol(e.symbol), 0, -5, ink);
		ui.g.pose().popMatrix();
		Skin.zoom(1);
		ui.center(w > 72 ? Skin.body(e.name) : Skin.small(e.name), x + w / 2, y + h - (h < 56 ? 14 : 18), ink);
		ui.focus(id, x, y, w, h, 11);
		ui.g.pose().popMatrix();
		ui.zone(id, x, y - 3, w, h + 3, e.act);
	}

	/** Back to the last world or server with one click. */
	private void resume(int x, int y, int w, int h, WorldPacks.Pack pack, float part) {
		String what = pack != null ? "Modded world" : "Jump back in", name = pack != null ? pack.name : last.name();
		String more = pack != null ? pack.mods.size() + (pack.mods.size() == 1 ? " mod running" : " mods running") : last.detail();
		Runnable act = pack != null ? () -> WorldPacks.enter(screen) : () -> LastPlayed.play(mc, screen, last);
		ui.pane(x, y, w, h, h / 2, part, 0);
		int tx = x + 15, room = w - 15 - 74;
		Component label = Skin.body(what), title = Skin.heavy(ui.trim(name, room - ui.width(label) - 10));
		ui.text(label, tx, y + 10, Skin.white(0.72f * part));
		tx += ui.width(label) + 10;
		ui.text(title, tx, y + 10, Skin.white(part));
		tx += ui.width(title) + 10;
		if (tx + ui.width(Skin.body(more)) < x + w - 70) ui.text(more, tx, y + 10, Skin.white(0.72f * part));
		if (part > 0.6f) ui.button("resume", "Play", x + w - 62, y + 4, 58, h - 8, Ui.Kind.PRIMARY, true, act);
	}
}
