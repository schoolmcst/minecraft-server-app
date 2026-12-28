package io.github.schoolmcst.oxygen.menu;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.mojang.realmsclient.RealmsMainScreen;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Person;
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

/**
 * The main menu: large panes of glass on the left, you on the right, islands in the sky behind both. It has its own units and
 * the window always holds at least 480 by 270 of them, so everything on it grows with the window, whatever the GUI scale is.
 */
public final class TitleMenu {
	private record Item(String id, int icon, String name, Runnable act) { }

	private static final int ROW_W = 246, ROW_H = 38, GAP = 6, SMALL_W = 78, SMALL_H = 28;
	/** How large you are; the ledge in the pictures was made for this size. */
	private static final float TALL = 0.62f * 270;

	private static LastPlayed.Entry last;
	private static long shown;
	private static float turn;

	public final Ui ui = new Ui();
	private final Screen screen;
	private final Minecraft mc = Minecraft.getInstance();
	private final List<Item> play, more;
	private boolean turning;
	private double moved;
	private long let;

	private float real = 4, k = 1; // one unit in real pixels, and in the game's scaled pixels
	private int w = 480, h = 270, left, top, stand, floor;

	public TitleMenu(Screen screen) {
		this.screen = screen;
		boolean modded = WorldPacks.current() != null;
		play = List.of(
				new Item("Sp", Ui.WORLD, "Singleplayer", () -> go(new SelectWorldScreen(screen))),
				new Item("Mp", Ui.FRIENDS, "Multiplayer", () -> go(new ServersScreen(screen))),
				modded ? new Item("Ex", Ui.MODDED, "Leave modded world", () -> WorldPacks.leave(screen)) : new Item("Mw", Ui.MODDED, "Modded worlds", () -> go(new PacksScreen(screen))));
		more = List.of(
				new Item("Co", Ui.WEAR, "Cosmetics", this::wardrobe),
				new Item("Cl", Ui.SLIDERS, "Client", () -> go(new ClientMenu(screen, ClientMenu.Page.FEATURES))),
				new Item("Op", Ui.GEAR, "Options", () -> go(new OptionsScreen(screen, mc.options))));
		LastPlayed.find(mc, e -> last = e);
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
		int wide = w - 480, tall = h - 270; // more room than needed, on one of the two sides
		left = 26 + Math.round(wide * 0.18f);
		stand = w - 118 - Math.round(wide * 0.18f);
		top = 22 + Math.round(tall * 0.40f);
		floor = h - 54 - Math.round(tall * 0.30f);
	}

	public void background(GuiGraphicsExtractor g) {
		measure();
		Sky.title(g, real, stand, floor);
	}

	public void draw(GuiGraphicsExtractor g) {
		measure();
		float in = Math.clamp((System.nanoTime() - shown) / 7e8f, 0f, 1f);
		g.pose().pushMatrix();
		g.pose().scale(k, k);
		Skin.zoom(k);
		ui.scale = k;
		ui.begin(g);

		ui.wordmark(left, top, in);
		ui.largeOnSky("Hi " + mc.getUser().getName() + "  ·  Minecraft " + SharedConstants.getCurrentVersion().name(), left + 1, top + 45.5f, 9.6f, false, Skin.white(0.95f * in), 0);
		int y = top + 58;
		for (int i = 0; i < play.size(); i++) row(play.get(i), left, y + i * (ROW_H + GAP), slide(in, i));
		y += play.size() * (ROW_H + GAP);
		for (int i = 0; i < more.size(); i++) small(more.get(i), left + i * (SMALL_W + GAP), y, slide(in, i + 3));

		character();
		WorldPacks.Pack pack = WorldPacks.current();
		if (last != null || pack != null) resume(pack, in);

		// ---- bottom row
		float x = left + 1;
		x = link("quit", "Quit", x, in, mc::stop);
		x = link("lang", "Language", x, in, () -> go(new LanguageSelectScreen(screen, mc.options, mc.getLanguageManager())));
		if (mc.allowsRealms()) x = link("realms", "Realms", x, in, () -> go(new RealmsMainScreen(screen)));
		ui.largeOnSky("Not an official Minecraft product  ·  " + Oxygen.version(), w - 26, h - 8, 7, false, Skin.white(0.85f * in), 1);

		ui.end(w, h);
		Skin.zoom(1);
		g.pose().popMatrix();
	}

	/** One after the other, soft at the end. */
	private static float slide(float in, int i) {
		float t = Math.clamp(in * 2.2f - i * 0.2f, 0f, 1f);
		return 1 - (1 - t) * (1 - t);
	}

	private void row(Item e, int x, int y, float part) {
		String id = "el:" + e.id;
		float t = ui.anim(id, ui.hover(x, y, ROW_W, ROW_H) || ui.focused(id), 15);
		int ink = Skin.alpha(Skin.mix(Skin.TEXT, Skin.INK, t), part);
		ui.g.pose().pushMatrix();
		ui.g.pose().translate((part - 1) * 18 + 3 * t, 0);
		ui.pane(x, y, ROW_W, ROW_H, 12, part, t);
		ui.icon(e.icon, x + 12, y + (ROW_H - 21) / 2f, 21, ink);
		ui.large(ui.trimLarge(e.name, 16.5f, true, ROW_W - 56), x + 44, y + ROW_H / 2f + 5.8f, 16.5f, true, ink, 0);
		ui.focus(id, x, y, ROW_W, ROW_H, 12);
		ui.g.pose().popMatrix();
		ui.zone(id, x, y, ROW_W, ROW_H, e.act);
	}

	private void small(Item e, int x, int y, float part) {
		String id = "el:" + e.id;
		float t = ui.anim(id, ui.hover(x, y, SMALL_W, SMALL_H) || ui.focused(id), 15);
		int ink = Skin.alpha(Skin.mix(Skin.TEXT, Skin.INK, t), part);
		ui.g.pose().pushMatrix();
		ui.g.pose().translate((part - 1) * 18, -1.5f * t);
		ui.pane(x, y, SMALL_W, SMALL_H, 10, part, t);
		ui.icon(e.icon, x + 7.5f, y + (SMALL_H - 12.5f) / 2f, 12.5f, ink);
		ui.large(e.name, x + 23.5f, y + SMALL_H / 2f + 3.2f, 9, true, ink, 0);
		ui.focus(id, x, y, SMALL_W, SMALL_H, 10);
		ui.g.pose().popMatrix();
		ui.zone(id, x, y, SMALL_W, SMALL_H, e.act);
	}

	private float link(String id, String name, float x, float in, Runnable act) {
		int zx = Math.round(x) - 6, zy = h - 21, zw = Math.round(ui.largeWidth(name, 8.8f, true)) + 12;
		float t = ui.anim(id, ui.hover(zx, zy, zw, 16) || ui.focused(id), 15);
		ui.round(zx, zy, zw, 16, 8, Skin.white(0.22f * t));
		ui.focus(id, zx, zy, zw, 16, 8);
		ui.largeOnSky(name, x, h - 10, 8.8f, true, Skin.white((0.92f + 0.08f * t) * in), 0);
		ui.zone(id, zx, zy, zw, 16, act);
		return x + zw + 8;
	}

	/** Back into the last world or onto the last server with one click. */
	private void resume(WorldPacks.Pack pack, float in) {
		int bw = 162, bh = 29, x = Math.min(stand - bw / 2 + 5, w - 26 - bw), y = floor + 6;
		String what = pack != null ? "Play" : "Continue", name = pack != null ? pack.name : last.name();
		float t = ui.anim("resume", ui.hover(x, y, bw, bh) || ui.focused("resume"), 15);
		ui.g.pose().pushMatrix();
		ui.g.pose().translate(0, -1.5f * t);
		ui.shadow(x, y, bw, bh, bh / 2, in);
		ui.round(x, y, bw, bh, bh / 2, Skin.white((0.90f + 0.10f * t) * in));
		ui.icon(Ui.PLAY, x + 13, y + (bh - 12) / 2f, 12, Skin.alpha(Skin.INK, in));
		float used = 30 + ui.large(what, x + 30, y + bh / 2f + 4.1f, 11.5f, true, Skin.alpha(Skin.INK, in), 0);
		ui.large(ui.trimLarge(name, 9, false, bw - used - 23), x + bw - 15, y + bh / 2f + 3.4f, 9, false, Skin.alpha(Skin.INK, 0.72f * in), 1);
		ui.focus("resume", x, y, bw, bh, bh / 2);
		ui.g.pose().popMatrix();
		ui.zone("resume", x, y, bw, bh, pack != null ? () -> WorldPacks.enter(screen) : () -> LastPlayed.play(mc, screen, last));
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
		float dx = (ui.mx - stand) / 240f, dy = (ui.my - (floor - TALL * 0.88f)) / 150f;
		ui.g.nextStratum();
		Person.draw(ui.g, stand * k + Sky.swayX() * k / real, floor * k + Sky.swayY() * k / real, TALL * k, turn + 9, Math.clamp(dx, -1f, 1f), Math.clamp(dy, -1f, 1f));
		ui.g.nextStratum();
	}

	private boolean over(double x, double y) {
		return Math.abs(x - stand) < TALL * 0.27f && y > floor - TALL * 1.03f && y < floor;
	}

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
