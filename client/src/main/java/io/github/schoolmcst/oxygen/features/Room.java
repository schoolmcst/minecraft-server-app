package io.github.schoolmcst.oxygen.features;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Arrays;

/**
 * Where the game draws something of its own at the edges of the screen: pictures of effects, boss bars, the scores at the side, the list
 * of players and the messages at the corner. Every frame it is noted anew (see the mixins with "Room" in their name), so that our things can make room for it.
 */
public final class Room {
	public enum Of { EFFECTS, BOSSES, SCORES, PLAYERS, TOASTS }

	private static final int[][] SEEN = new int[Of.values().length][];
	private static boolean toasts;

	private Room() { }

	/** The game has drawn here, as part of one of its own things. */
	public static void note(Of what, int x, int y, int w, int h) {
		int[] r = SEEN[what.ordinal()];
		SEEN[what.ordinal()] = r == null ? new int[]{x, y, x + w, y + h} : new int[]{Math.min(r[0], x), Math.min(r[1], y), Math.max(r[2], x + w), Math.max(r[3], y + h)};
	}

	/** The messages at the corner are being drawn now. They come after everything of ours, so we only know where the last ones were. */
	public static void toasts(boolean now) {
		toasts = now;
		if (now) SEEN[Of.TOASTS.ordinal()] = null;
	}

	/** The game draws a part of its menus or the HUD. */
	public static void part(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (toasts) note(Of.TOASTS, Math.round(g.pose().m20()) + x, Math.round(g.pose().m21()) + y, w, h);
	}

	/** What has been noted in this frame, by {@link Of}: left, top, right, bottom, or null. The next frame starts empty again. */
	static int[][] take() {
		int[][] all = SEEN.clone();
		Arrays.fill(SEEN, null);
		return all;
	}
}
