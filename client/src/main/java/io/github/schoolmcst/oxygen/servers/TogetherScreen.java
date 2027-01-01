package io.github.schoolmcst.oxygen.servers;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import io.github.schoolmcst.oxygen.worlds.WorldPacks;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
		int w = Math.min(330, width - 24), h = Math.min(228, height - 16), x = (width - w) / 2, y = (height - h) / 2;
		ui.page(x, y, w, h);
		header(ui, "Play together", ui.trimSmall(minecraft.getSingleplayerServer().getWorldData().getLevelName(), w - 80), x + 12, y + 12);
		int cx = x + 16, cw = w - 32, cy = y + 46, by = y + h - 33;
		switch (st) {
			case CLOSED, TROUBLE -> {
				if (st == Together.State.TROUBLE) {
					ui.slab(cx, cy, cw, 42, 6, Skin.alpha(Skin.WARN, 0.10f));
					ui.frame(cx, cy, cw, 42, 6, Skin.alpha(Skin.WARN, 0.45f));
					ui.wrap(Together.problem(), cx + 12, cy + 10, cw - 24, Skin.TEXT, 2);
				} else {
					point(ui, Sign.LINK, "Friends join this world from anywhere. No server needed.", cx, cy, cw);
					point(ui, Sign.USER, WorldPacks.current() != null ? "They need the same version with the same mods." : "They need nothing but the game, in the same version.", cx, cy + 23, cw);
				}
				int ry = flip(ui, "Ask me before somebody gets in", "together.ask", true, cx, cy + 50, cw);
				ry = flip(ui, "Friends may use cheats", "together.cheats", false, cx, ry, cw);
				Map<UUID, String> in = Together.friends();
				if (!in.isEmpty()) {
					int bw = ui.button("forget", "Ask again", cx + cw - 62, ry + 1, 62, 15, Ui.Kind.GHOST, true, Together::forget);
					ui.small(ui.trimSmall(String.join(", ", in.values()) + (in.size() == 1 ? " comes" : " come") + " in without asking", cw - bw - 8), cx + 2, ry + 5, Skin.MUTED);
				}
				ui.small(ui.trimSmall("Runs over e4mc, a free service by others", cw - 124), cx, by + 7, Skin.white(0.45f));
				ui.button("open", st == Together.State.TROUBLE ? "Try again" : "Open my world", x + w - 126, by, 112, 19, Ui.Kind.PRIMARY, true, () -> Together.open(minecraft));
			}
			case GETTING, OPENING -> {
				boolean get = st == Together.State.GETTING;
				ui.center(Skin.heavy(get ? "Getting what this needs" : "Getting an address"), x + w / 2, cy + 34, Skin.TEXT);
				ui.center(Skin.small(get ? "Only the first time, about 4 MB" : "This takes a few seconds"), x + w / 2, cy + 48, Skin.MUTED);
				float p = (float) (0.5 + 0.5 * Math.sin(System.nanoTime() / 4e8));
				ui.bar(cx + 30, cy + 66, cw - 60, 7, get ? Together.share() : 0);
				if (!get) ui.lit(cx + 30 + (cw - 110) * p, cy + 66, 50, 7, 3.5f, 1, 0);
				else return;
				ui.button("stop", "Stop", x + w / 2 - 35, by, 70, 19, Ui.Kind.GLASS, true, () -> Together.close(minecraft));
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
			ui.small("wants to come in", cx + 16 + ui.width(Skin.heavy(ui.trimHeavy(g.name(), 90))), y + 7, Skin.MUTED);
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
