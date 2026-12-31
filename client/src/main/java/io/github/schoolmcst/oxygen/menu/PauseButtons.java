package io.github.schoolmcst.oxygen.menu;

import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Two buttons in the corner of the game's own pause menu, for when {@link PauseMenu} is switched off. */
public final class PauseButtons {
	private PauseButtons() { }

	public static void add(Minecraft mc, Screen screen) {
		if (!(screen instanceof PauseScreen p) || !p.showsPauseMenu() || PauseMenu.enabled()) return;
		Screens.getWidgets(screen).add(new Pane(10, 10, Sign.SLIDERS, "Client", () -> mc.gui.setScreen(new ClientMenu(screen, ClientMenu.Page.FEATURES))));
		Screens.getWidgets(screen).add(new Pane(10, 36, Sign.SHIRT, "Cosmetics", () -> mc.gui.setScreen(new ClientMenu(screen, ClientMenu.Page.COSMETICS))));
	}

	private static final class Pane extends Button {
		private final Sign sign;
		private final Ui ui = new Ui();

		Pane(int x, int y, Sign sign, String name, Runnable act) {
			super(x, y, 88, 22, Component.literal(name), b -> act.run(), DEFAULT_NARRATION);
			this.sign = sign;
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g) {
			ui.begin(g);
			float t = ui.anim("t", isHighlighted(), 16);
			int x = getX(), y = getY(), w = getWidth(), h = getHeight();
			ui.pane(x, y, w, h, 1f, t);
			ui.sign(sign, x + 14, y + h / 2f, 11, Skin.TEXT);
			ui.heavy(getMessage().getString(), x + 25, y + (h - 8) / 2, Skin.TEXT);
		}
	}
}
