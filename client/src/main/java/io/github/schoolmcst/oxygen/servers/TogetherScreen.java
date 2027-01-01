package io.github.schoolmcst.oxygen.servers;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** The page for it: set it up, open the world, send the address, and say who may come in. */
public final class TogetherScreen extends OxScreen {
	private long copied;

	public TogetherScreen(Screen back) { super("Play together", back); }

	@Override
	protected void paint(Ui ui) {
		if (!Together.possible(minecraft)) {
			onClose();
			return;
		}
		Together.State st = Together.state(minecraft);
		int w = Math.min(330, width - 24), h = Math.min(st == Together.State.OPEN ? 226 : 186, height - 16), x = (width - w) / 2, y = (height - h) / 2;
		ui.page(x, y, w, h);
		header(ui, "Play together", ui.trimSmall(minecraft.getSingleplayerServer().getWorldData().getLevelName(), w - 80), x + 12, y + 12);
		int cx = x + 16, cw = w - 32, cy = y + 44, by = y + h - 33;
		switch (st) {
			case MISSING -> {
				point(ui, Sign.LINK, "Your world gets an address for friends. No server needed.", cx, cy, cw);
				point(ui, Sign.USER, "Nobody gets in before you say yes.", cx, cy + 24, cw);
				point(ui, Sign.CLOUD, "It runs over e4mc, a free mod and service by other people. The game restarts once to add it.", cx, cy + 48, cw);
				if (Together.busy) {
					ui.bar(cx, by + 6, cw, 7, Together.share);
					ui.small(Together.share < 1 ? "Getting e4mc…" : "Starting the game again…", cx, by - 7, Skin.MUTED);
				} else {
					if (Together.hadTrouble()) ui.small(ui.trimSmall(Together.problem(), cw), cx, by - 13, Skin.WARN);
					ui.button("get", "Set it up", x + w - 112, by, 98, 19, Ui.Kind.PRIMARY, true, () -> Together.get(minecraft));
				}
			}
			case CLOSED, TROUBLE -> {
				if (st == Together.State.TROUBLE) ui.wrap(Together.problem(), cx, cy, cw, Skin.WARN, 2);
				else ui.wrap("Open this world, send the address to your friends, and they can join from anywhere.", cx, cy, cw, Skin.MUTED, 2);
				int ry = flip(ui, "Ask me before somebody gets in", "together.ask", true, cx, cy + 28, cw);
				flip(ui, "Friends may use cheats", "together.cheats", false, cx, ry, cw);
				ui.button("open", st == Together.State.TROUBLE ? "Try again" : "Open my world", x + w - 126, by, 112, 19, Ui.Kind.PRIMARY, true, () -> {
					Together.close(minecraft);
					Together.open(minecraft);
				});
			}
			case OPENING -> {
				ui.wrap("Getting an address for your world…", cx, cy + 20, cw, Skin.TEXT, 1);
				float p = (float) (0.5 + 0.5 * Math.sin(System.nanoTime() / 4e8));
				ui.bar(cx, cy + 40, cw, 7, 0);
				ui.lit(cx + (cw - 50) * p, cy + 40, 50, 7, 3.5f, 1f, 0f);
				ui.button("stop", "Stop", x + 14, by, 60, 19, Ui.Kind.GLASS, true, () -> Together.close(minecraft));
			}
			case OPEN -> open(ui, x, w, cx, cy, cw, by);
		}
	}

	private void open(Ui ui, int x, int w, int cx, int cy, int cw, int by) {
		boolean done = System.nanoTime() - copied < 2_500_000_000L && copied != 0;
		ui.slab(cx, cy, cw, 30, 6, 0x90060812);
		ui.lit(cx, cy, cw, 30, 6, 0, 1);
		ui.sign(Sign.LINK, cx + 15, cy + 15, 13, Skin.TEXT);
		ui.text(Skin.heavy(ui.trimHeavy(Together.address(), cw - 104)), cx + 28, cy + 11, Skin.TEXT);
		ui.button("copy", done ? Sign.CHECK : Sign.COPY, done ? "Copied" : "Copy", cx + cw - 68, cy + 6, 62, 18, Ui.Kind.PRIMARY, true, () -> {
			minecraft.keyboardHandler.setClipboard(Together.address());
			copied = System.nanoTime();
		});
		ui.small(ui.trimSmall("Send it to your friends. They join it like any other server.", cw), cx, cy + 36, Skin.MUTED);

		int y = cy + 52, room = by - 6 - y;
		List<Together.Guest> wait = Together.waiting();
		List<PlayerInfo> here = here();
		y = y - ui.startScroll("guests", cx, y, cw, room);
		int start = y;
		for (Together.Guest g : wait) {
			ui.slab(cx, y, cw, 22, 5, Skin.alpha(Skin.SUN, 0.13f));
			ui.frame(cx, y, cw, 22, 5, Skin.alpha(Skin.SUN, 0.5f));
			ui.text(Skin.heavy(ui.trimHeavy(g.name(), 90)), cx + 10, y + 7, Skin.TEXT);
			ui.small("wants to come in", cx + 16 + ui.width(Skin.heavy(ui.trimHeavy(g.name(), 90))), y + 8, Skin.MUTED);
			ui.button("yes" + g.name(), "Let in", cx + cw - 52, y + 2, 49, 18, Ui.Kind.PRIMARY, true, () -> Together.letIn(g));
			ui.button("no" + g.name(), "No", cx + cw - 84, y + 2, 29, 18, Ui.Kind.GLASS, true, () -> Together.turnAway(g));
			y += 26;
		}
		for (PlayerInfo p : here) {
			ui.slab(cx, y, cw, 22, 5, Skin.white(0.055f));
			Identifier skin = p.getSkin().body().texturePath();
			ui.picture(skin, cx + 5, y + 5, 12, 2.6f, 8, 8, 8, 64, 64);
			if (p.showHat()) ui.picture(skin, cx + 5, y + 5, 12, 2.6f, 40, 8, 8, 64, 64);
			ui.text(ui.trim(p.getProfile().name(), cw - 110), cx + 24, y + 7, Skin.TEXT);
			ui.button("away" + p.getProfile().name(), "Send away", cx + cw - 68, y + 2, 65, 18, Ui.Kind.GHOST, true, () -> Together.sendAway(minecraft, p.getProfile().id()));
			y += 25;
		}
		if (wait.isEmpty() && here.isEmpty()) ui.small("Nobody is here yet. Keep playing, you'll see it when somebody comes.", cx, y + 4, Skin.MUTED);
		ui.endScroll("guests", cx, by - 6 - room, cw, room, y - start);
		ui.button("close", "Close my world", x + 14, by, 92, 19, Ui.Kind.GLASS, true, () -> Together.close(minecraft));
		ui.button("play", "Keep playing", x + w - 104, by, 90, 19, Ui.Kind.GLASS, true, () -> minecraft.gui.setScreen(null));
	}

	private List<PlayerInfo> here() {
		List<PlayerInfo> all = new ArrayList<>();
		if (minecraft.getConnection() == null || minecraft.player == null) return all;
		for (PlayerInfo p : minecraft.getConnection().getListedOnlinePlayers()) if (!p.getProfile().id().equals(minecraft.player.getUUID())) all.add(p);
		return all;
	}

	private void point(Ui ui, Sign sign, String text, int x, int y, int w) {
		ui.sign(sign, x + 7, y + 5, 13, Skin.SUN);
		ui.wrap(text, x + 22, y + 1, w - 22, Skin.TEXT, 3);
	}

	private int flip(Ui ui, String label, String key, boolean def, int x, int y, int w) {
		boolean on = Config.bool(key, def);
		ui.slab(x, y, w, 22, Skin.white(0.055f));
		ui.frame(x, y, w, 22, Skin.white(0.07f));
		ui.text(label, x + 11, y + 7, Skin.TEXT);
		ui.toggle("t" + key, on, x + w - 30, y + 5);
		ui.zone("z" + key, x, y, w, 22, () -> Config.set(key, !on));
		return y + 26;
	}
}
