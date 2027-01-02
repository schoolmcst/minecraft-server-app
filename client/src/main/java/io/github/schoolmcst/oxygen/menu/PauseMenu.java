package io.github.schoolmcst.oxygen.menu;

import com.mojang.blaze3d.platform.Window;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.features.NewYear;
import io.github.schoolmcst.oxygen.servers.ServerIcon;
import io.github.schoolmcst.oxygen.servers.ServersScreen;
import io.github.schoolmcst.oxygen.servers.Talk;
import io.github.schoolmcst.oxygen.servers.TalkScreen;
import io.github.schoolmcst.oxygen.servers.Together;
import io.github.schoolmcst.oxygen.servers.TogetherScreen;
import io.github.schoolmcst.oxygen.ui.Photo;
import io.github.schoolmcst.oxygen.photo.StudioScreen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Skin.Face;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.FriendsButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The pause menu: where you are, one gold button back into the game, large tiles, you, and on a server who else is on. The game's own
 * buttons stay on the screen underneath, out of sight, and are pressed from here. So each of them does what the game means it to do,
 * and what other mods add shows up as well. It has its own units like the main menu: the window always holds at least 480 by 270.
 */
public final class PauseMenu {
	/** What the game's buttons are, known by the keys of their texts. */
	private enum Role {
		BACK("menu.returnToGame"), ADVANCEMENTS("gui.advancements"), STATS("gui.stats"), PLAYERS("menu.other_players"), FRIENDS(), WORLD("options.worldOptions.button"),
		OPTIONS("menu.options"), FEEDBACK("menu.sendFeedback"), BUGS("menu.reportBugs"), LEAVE("menu.returnToMenu", "menu.disconnect");

		final List<String> keys;

		Role(String... keys) { this.keys = List.of(keys); }
	}

	private static final int COLUMN = 162, TILE_W = 78, TILE_H = 42, GAP = 6, ROW_H = 20, LIST_W = 112, LIST_ROW = 15, MOST = 9;
	/** Servers put lines into their player list that are no players. */
	private static final Pattern NAME = Pattern.compile("[.*]?\\w{2,16}");

	public final Ui ui = new Ui();
	private final PauseScreen screen;
	private final Minecraft mc = Minecraft.getInstance();
	private final Map<Role, AbstractButton> known = new EnumMap<>(Role.class);
	private final List<AbstractButton> others = new ArrayList<>();
	private final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
	private final Figure you = new Figure(this::wardrobe);
	private final long shown = System.nanoTime();
	private float real = 4, k = 1;
	private int w = 480, h = 270, tileH = TILE_H;

	public PauseMenu(PauseScreen screen) {
		this.screen = screen;
		for (GuiEventListener e : screen.children()) if (e instanceof StringWidget t) t.setVisible(false); // the heading
		gather();
	}

	public static boolean enabled() { return Config.bool("look.pause", true); }

	private static Role role(AbstractButton b) {
		if (b instanceof FriendsButton) return Role.FRIENDS;
		if (b.getMessage().getContents() instanceof TranslatableContents t) for (Role r : Role.values()) if (r.keys.contains(t.getKey())) return r;
		return null;
	}

	/** Takes over the buttons on the screen, also the ones that other mods add a little later. */
	private void gather() {
		for (GuiEventListener e : screen.children()) {
			if (!(e instanceof AbstractButton b) || seen.contains(b) || !b.isVisible() || b.getMessage().getString().isBlank()) continue;
			seen.add(b);
			Role r = role(b);
			if (r != null && !known.containsKey(r)) known.put(r, b);
			else others.add(b);
			b.setVisible(false);
		}
	}

	private static void press(AbstractWidget b) { b.onClick(new MouseButtonEvent(b.getX() + 1, b.getY() + 1, new MouseButtonInfo(0, 0)), false); }

	private void wardrobe() { mc.gui.setScreen(new ClientMenu(screen, ClientMenu.Page.COSMETICS)); }

	/** How far the mouse has lit something. */
	private float lit(String id, int x, int y, int w, int h) { return ui.anim(id, ui.hover(x, y, w, h) || ui.focused(id), 16); }

	/** One after the other, soft at the end. */
	private static float slide(float in, int i) {
		float t = Math.clamp(in * 1.9f - i * 0.15f, 0f, 1f);
		return 1 - (1 - t) * (1 - t);
	}

	public void draw(GuiGraphicsExtractor g) {
		gather();
		Window win = mc.getWindow();
		real = Math.min(win.getWidth() / 480f, win.getHeight() / 270f);
		k = real / win.getGuiScale();
		w = Math.round(win.getWidth() / real);
		h = Math.round(win.getHeight() / real);
		int wide = w - 480, high = h - 270, left = 24 + Math.round(wide * 0.16f), right = w - left;
		float in = Math.clamp((System.nanoTime() - shown) / 3.2e8f, 0f, 1f);
		g.fill(0, 0, screen.width, screen.height, Skin.night(0.34f));
		g.pose().pushMatrix();
		g.pose().scale(k, k);
		Skin.zoom(k);
		ui.scale = k;
		ui.begin(g);

		List<Item> small = small();
		int beside = others.size() > 4 ? 3 : 2, rows = (others.size() + beside - 1) / beside, top = 20 + Math.round(high * 0.36f);
		boolean mine = Together.possible(mc), talk = Talk.missing(mc) != null;
		int need = 36 + 36 + 2 * (TILE_H + GAP) + (mine || talk ? ROW_H + GAP : 0) + (small.isEmpty() ? 0 : ROW_H + GAP) + rows * (ROW_H + GAP - 2) + ROW_H, over = Math.max(0, need - (h - 34));
		tileH = Math.max(24, TILE_H - (over + 1) / 2); // the more other mods bring along, the flatter the tiles get
		int y = Math.max(over > 0 ? 14 : 16, Math.min(top, h - 20 - need));
		place(left, y, slide(in, 0));
		y += 36;
		back(left, y, slide(in, 1));
		y += 28 + GAP + 2;
		tile("client", Sign.SLIDERS, "Client", left, y, slide(in, 2), () -> mc.gui.setScreen(new ClientMenu(screen, ClientMenu.Page.FEATURES)));
		tile("wear", Sign.SHIRT, "Cosmetics", left + TILE_W + GAP, y, slide(in, 2), this::wardrobe);
		y += tileH + GAP;
		tile("servers", Sign.RACK, "Servers", left, y, slide(in, 3), () -> mc.gui.setScreen(new ServersScreen(screen)));
		AbstractButton options = known.get(Role.OPTIONS);
		if (options != null) tile("options", Sign.GEAR, "Options", left + TILE_W + GAP, y, slide(in, 3), () -> press(options));
		y += tileH + GAP;
		if (mine || talk) {
			if (mine) together(left, y, slide(in, 4));
			else wide("talk", Sign.MIC, "Get voice chat", 0, left, y, slide(in, 4), () -> mc.gui.setScreen(new TalkScreen(screen)));
			y += ROW_H + GAP;
		}
		if (!small.isEmpty()) {
			float step = Math.min(48 + GAP, (COLUMN + GAP) / (float) small.size()); // they end where the buttons above them end
			for (int i = 0; i < small.size(); i++) square(small.get(i), left + Math.round(i * step), y, Math.round((i + 1) * step) - Math.round(i * step) - GAP, slide(in, 4));
			y += ROW_H + GAP;
		}
		for (int i = 0; i < others.size(); i++) {
			int row = i / beside, here = Math.min(beside, others.size() - row * beside), wide1 = (COLUMN - (here - 1) * GAP) / here;
			other(others.get(i), "other" + i, left + i % beside * (wide1 + GAP), y + row * (ROW_H + GAP - 2), wide1, slide(in, 5));
		}
		y += rows * (ROW_H + GAP - 2);
		leave(left, y, slide(in, 5));

		List<PlayerInfo> players = players();
		boolean list = !players.isEmpty();
		if (list) list(players, right - LIST_W, top, slide(in, 2));
		you.stand = (left + COLUMN + (list ? right - LIST_W : right)) / 2f + (list ? 0 : 6);
		you.tall = 150 + Math.min(40, high * 0.35f);
		you.floor = Math.min(h - 20, h / 2f + you.tall / 2 + 8);
		you.draw(ui, k, 0, 0);

		float foot = h - 6.5f;
		ui.large("Playing for " + Features.playing(), left, foot, 5.8f, Face.TEXT, Skin.white(0.72f * in), 0, 160);
		float x = right;
		x = word(Role.BUGS, "Report a bug", x, foot, in);
		word(Role.FEEDBACK, "Feedback", x, foot, in);

		ui.end(w, h);
		Skin.zoom(1);
		g.pose().popMatrix();
	}

	// ---------------------------------------------------------------- the left side

	/** Where you are: the world or the server with its picture. */
	private void place(int x, int y, float part) {
		ServerData server = pretend != null ? pretend : mc.getCurrentServer();
		float dy = (1 - part) * -8;
		String name, line, eve = NewYear.line();
		if (server != null || !mc.hasSingleplayerServer()) {
			name = server == null ? "Server" : server.name;
			ClientPacketListener net = mc.getConnection();
			PlayerInfo me = net == null || mc.player == null ? null : net.getPlayerInfo(mc.player.getUUID());
			line = (eve != null ? eve : server != null && server.isLan() ? "On your network" : "Server") + (me == null || me.getLatency() <= 0 ? "" : "  ·  " + me.getLatency() + " ms");
			if (server != null) ServerIcon.draw(ui, server, false, x, y + dy, 24);
			else ServerIcon.plain(ui, name, Sign.RACK, x, y + dy, 24);
		} else {
			name = mc.getSingleplayerServer().getWorldData().getLevelName();
			line = (mc.level == null ? "" : "Day " + (mc.level.getOverworldClockTime() / 24000 + 1) + "  ·  ") + (eve != null ? eve : mc.isPaused() ? "Paused" : "The world goes on");
			Identifier photo = mc.getSingleplayerServer().getWorldScreenshotFile().map(Photo::of).orElse(null);
			if (photo != null) ui.picture(photo, x, y + dy, 24, 6, 0, 0, 64, 64, 64);
			else ServerIcon.plain(ui, name, Sign.GLOBE, x, y + dy, 24);
		}
		ui.large(name, x + 32, y + dy + 11.4f, 11.5f, Face.MEDIUM, Skin.white(part), 0, COLUMN - 32);
		ui.large(line, x + 32, y + dy + 21.6f, 6.6f, Face.TEXT, Skin.white(0.80f * part), 0, COLUMN - 32);
	}

	private void back(int x, int y, float part) {
		float t = lit("back", x, y, COLUMN, 28), dy = (1 - part) * 10 - t;
		int ink = Skin.alpha(Skin.ink(), part);
		ui.gold(x, y + dy, COLUMN, 28, part, t);
		ui.tool(Ui.Tool.PLAY, x + 18, y + dy + 13, 12, ink, false);
		ui.large("Back to game", x + 33, y + dy + 17.4f, 10, Face.CHUNKY, ink, 0, COLUMN - 42);
		ui.focus("back", x, y + dy, COLUMN, 28, 1);
		ui.zone("back", x, y, COLUMN, 28, screen::onClose);
	}

	private void tile(String id, Sign sign, String name, int x, int y, float part, Runnable act) {
		float t = lit(id, x, y, TILE_W, tileH), dy = (1 - part) * 10 - 1.5f * t;
		ui.pane(x, y + dy, TILE_W, tileH, part, t);
		if (tileH >= 34) {
			ui.sign(sign, x + TILE_W / 2f, y + dy + tileH * 0.36f, 15, Skin.white(part));
			ui.large(name, x + TILE_W / 2f, y + dy + tileH - 7.5f, 8.4f, Face.MEDIUM, Skin.white(part), 0.5f, TILE_W - 8);
		} else {
			ui.sign(sign, x + 14, y + dy + tileH / 2f, 12, Skin.white(part));
			ui.large(name, x + 25, y + dy + tileH / 2f + 2.9f, 8, Face.MEDIUM, Skin.white(part), 0, TILE_W - 29);
		}
		ui.focus(id, x, y + dy, TILE_W, tileH);
		ui.zone(id, x, y, TILE_W, tileH, act);
	}

	/** In a world of your own: friends can come along. */
	private void together(int x, int y, float part) {
		Together.State st = Together.state(mc);
		boolean open = st == Together.State.OPEN;
		List<Together.Guest> wait = open ? Together.waiting() : List.of();
		int here = open ? Math.max(0, mc.getSingleplayerServer().getPlayerCount() - 1) : 0;
		String name = !wait.isEmpty() ? wait.getFirst().name() + " wants to come in" : here > 0 ? here == 1 ? "One friend is here" : here + " friends are here" : open ? "Your world is open" : st == Together.State.TROUBLE ? "Open your world again" : "Play together";
		wide("together", Sign.FRIENDS, name, !open ? 0 : wait.isEmpty() ? 0.001f : 0.35f, x, y, part, () -> mc.gui.setScreen(new TogetherScreen(screen)));
	}

	/** A row of its own under the tiles. {@code glow} is how much it is filled with the accent color; above 0 it also has a frame in it. */
	private void wide(String id, Sign sign, String name, float glow, int x, int y, float part, Runnable act) {
		float t = lit(id, x, y, COLUMN, ROW_H), dy = (1 - part) * 10 - t;
		ui.pane(x, y + dy, COLUMN, ROW_H, part, t);
		if (glow > 0) ui.lit(x, y + dy, COLUMN, ROW_H, glow * part, part);
		ui.sign(sign, x + 14, y + dy + ROW_H / 2f, 11, Skin.white(part));
		ui.large(name, x + 25, y + dy + 13.2f, 9.2f, Face.MEDIUM, Skin.white(part), 0, COLUMN - 34);
		ui.focus(id, x, y + dy, COLUMN, ROW_H);
		ui.zone(id, x, y, COLUMN, ROW_H, act);
	}

	/** One of the game's buttons, or one of ours with something to do. */
	private record Item(Sign sign, String name, AbstractButton button, Runnable run) { }

	private List<Item> small() {
		List<Item> all = new ArrayList<>();
		add(all, Role.ADVANCEMENTS, Sign.CROWN, "Advancements");
		add(all, Role.STATS, Sign.BARS, "Statistics");
		add(all, Role.PLAYERS, Sign.USER, "Players");
		add(all, Role.FRIENDS, Sign.FRIENDS, "Friends");
		add(all, Role.WORLD, Sign.GLOBE, "World options");
		if (StudioScreen.possible(mc)) all.add(new Item(Sign.PHOTO, "Photo mode", null, () -> mc.gui.setScreen(new StudioScreen(null))));
		return all;
	}

	private void add(List<Item> all, Role r, Sign sign, String name) {
		AbstractButton b = known.get(r);
		if (b != null && (b.active || r != Role.PLAYERS)) all.add(new Item(sign, name, b, () -> press(b)));
	}

	private void square(Item e, int x, int y, int wide, float part) {
		boolean on = e.button == null || e.button.active;
		float t = on ? lit(e.name, x, y, wide, ROW_H) : 0, dy = (1 - part) * 10 - t;
		ui.pane(x, y + dy, wide, ROW_H, part, t);
		ui.sign(e.sign, x + wide / 2f, y + dy + ROW_H / 2f, 11, Skin.white(on ? part : 0.4f * part));
		if (ui.hover(x, y, wide, ROW_H)) ui.tip(e.name);
		if (!on) return;
		ui.focus(e.name, x, y + dy, wide, ROW_H);
		ui.zone(e.name, x, y, wide, ROW_H, e.run);
	}

	/** A button that some other mod or the server has added. */
	private void other(AbstractButton b, String id, int x, int y, int wide, float part) {
		float t = b.active ? lit(id, x, y, wide, ROW_H - 2) : 0, dy = (1 - part) * 10 - t;
		ui.pane(x, y + dy, wide, ROW_H - 2, part, t);
		ui.large(b.getMessage().getString(), x + wide / 2f, y + dy + 11.8f, 7.4f, Face.MEDIUM, Skin.white(b.active ? part : 0.45f * part), 0.5f, wide - 10);
		if (!b.active) return;
		ui.focus(id, x, y + dy, wide, ROW_H - 2);
		ui.zone(id, x, y, wide, ROW_H - 2, () -> press(b));
	}

	private void leave(int x, int y, float part) {
		AbstractButton b = known.get(Role.LEAVE);
		if (b == null) return;
		float t = b.active ? lit("leave", x, y, COLUMN, ROW_H) : 0, dy = (1 - part) * 10 - t;
		ui.pane(x, y + dy, COLUMN, ROW_H, part, 0);
		ui.slab(x, y + dy, COLUMN, ROW_H, Skin.alpha(0xFFE0483C, 0.42f * t * part));
		ui.frame(x, y + dy, COLUMN, ROW_H, Skin.alpha(0xFFFF8478, t * part));
		ui.sign(Sign.QUIT, x + 14, y + dy + ROW_H / 2f, 11, Skin.white(part));
		ui.large(mc.isLocalServer() ? "Save and quit" : "Disconnect", x + 25, y + dy + 13.2f, 9.2f, Face.MEDIUM, Skin.white(part), 0, COLUMN - 34);
		if (!b.active) return;
		ui.focus("leave", x, y + dy, COLUMN, ROW_H);
		ui.zone("leave", x, y, COLUMN, ROW_H, () -> press(b));
	}

	/** Small words at the lower edge. Returns where the next one to the left ends. */
	private float word(Role r, String text, float x, float base, float part) {
		AbstractButton b = known.get(r);
		if (b == null || !b.active) return x;
		int wide = Math.round(ui.large(text, 0, 0, 5.8f, Face.TEXT, 0, 0)), at = Math.round(x) - wide;
		float t = lit(text, at - 2, Math.round(base) - 8, wide + 4, 11);
		ui.large(text, x, base, 5.8f, Face.TEXT, Skin.white((0.62f + 0.38f * t) * part), 1);
		ui.focus(text, at - 2, base - 7.5f, wide + 4, 10);
		ui.zone(text, at - 2, Math.round(base) - 8, wide + 4, 11, () -> press(b));
		return at - 12;
	}

	// ---------------------------------------------------------------- the right side

	/** Only for the picture tests: a server with these players on it. */
	public static ServerData pretend;
	public static List<PlayerInfo> pretendOn = List.of();

	/** Everybody on this server, you first. Empty while you are alone in a world of your own. */
	private List<PlayerInfo> players() {
		if (pretend != null) return pretendOn;
		ClientPacketListener net = mc.getConnection();
		if (net == null || mc.player == null) return List.of();
		List<PlayerInfo> all = new ArrayList<>();
		for (PlayerInfo p : net.getListedOnlinePlayers()) if (NAME.matcher(p.getProfile().name()).matches()) all.add(p);
		if (all.size() < 2 && mc.isLocalServer()) return List.of();
		all.sort(Comparator.<PlayerInfo, Boolean>comparing(p -> !p.getProfile().id().equals(mc.player.getUUID())).thenComparing(p -> p.getProfile().name(), String.CASE_INSENSITIVE_ORDER));
		return all;
	}

	private void list(List<PlayerInfo> all, int x, int y, float part) {
		int most = Math.min(MOST, (h - 60 - y) / LIST_ROW), n = all.size() > most ? most - 1 : all.size(), rows = all.size() > n ? n + 1 : n;
		float dx = (1 - part) * 10;
		ui.pane(x + dx, y, LIST_W, 24 + rows * LIST_ROW, part, 0);
		ui.large(all.size() == 1 ? "Only you are on" : all.size() + " are on", x + dx + 10, y + 13.4f, 7.6f, Face.MEDIUM, Skin.white(part), 0, LIST_W - 20);
		for (int i = 0; i < n; i++) {
			PlayerInfo p = all.get(i);
			float ry = y + 20 + i * LIST_ROW;
			Identifier skin = p.getSkin().body().texturePath();
			if (part > 0.6f) {
				ui.picture(skin, x + dx + 10, ry, 10, 2.4f, 8, 8, 8, 64, 64);
				if (p.showHat()) ui.picture(skin, x + dx + 10, ry, 10, 2.4f, 40, 8, 8, 64, 64);
			}
			ui.large(p.getProfile().name(), x + dx + 25, ry + 7.6f, 6.8f, Face.TEXT, Skin.white(0.94f * part), 0, LIST_W - 34);
		}
		if (all.size() > n) ui.large("and " + (all.size() - n) + " more", x + dx + 25, y + 20 + n * LIST_ROW + 7.6f, 6.4f, Face.TEXT, Skin.white(0.72f * part), 0, LIST_W - 34);
	}

	// ---------------------------------------------------------------- mouse

	public boolean click(double x, double y, int button) { return ui.click(x, y, button) || you.press(x / k, y / k, button); }

	public boolean drag(double dx) { return you.drag(dx / k); }

	public void release() { you.release(); }
}
