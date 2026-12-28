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

/** Two OXYGEN tiles in the corner of the pause menu. */
public final class PauseButtons {
	private PauseButtons() { }

	public static void add(Minecraft mc, Screen screen) {
		if (!(screen instanceof PauseScreen p) || !p.showsPauseMenu()) return;
		Screens.getWidgets(screen).add(new Tile(8, 8, "Cl", "Client", Skin.CORAL, () -> mc.gui.setScreen(new ClientMenu(screen, ClientMenu.Page.FEATURES))));
		Screens.getWidgets(screen).add(new Tile(54, 8, "Co", "Cosmetics", Skin.LILAC, () -> mc.gui.setScreen(new ClientMenu(screen, ClientMenu.Page.COSMETICS))));
	}

	private static final class Tile extends Button {
		private final String symbol;
		private final int color;
		private final Ui ui = new Ui();

		Tile(int x, int y, String symbol, String name, int color, Runnable act) {
			super(x, y, 42, 42, Component.literal(name), b -> act.run(), DEFAULT_NARRATION);
			this.symbol = symbol;
			this.color = color;
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g) {
			ui.begin(g);
			float t = ui.anim("t", isHighlighted(), 16);
			int x = getX(), y = getY();
			ui.plate(x, y, 42, 42, Skin.mix(Skin.GLASS, color, t));
			ui.fill(x + 1, y, 40, 2, color);
			ui.text(Skin.symbol(symbol), x + 5, y + 14, Skin.mix(color, Skin.INK, t));
			ui.text(getMessage().getString(), x + 5, y + 30, Skin.mix(Skin.TEXT, Skin.INK, t));
		}
	}
}
