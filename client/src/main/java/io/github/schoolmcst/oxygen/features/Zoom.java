package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.client.Minecraft;

/** Hold the key to look closer, scroll while holding to go further. */
public final class Zoom {
	private Zoom() { }

	private static double now = 1, wanted;
	private static long last = System.nanoTime();

	public static boolean held() {
		Minecraft mc = Minecraft.getInstance();
		return Features.ZOOM.on() && mc.player != null && mc.gui.screen() == null && Oxygen.zoomKey.isDown();
	}

	/** How many times closer the view is right now. */
	public static float factor() {
		long t = System.nanoTime();
		double dt = Math.min(0.1, (t - last) / 1e9);
		last = t;
		boolean held = held();
		double base = Config.num("f.zoom.power", 4);
		if (!held) wanted = 0;
		else if (wanted == 0) wanted = base;
		double to = held ? wanted : 1;
		if (Config.bool("f.zoom.smooth", true)) now += (to - now) * (1 - Math.exp(-16 * dt));
		else now = to;
		if (Math.abs(now - to) < 0.002) now = to;
		return (float) now;
	}

	public static boolean scrolled(double amount) {
		if (!held()) return false;
		wanted = Math.clamp((wanted == 0 ? 4 : wanted) * Math.pow(1.18, Math.clamp(amount, -4, 4)), 1.5, 40);
		return true;
	}
}
