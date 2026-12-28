package io.github.schoolmcst.oxygen.menu;

import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Two panes of glass in the corner of the pause menu. */
public final class PauseButtons {
	private PauseButtons() { }

	public static void add(Minecraft mc, Screen screen) {
		if (!(screen instanceof PauseScreen p) || !p.showsPauseMenu()) return;
		Screens.getWidgets(screen).add(new Pane(10, 10, Ui.SLIDERS, "Client", () -> mc.gui.setScreen(new ClientMenu(screen, ClientMenu.Page.FEATURES))));
		Screens.getWidgets(screen).add(new Pane(10, 42, Ui.WEAR, "Cosmetics", () -> mc.gui.setScreen(new ClientMenu(screen, ClientMenu.Page.COSMETICS))));
	}

	private static final class Pane extends Button {
		private final int icon;
		private final Ui ui = new Ui();

		Pane(int x, int y, int icon, String name, Runnable act) {
			super(x, y, 88, 27, Component.literal(name), b -> act.run(), DEFAULT_NARRATION);
			this.icon = icon;
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g) {
			ui.begin(g);
			float t = ui.anim("t", isHighlighted(), 16);
			int x = getX(), y = getY(), w = getWidth(), h = getHeight(), ink = Skin.mix(Skin.TEXT, Skin.INK, t);
			ui.pane(x, y, w, h, 10, 1f, t);
			ui.icon(icon, x + 9, y + 7, 13, ink);
			ui.large(getMessage().getString(), x + 28, y + h / 2f + 3.2f, 9, true, ink, 0);
		}
	}
}
