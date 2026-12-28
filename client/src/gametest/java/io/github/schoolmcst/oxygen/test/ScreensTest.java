package io.github.schoolmcst.oxygen.test;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.features.Feature;
import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.features.HudEditor;
import io.github.schoolmcst.oxygen.menu.ClientMenu;
import io.github.schoolmcst.oxygen.servers.ServersScreen;
import io.github.schoolmcst.oxygen.ui.Sky;
import io.github.schoolmcst.oxygen.worlds.ModPickerScreen;
import io.github.schoolmcst.oxygen.worlds.PacksScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;

import java.util.function.Function;

/** Opens every OXYGEN screen in the real game and takes a picture of it. */
public class ScreensTest implements FabricClientGameTest {
	private ClientGameTestContext c;

	private void shot(String name) {
		c.waitTicks(12);
		c.takeScreenshot(name);
	}

	private void open(String name, Function<Screen, Screen> make) {
		c.runOnClient(mc -> mc.gui.setScreen(make.apply(new TitleScreen())));
		shot(name);
	}

	private void set(String key, Object value) { c.runOnClient(mc -> Config.set(key, value)); }

	@Override
	public void runTest(ClientGameTestContext context) {
		c = context;
		c.getInput().resizeWindow(1280, 720);
		c.runOnClient(mc -> mc.options.guiScale().set(3));
		c.runOnClient(mc -> mc.getWindow().setGuiScale(3));
		c.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
		for (float h : new float[]{12, 19, 5}) {
			c.runOnClient(mc -> Sky.pretendHour(h));
			shot("title-" + (int) h);
		}
		open("menu-features", t -> new ClientMenu(t, ClientMenu.Page.FEATURES));
		open("menu-crosshair-off", t -> new ClientMenu(t, ClientMenu.Page.CROSSHAIR));
		set("cross.on", true);
		open("menu-crosshair", t -> new ClientMenu(t, ClientMenu.Page.CROSSHAIR));
		set("wear.cape", "aurora");
		open("menu-cosmetics", t -> new ClientMenu(t, ClientMenu.Page.COSMETICS));
		open("menu-look", t -> new ClientMenu(t, ClientMenu.Page.LOOK));
		open("servers", ServersScreen::new);
		open("worlds", PacksScreen::new);
		open("mods", t -> new ModPickerScreen(new PacksScreen(t), null));
		c.waitTicks(100);
		shot("mods-loaded");
		open("options", t -> new OptionsScreen(t, net.minecraft.client.Minecraft.getInstance().options));

		c.runOnClient(mc -> Sky.pretendHour(12));
		try (TestSingleplayerContext world = c.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("item replace entity @p armor.head with diamond_helmet[damage=120]");
			world.getServer().runCommand("item replace entity @p armor.legs with iron_leggings[damage=190]");
			world.getServer().runCommand("give @p diamond_sword");
			world.getServer().runCommand("effect give @p speed 90 1");
			world.getServer().runCommand("effect give @p fire_resistance 9");
			shot("game-clean");
			c.runOnClient(mc -> { for (Feature f : Features.ALL) f.set(true); });
			set("f.zoom.smooth", false);
			c.getInput().pressKey(InputConstants.KEY_B);
			c.getInput().holdKey(InputConstants.KEY_W);
			shot("game-everything");
			c.getInput().releaseKey(InputConstants.KEY_W);
			c.getInput().holdKey(InputConstants.KEY_C);
			shot("game-zoom");
			c.getInput().releaseKey(InputConstants.KEY_C);
			c.runOnClient(mc -> mc.gui.setScreen(new HudEditor(null)));
			shot("hud-editor");
			c.getInput().pressKey(InputConstants.KEY_ESCAPE);
			c.getInput().pressKey(InputConstants.KEY_RSHIFT);
			shot("menu-in-game");
			c.runOnClient(mc -> mc.gui.setScreen(null));
			c.runOnClient(mc -> { for (Feature f : Features.ALL) f.set(false); });

			c.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			for (String[] wear : new String[][]{{"aurora", "orbit"}, {"tide", "halo"}, {"", "glasswings"}, {"", "emberwings"}}) {
				set("wear.cape", wear[0]);
				set("wear.extra", wear[1]);
				shot("wear-" + wear[1]);
			}
			set("wear.cape", "sunrise");
			c.runOnClient(mc -> mc.gui.setScreen(new ClientMenu(null, ClientMenu.Page.COSMETICS)));
			shot("wardrobe");
			set("wear.trail", "o2");
			c.runOnClient(mc -> mc.gui.setScreen(null));
			c.getInput().holdKey(InputConstants.KEY_W);
			shot("wear-trail");
			c.getInput().releaseKey(InputConstants.KEY_W);
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			c.runOnClient(mc -> mc.gui.setScreen(new PauseScreen(true)));
			shot("pause");
			c.runOnClient(mc -> mc.gui.setScreen(null));
		}
		c.waitForScreen(TitleScreen.class);
		shot("title-after");
	}
}
