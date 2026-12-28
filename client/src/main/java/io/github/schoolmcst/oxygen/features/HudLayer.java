package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Draws every switched-on on-screen feature. */
public final class HudLayer {
	private static final class Holder { static final Ui UI = new Ui(); }

	private HudLayer() { }

	public static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.gui.screen() instanceof HudEditor) return;
		Ui ui = Holder.UI;
		ui.begin(g);
		Oxygen.guard("Waypoints", () -> Waypoints.draw(ui, mc, g.guiWidth(), g.guiHeight()));
		for (HudFeature f : Features.HUD) if (f.on()) Oxygen.guard(f.name, () -> one(ui, mc, f, g.guiWidth(), g.guiHeight(), false));
	}

	/** Draws one feature in its place and returns where it ended up: x, y, width, height. */
	static int[] one(Ui ui, Minecraft mc, HudFeature f, int sw, int sh, boolean sample) {
		int[] m = f.measure(ui, mc, sample);
		if (m == null) return null;
		float s = f.scale();
		int w = Math.round(m[0] * s), h = Math.round(m[1] * s);
		int x = Math.round(f.fx() * Math.max(0, sw - w)), y = Math.round(f.fy() * Math.max(0, sh - h));
		ui.g.pose().pushMatrix();
		ui.g.pose().translate(x, y);
		ui.g.pose().scale(s, s);
		try {
			f.paint(ui, mc, m[0], m[1], sample);
		} finally {
			ui.g.pose().popMatrix();
		}
		return new int[]{x, y, w, h};
	}
}
