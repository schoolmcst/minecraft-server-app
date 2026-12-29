package io.github.schoolmcst.oxygen.menu;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.mojang.realmsclient.RealmsMainScreen;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Person;
import io.github.schoolmcst.oxygen.servers.LastPlayed;
import io.github.schoolmcst.oxygen.servers.ServerIcon;
import io.github.schoolmcst.oxygen.servers.ServerRows;
import io.github.schoolmcst.oxygen.servers.ServersScreen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Skin.Face;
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

/**
 * The main menu: large tiles with tools on the left, you on the bank of the lake with the button that goes on playing below you, and
 * your servers under that. It has its own units and the window always holds at least 480 by 270 of them, so everything on it grows
 * with the window, whatever the GUI scale is.
 */
public final class TitleMenu {
	private record Tile(String id, Ui.Tool tool, String name, Runnable act) { }

	private record Item(String id, Sign sign, String name, Runnable act) { }

	private static final int COLUMN = 162, TILE_W = 78, TILE_H = 62, GAP = 6, ROW_H = 20, STRIP_H = 50, CARD_H = 25;

	private static LastPlayed.Entry last;
	private static final ServerRows SERVERS = new ServerRows();
	private static long shown, ticked;
	private static float turn;

	public final Ui ui = new Ui();
	private final Screen screen;
	private final Minecraft mc = Minecraft.getInstance();
	private final List<Tile> tiles;
	private final List<Item> small;
	private boolean turning;
	private double moved;
	private long let;

	private float real = 4, k = 1; // one unit in real pixels, and in the game's scaled pixels
	private int w = 480, h = 270, left, right, top, stripX, stripY, stripW, stand, floor;
	private float tall;

	public TitleMenu(Screen screen) {
		this.screen = screen;
		ui.sky = true;
		boolean modded = WorldPacks.current() != null;
		tiles = List.of(
				new Tile("el:Sp", Ui.Tool.SWORD, "Singleplayer", () -> go(new SelectWorldScreen(screen))),
				new Tile("el:Mp", Ui.Tool.AXE, "Multiplayer", () -> go(new ServersScreen(screen))),
				modded ? new Tile("el:Ex", Ui.Tool.PICKAXE, "Leave modded", () -> WorldPacks.leave(screen)) : new Tile("el:Mw", Ui.Tool.PICKAXE, "Modded", () -> go(new PacksScreen(screen))),
				new Tile("el:Co", Ui.Tool.CAPE, "Cosmetics", this::wardrobe));
		Item language = new Item("lang", Sign.GLOBE, "Language", () -> go(new LanguageSelectScreen(screen, mc.options, mc.getLanguageManager()))), quit = new Item("quit", Sign.QUIT, "Quit", mc::stop);
		small = mc.allowsRealms() ? List.of(language, new Item("realms", Sign.CASTLE, "Realms", () -> go(new RealmsMainScreen(screen))), quit) : List.of(language, quit);
		LastPlayed.find(mc, e -> last = e);
		Oxygen.guard("Your servers", () -> SERVERS.keep(4));
		if (shown == 0) shown = System.nanoTime();
	}

	public static boolean enabled() { return Config.bool("look.title", true); }

	private void go(Screen s) { mc.gui.setScreen(s); }

	private void wardrobe() { go(new ClientMenu(screen, ClientMenu.Page.COSMETICS)); }

	private void measure() {
		Window win = mc.getWindow();
		real = Math.min(win.getWidth() / 480f, win.getHeight() / 270f);
		k = real / win.getGuiScale();
		w = Math.round(win.getWidth() / real);
		h = Math.round(win.getHeight() / real);
		int wide = w - 480, high = h - 270; // more room than needed, on one of the two sides
		left = 24 + Math.round(wide * 0.16f);
		right = w - 24 - Math.round(wide * 0.16f);
		top = 16 + Math.round(high * 0.36f);
		stripW = Math.min(right - left - COLUMN - 18, 336);
		stripX = right - stripW;
		stripY = h - 14 - STRIP_H - Math.round(high * 0.30f);
		stand = stripX + stripW / 2;
		floor = stripY - 42;
		tall = 126 + Math.min(26, high * 0.3f);
	}

	public void background(GuiGraphicsExtractor g) {
		measure();
		Sky.title(g, real, (left + COLUMN + stand - 30) / 2f, floor - 21.5f, stand, floor, left);
	}

	public void draw(GuiGraphicsExtractor g) {
		measure();
		long now = System.nanoTime();
		if (now - ticked > 50_000_000L) {
			ticked = now;
			Oxygen.guard("Your servers", SERVERS::tick);
		}
		float in = Math.clamp((now - shown) / 8e8f, 0f, 1f);
		g.pose().pushMatrix();
		g.pose().scale(k, k);
		Skin.zoom(k);
		ui.scale = k;
		ui.begin(g);

		ui.wordmark(left, top, 1.25f, in);
		int y = top + 36;
		for (int i = 0; i < tiles.size(); i++) tile(tiles.get(i), left + i % 2 * (TILE_W + GAP), y + i / 2 * (TILE_H + GAP), slide(in, i));
		y += 2 * (TILE_H + GAP);
		client(y, slide(in, 4));
		y += ROW_H + GAP;
		int room = small.size() * (ROW_H + GAP);
		options(y, COLUMN - room, slide(in, 5));
		for (int i = 0; i < small.size(); i++) square(small.get(i), left + COLUMN - room + GAP + i * (ROW_H + GAP), y, slide(in, 5));

		character();
		resume(WorldPacks.current(), slide(in, 3));
		you(slide(in, 2));
		servers(slide(in, 5));

		float foot = h - 5.5f;
		int faint = Skin.white(0.78f * in);
		ui.largeOnSky("Minecraft " + SharedConstants.getCurrentVersion().name() + "  ·  OXYGEN " + Oxygen.version(), left, foot, 5.8f, Face.TEXT, faint, 0, 200);
		ui.largeOnSky("Not an official Minecraft product", right, foot, 5.8f, Face.TEXT, faint, 1, 200);

		ui.end(w, h);
		Skin.zoom(1);
		g.pose().popMatrix();
	}

	/** One after the other, soft at the end. */
	private static float slide(float in, int i) {
		float t = Math.clamp(in * 2.2f - i * 0.2f, 0f, 1f);
		return 1 - (1 - t) * (1 - t);
	}

	/** How far the mouse has lit something. */
	private float lit(String id, int x, int y, int w, int h) { return ui.anim(id, ui.hover(x, y, w, h) || ui.focused(id), 16); }

	// ---------------------------------------------------------------- the left side

	private void tile(Tile e, int x, int y, float part) {
		float t = lit(e.id, x, y, TILE_W, TILE_H), dy = (1 - part) * 14 - 2 * t, mid = x + TILE_W / 2f;
		int ink = Skin.white(part * (0.94f + 0.06f * t));
		ui.pane(x, y + dy, TILE_W, TILE_H, part, t);
		ui.tool(e.tool, mid, y + dy + 26, 35 + 5 * t, ink, true);
		ui.large(e.name, mid, y + dy + TILE_H - 7.5f, 9.2f, Face.MEDIUM, ink, 0.5f, TILE_W - 8);
		ui.focus(e.id, x, y + dy, TILE_W, TILE_H);
		ui.zone(e.id, x, y, TILE_W, TILE_H, e.act);
	}

	/** The way into the client menu stands out from the others. */
	private void client(int y, float part) {
		String id = "el:Cl";
		float t = lit(id, left, y, COLUMN, ROW_H), dy = (1 - part) * 10 - t;
		int ink = Skin.white(part);
		ui.pane(left, y + dy, COLUMN, ROW_H, part, 0);
		ui.lit(left, y + dy, COLUMN, ROW_H, (0.42f + 0.34f * t) * part, part);
		ui.sign(Sign.SLIDERS, left + 14, y + dy + ROW_H / 2f, 11, ink);
		ui.large("Client", left + 25, y + dy + 13.2f, 9.2f, Face.MEDIUM, ink, 0, 60);
		ui.large("Mods, HUD, crosshair", left + COLUMN - 9, y + dy + 12.4f, 6.4f, Face.TEXT, Skin.white(0.88f * part), 1, 90);
		ui.focus(id, left, y + dy, COLUMN, ROW_H);
		ui.zone(id, left, y, COLUMN, ROW_H, () -> go(new ClientMenu(screen, ClientMenu.Page.FEATURES)));
	}

	private void options(int y, int wide, float part) {
		String id = "el:Op";
		float t = lit(id, left, y, wide, ROW_H), dy = (1 - part) * 10 - t;
		ui.pane(left, y + dy, wide, ROW_H, part, t);
		ui.sign(Sign.GEAR, left + 14, y + dy + ROW_H / 2f, 11, Skin.white(part));
		ui.large("Options", left + 25, y + dy + 13.2f, 9.2f, Face.MEDIUM, Skin.white(part), 0, wide - 30);
		ui.focus(id, left, y + dy, wide, ROW_H);
		ui.zone(id, left, y, wide, ROW_H, () -> go(new OptionsScreen(screen, mc.options)));
	}

	private void square(Item e, int x, int y, float part) {
		float t = lit(e.id, x, y, ROW_H, ROW_H), dy = (1 - part) * 10 - t;
		ui.pane(x, y + dy, ROW_H, ROW_H, part, t);
		ui.sign(e.sign, x + ROW_H / 2f, y + dy + ROW_H / 2f, 11, Skin.white(part));
		ui.focus(e.id, x, y + dy, ROW_H, ROW_H);
		ui.zone(e.id, x, y, ROW_H, ROW_H, e.act);
		if (ui.hover(x, y, ROW_H, ROW_H)) ui.tip(e.name);
	}

	// ---------------------------------------------------------------- the right side

	/** Back into the last world or onto the last server with one click. */
	private void resume(WorldPacks.Pack pack, float part) {
		int bw = 140, bh = 28, x = stand - bw / 2, y = floor + 6;
		String what = pack == null && last != null ? "Continue" : "Play", name = pack != null ? pack.name : last != null ? last.name() : "Your first world";
		float t = lit("resume", x, y, bw, bh), dy = -t;
		int ink = Skin.alpha(Skin.ink(), part);
		ui.gold(x, y + dy, bw, bh, part, t);
		ui.tool(Ui.Tool.PLAY, x + 16, y + dy + bh / 2f - 1, 12, ink, false);
		ui.large(what, x + 29, y + dy + 12.6f, 10, Face.CHUNKY, ink, 0, bw - 38);
		ui.large(name, x + 29, y + dy + 21.6f, 6.6f, Face.MEDIUM, Skin.alpha(ink, 0.86f), 0, bw - 38);
		ui.focus("resume", x, y + dy, bw, bh, 1);
		ui.zone("resume", x, y, bw, bh, pack != null ? () -> WorldPacks.enter(screen) : last != null ? () -> LastPlayed.play(mc, screen, last) : () -> go(new SelectWorldScreen(screen)));
	}

	/** Your name and face; a click changes what you wear. */
	private void you(float part) {
		String name = mc.getUser().getName();
		boolean in = mc.getUser().getAccessToken().length() > 100; // the token of a real sign-in is long
		int bw = Math.clamp(Math.round(ui.large(name, 0, 0, 9.2f, Face.MEDIUM, 0, 0)) + 42, 96, 142), bh = 30, x = right - bw;
		float t = lit("you", x, top, bw, bh), y = top - (1 - part) * 10;
		ui.pane(x, y, bw, bh, part, t);
		if (part > 0.6f) Person.face(ui, x + 15, y + 15, 20);
		ui.large(name, x + 31, y + 14, 9.2f, Face.MEDIUM, Skin.white(part), 0, bw - 38);
		ui.slab(x + 31.5f, y + 18.7f, 3.6f, 3.6f, 1.8f, Skin.alpha(in ? Skin.MINT : 0xFF8790AC, part));
		ui.large(in ? "Signed in" : "Offline", x + 38, y + 22.8f, 6.4f, Face.TEXT, Skin.white(0.80f * part), 0);
		ui.focus("you", x, y, bw, bh);
		ui.zone("you", x, top, bw, bh, this::wardrobe);
	}

	private void servers(float part) {
		List<ServerRows.Row> rows = SERVERS.rows;
		int slots = Math.max(3, (stripW - 12) / 84), cw = (stripW - 16 - (slots - 1) * 4) / slots;
		float dy = (1 - part) * 10;
		ui.pane(stripX, stripY + dy, stripW, STRIP_H, part, 0);
		ui.large("Your servers", stripX + 10, stripY + dy + 12.2f, 7.4f, Face.MEDIUM, Skin.white(part), 0);
		int ax = right - 58, ay = stripY + 3;
		float t = lit("allservers", ax, ay, 54, 12);
		int ink = Skin.white((0.80f + 0.20f * t) * part);
		if (t > 0) ui.slab(ax, ay + dy, 54, 12, 6, Skin.white(0.12f * t));
		ui.large("All servers", right - 16, stripY + dy + 11.8f, 6.4f, Face.TEXT, ink, 1);
		ui.sign(Sign.NEXT, right - 11, stripY + dy + 9.2f, 6, ink);
		ui.focus("allservers", ax, ay, 54, 12, 6);
		ui.zone("allservers", ax, ay, 54, 12, () -> go(new ServersScreen(screen)));
		int y = stripY + 18;
		float size = ui.same(rows.stream().limit(slots).map(r -> r.data.name).toList(), 7.8f, Face.MEDIUM, cw - 30);
		for (int i = 0; i < Math.min(slots, rows.size() + 1); i++) {
			int x = stripX + 8 + i * (cw + 4);
			if (i < rows.size()) server(rows.get(i), "server" + i, x, y, cw, dy, part, size);
			else add(x, y, cw, dy, part);
		}
	}

	private void server(ServerRows.Row r, String id, int x, int y, int cw, float dy, float part, float size) {
		float t = lit(id, x, y, cw, CARD_H);
		ui.slab(x, y + dy, cw, CARD_H, Skin.white(0.07f * part));
		ui.lit(x, y + dy, cw, CARD_H, 0.32f * t, 0);
		ui.frame(x, y + dy, cw, CARD_H, Skin.white(0.09f * part * (1 - t)));
		ui.lit(x, y + dy, cw, CARD_H, 0, t);
		if (part > 0.6f) ServerIcon.draw(ui, r, x + 4, y + dy + 4, 17);
		ui.largeSame(r.data.name, x + 26, y + dy + 11.2f, size, Face.MEDIUM, Skin.white(part), cw - 30);
		int dot = r.on() ? Skin.MINT : r.off() ? 0xFF8790AC : Skin.SUN;
		ui.slab(x + 26.3f, y + dy + 16, 3, 3, 1.5f, Skin.alpha(dot, part));
		String line = r.on() ? r.data.players != null ? r.data.players.online() + " online" : "Online" : r.off() ? "Offline" : "Checking";
		ui.large(line, x + 31.5f, y + dy + 19.5f, 5.8f, Face.TEXT, Skin.white(0.80f * part), 0, cw - 35);
		ui.focus(id, x, y, cw, CARD_H);
		ui.zone(id, x, y, cw, CARD_H, () -> ServersScreen.join(mc, screen, r.data));
	}

	private void add(int x, int y, int cw, float dy, float part) {
		float t = lit("addserver", x, y, cw, CARD_H);
		ui.slab(x, y + dy, cw, CARD_H, Skin.white(0.10f * t * part));
		ui.frame(x, y + dy, cw, CARD_H, Skin.white((0.12f + 0.40f * t) * part));
		int ink = Skin.white((0.62f + 0.38f * t) * part);
		ui.sign(Sign.PLUS, x + 12, y + dy + CARD_H / 2f, 9, ink);
		ui.large("Add a server", x + 22, y + dy + 14.6f, 6.4f, Face.TEXT, ink, 0, cw - 25);
		ui.focus("addserver", x, y, cw, CARD_H);
		ui.zone("addserver", x, y, cw, CARD_H, () -> go(new ServersScreen(screen).adding()));
	}

	// ---------------------------------------------------------------- you

	/** Your character looks at the mouse. Drag it to turn it around, click it to change what it wears. */
	private void character() {
		float ago = (System.nanoTime() - let) / 1e9f;
		if (!turning && ago > 4) { // after a while it turns back to you
			float home = Math.round(turn / 360) * 360f;
			turn += (home - turn) * Math.min(1, (ago - 4) * 0.03f);
		}
		if (!turning && over(ui.mx, ui.my)) {
			ui.g.requestCursor(CursorTypes.POINTING_HAND);
			ui.tip("Change what you wear");
		}
		float dx = (ui.mx - stand) / 240f, dy = (ui.my - (floor - tall * 0.88f)) / 150f;
		float x = stand + Sky.swayX() / real, y = floor + Sky.swayY() / real;
		ui.slab(x - 25, y - 1, 50, 3, 0, 0x6004060F);
		ui.g.nextStratum();
		Person.draw(ui.g, x * k, y * k, tall * k, turn + 9, Math.clamp(dx, -1f, 1f), Math.clamp(dy, -1f, 1f));
		ui.g.nextStratum();
	}

	private boolean over(double x, double y) { return Math.abs(x - stand) < tall * 0.27f && y > floor - tall * 1.03f && y < floor; }

	public boolean click(double x, double y, int button) {
		if (ui.click(x, y, button)) return true;
		if (button != 0 || !over(x / k, y / k)) return false;
		turning = true;
		moved = 0;
		return true;
	}

	public boolean drag(double dx) {
		if (!turning) return false;
		turn += (float) (dx / k * 1.2);
		moved += Math.abs(dx / k);
		return true;
	}

	public void release() {
		if (!turning) return;
		turning = false;
		let = System.nanoTime();
		if (moved < 3) {
			Ui.sound();
			wardrobe();
		}
	}
}
