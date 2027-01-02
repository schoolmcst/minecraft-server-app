package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.servers.Talk;
import io.github.schoolmcst.oxygen.servers.Together;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Draws every switched-on on-screen feature. */
public final class HudLayer {
	private static final class Holder { static final Ui UI = new Ui(); }

	/** Space to the edge of the screen. */
	static final int AIR = 4;

	private HudLayer() { }

	public static void draw(GuiGraphicsExtractor g) {
		int[][] game = Room.take();
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.gui.screen() instanceof OxScreen) return;
		Ui ui = Holder.UI;
		ui.begin(g);
		int sw = g.guiWidth(), sh = g.guiHeight();
		if (Features.LOW_HEALTH.on()) glow(ui, mc, sw, sh);
		Oxygen.guard("Waypoints", () -> Waypoints.draw(ui, mc, sw, sh));
		List<Spot> spots = new ArrayList<>();
		for (HudFeature f : Features.HUD) if (f.on()) Oxygen.guard(f.name, () -> {
			Spot p = spot(ui, mc, f, sw, sh, false);
			if (p != null) spots.add(p);
		});
		Oxygen.guard("Making room", () -> makeRoom(spots, game, sw, sh));
		for (Spot p : spots) Oxygen.guard(p.f.name, () -> paint(ui, mc, p, false));
		Oxygen.guard("New Year", () -> NewYear.draw(ui, sw, sh));
		int top = top(game, sh);
		Oxygen.guard("Somebody at the door", () -> Together.draw(ui, mc, sw, top));
		Oxygen.guard("Voice chat", () -> Talk.draw(ui, mc, sw, top));
	}

	/** Where a question at the top goes: under the bars of bosses and the game's own messages, which would cover it. 0 if that would be too near to the crosshair. */
	private static int top(int[][] game, int sh) {
		int y = Ui.ASK;
		for (Room.Of o : new Room.Of[]{Room.Of.BOSSES, Room.Of.TOASTS}) if (game[o.ordinal()] != null) y = Math.max(y, game[o.ordinal()][3] + 4);
		return y > sh / 2 - 44 ? 0 : y;
	}

	private static final Identifier EDGE = Oxygen.id("textures/gui/edge.png");

	/** Red edges that beat like a heart, faster when it gets worse. */
	private static void glow(Ui ui, Minecraft mc, int sw, int sh) {
		float left = mc.player.getHealth();
		if (left <= 0 || left > 6 || mc.player.isCreative() || mc.player.isSpectator()) return;
		float beat = 0.5f + 0.5f * (float) Math.sin(System.nanoTime() / 1e9 * 2 * Math.PI * (left > 3 ? 1.1 : 1.7));
		ui.image(EDGE, 0, 0, sw, sh, 0, 0, 128, 128, 128, 128, Skin.alpha(0xFFD0142E, (left > 3 ? 0.32f : 0.52f) + 0.28f * beat * beat));
	}

	/** Draws one feature in its place and returns where it ended up: x, y, width, height. */
	static int[] one(Ui ui, Minecraft mc, HudFeature f, int sw, int sh, boolean sample) {
		Spot p = spot(ui, mc, f, sw, sh, sample);
		if (p == null) return null;
		paint(ui, mc, p, sample);
		return new int[]{p.x, p.y, p.w, p.h};
	}

	/** A feature on its place on the screen. */
	static final class Spot {
		final HudFeature f;
		final int[] m;
		final float s;
		final int w, h;
		int x, y;

		Spot(HudFeature f, int[] m, float s, int sw, int sh) {
			this.f = f;
			this.m = m;
			this.s = s;
			w = Math.round(m[0] * s);
			h = Math.round(m[1] * s);
			x = AIR + Math.round(f.fx() * Math.max(0, sw - w - 2 * AIR));
			y = AIR + Math.round(f.fy() * Math.max(0, sh - h - 2 * AIR));
		}

		boolean hits(int[] r) { return r != null && x < r[2] && x + w > r[0] && y < r[3] && y + h > r[1]; }

		int[] area() { return new int[]{x, y, x + w, y + h}; }
	}

	private static Spot spot(Ui ui, Minecraft mc, HudFeature f, int sw, int sh, boolean sample) {
		float s = f.scale();
		Skin.zoom(s);
		try {
			int[] m = f.measure(ui, mc, sample);
			return m == null ? null : new Spot(f, m, s, sw, sh);
		} finally {
			Skin.zoom(1);
		}
	}

	private static void paint(Ui ui, Minecraft mc, Spot p, boolean sample) {
		Skin.zoom(p.s);
		ui.g.pose().pushMatrix();
		ui.g.pose().translate(p.x, p.y);
		ui.g.pose().scale(p.s, p.s);
		try {
			p.f.paint(ui, mc, p.m[0], p.m[1], sample);
		} finally {
			ui.g.pose().popMatrix();
			Skin.zoom(1);
		}
	}

	/**
	 * What lies where the game draws something of its own steps aside for as long as that is there: to the left of the scores, and down under
	 * everything else, together with whatever is in its way then. The crosshair and the bars at the bottom stay free. Under the list of players, which is only there
	 * while its key is held, it is left out.
	 */
	static void makeRoom(List<Spot> spots, int[][] game, int sw, int sh) {
		int[] players = game[Room.Of.PLAYERS.ordinal()], scores = game[Room.Of.SCORES.ordinal()];
		if (players != null) spots.removeIf(p -> p.hits(players));
		List<int[]> taken = new ArrayList<>();
		for (Room.Of o : new Room.Of[]{Room.Of.SCORES, Room.Of.EFFECTS, Room.Of.BOSSES}) if (game[o.ordinal()] != null) taken.add(game[o.ordinal()]);
		if (taken.isEmpty()) return;
		List<Spot> order = new ArrayList<>(spots);
		List<int[]> stand = new ArrayList<>(); // in the way only of what moves
		stand.add(new int[]{sw / 2 - 16, sh / 2 - 16, sw / 2 + 16, sh / 2 + 16}); // the crosshair
		stand.add(new int[]{sw / 2 - 91, sh - 50, sw / 2 + 91, sh}); // hearts, food and what is in your hands
		order.sort(Comparator.comparingInt(p -> p.y));
		for (Spot p : order) {
			int x = p.x, y = p.y;
			boolean moved = false;
			for (int i = 0; i < 20; i++) {
				int[] in = taken.stream().filter(p::hits).findFirst().orElse(null);
				if (in == null && moved) in = stand.stream().filter(p::hits).findFirst().orElse(null);
				if (in == null) break;
				moved = true;
				if (in == scores) p.x = in[0] - p.w - 2;
				else p.y = in[3] + 2;
			}
			if (p.x < 0 || p.y + p.h > sh) { // no room at all: then rather one over the other than gone
				p.x = x;
				p.y = y;
				moved = false;
			}
			(moved ? taken : stand).add(p.area());
		}
	}
}
