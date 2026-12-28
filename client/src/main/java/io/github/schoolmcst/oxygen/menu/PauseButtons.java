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
		Screens.getWidgets(screen).add(new Tile(10, 10, "Cl", "Client", () -> mc.gui.setScreen(new ClientMenu(screen, ClientMenu.Page.FEATURES))));
		Screens.getWidgets(screen).add(new Tile(69, 10, "Co", "Cosmetics", () -> mc.gui.setScreen(new ClientMenu(screen, ClientMenu.Page.COSMETICS))));
	}

	private static final class Tile extends Button {
		private final String symbol;
		private final Ui ui = new Ui();

		Tile(int x, int y, String symbol, String name, Runnable act) {
			super(x, y, 52, 46, Component.literal(name), b -> act.run(), DEFAULT_NARRATION);
			this.symbol = symbol;
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g) {
			ui.begin(g);
			float t = ui.anim("t", isHighlighted(), 16);
			int x = getX(), y = getY(), w = getWidth(), h = getHeight(), ink = Skin.mix(Skin.TEXT, Skin.INK, t);
			ui.pane(x, y, w, h, 10, 1f, t);
			ui.center(Skin.symbol(symbol), x + w / 2, y + 18, ink);
			ui.center(Skin.small(getMessage().getString()), x + w / 2, y + 32, ink);
		}
	}
}
