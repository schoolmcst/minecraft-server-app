package io.github.schoolmcst.oxygen.features;

import net.minecraft.util.Util;

/** Hints that are higher than the window: the wheel moves them up and down. */
public final class Hints {
	private Hints() { }

	private static double at;
	private static int over, high;
	private static long seen;

	/** Where the upper edge of a hint goes that is {@code h} high, when the game wants it at {@code y}. */
	public static int place(int y, int h, int window) {
		if (!Features.HINTS.on() || h + 8 <= window) return y;
		long now = Util.getMillis();
		if (h != high || now - seen > 300) at = 0; // another one
		seen = now;
		high = h;
		over = h + 8 - window;
		at = Math.clamp(at, 0, over);
		return 5 - (int) Math.round(at);
	}

	public static boolean scrolled(double by) {
		if (!Features.HINTS.on() || Util.getMillis() - seen > 150) return false;
		at = Math.clamp(at - Math.clamp(by, -4, 4) * 20, 0, over);
		return true;
	}
}
