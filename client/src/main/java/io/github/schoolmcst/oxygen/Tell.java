package io.github.schoolmcst.oxygen;

import io.github.schoolmcst.oxygen.ui.Ui;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

/**
 * Only for the automatic tests, with {@code -Doxygen.clicks=true}: writes clicks and the places of buttons to the log, so
 * {@code tools/chain.py} can use the real mouse on them. Off, it does nothing.
 */
public final class Tell {
	public static final boolean ON = Boolean.getBoolean("oxygen.clicks");
	public static Ui shown; // the OXYGEN buttons that were drawn last
	private static Screen on;
	private static String last = "";

	private Tell() { }

	public static void click() {
		if (ON) Oxygen.LOG.info("OXYGEN click");
	}

	static void tick(Minecraft mc) {
		if (!ON) return;
		Screen s = mc.gui.screen();
		if (s != on) {
			on = s;
			shown = null;
		}
		StringBuilder b = new StringBuilder("OXYGEN screen ");
		if (s == null) b.append("none");
		else {
			b.append(s.getClass().getSimpleName()).append(' ').append(s.width).append('x').append(s.height);
			for (AbstractWidget w : Screens.getWidgets(s))
				if (w.isActive()) b.append(" | ").append(w.getMessage().getString()).append(" @").append(w.getX() + w.getWidth() / 2).append(',').append(w.getY() + w.getHeight() / 2);
			if (shown != null) b.append(shown.places());
		}
		if (b.toString().equals(last)) return;
		last = b.toString();
		Oxygen.LOG.info(last);
	}
}
