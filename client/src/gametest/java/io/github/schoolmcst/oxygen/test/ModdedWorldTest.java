package io.github.schoolmcst.oxygen.test;

import io.github.schoolmcst.oxygen.cosmetics.Dance;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.servers.Together;
import io.github.schoolmcst.oxygen.servers.TogetherScreen;
import io.github.schoolmcst.oxygen.worlds.ModPickerScreen;
import io.github.schoolmcst.oxygen.worlds.PacksScreen;
import io.github.schoolmcst.oxygen.worlds.RestartScreen;
import io.github.schoolmcst.oxygen.worlds.WorldPacks;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Makes a modded world with real mods from Modrinth ("make"), then runs inside it after the restart ("inside").
 * The second run is started by the build with exactly the command OXYGEN itself would have used.
 */
public class ModdedWorldTest implements FabricClientGameTest {
	private ClientGameTestContext c;

	private void press(String id) {
		c.runOnClient(mc -> {
			if (!((OxScreen) mc.gui.screen()).ui.press(id)) throw new AssertionError("No button " + id);
		});
		c.waitTicks(3);
	}

	private void type(int box, String text) {
		c.runOnClient(mc -> ((EditBox) mc.gui.screen().children().stream().filter(x -> x instanceof EditBox).toList().get(box)).setValue(text));
	}

	private void shot(String name) {
		c.waitTicks(12);
		c.takeScreenshot(name);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		c = context;
		String part = System.getProperty("oxygen.test");
		if (part == null) return;
		for (String need : new String[]{"sodium", "iris"}) if (!FabricLoader.getInstance().isModLoaded(need)) throw new AssertionError(need + " is not running");
		System.out.println("OXYGEN mods: " + FabricLoader.getInstance().getAllMods().stream().filter(m -> m.getContainingMod().isEmpty()).map(m -> m.getMetadata().getId() + " " + m.getMetadata().getVersion()).sorted().toList());
		if (FabricLoader.getInstance().isModLoaded("decoy")) throw new AssertionError("The player's own mods folder was loaded");
		switch (part) {
			case "make" -> make();
			case "host" -> host();
			default -> inside();
		}
	}

	private void make() {
		c.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
		shot("real-title");
		c.runOnClient(mc -> mc.gui.setScreen(new PacksScreen(mc.gui.screen())));
		c.waitTicks(3);
		press("new");
		type(0, "Test Island");
		type(1, "AppleSkin");
		c.waitTicks(100);
		press("addr0");
		type(1, "");
		press("k1"); // Adventure
		c.waitTicks(100);
		press("addr0");
		shot("real-picked");
		press("go");
		c.waitFor(mc -> mc.gui.screen() instanceof RestartScreen || (mc.gui.screen() instanceof ModPickerScreen p && p.trouble() != null), 20 * 240);
		shot("real-ready");
		c.runOnClient(mc -> { if (mc.gui.screen() instanceof ModPickerScreen p) throw new AssertionError(p.trouble()); });
		press("go");
		c.waitFor(mc -> Files.exists(Path.of(System.getProperty("oxygen.dryrun"))), 200);
		c.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
		c.waitTicks(5);
	}

	/**
	 * A world other games can join, on port 25599, until the file named by oxygen.stop exists. When there is a file called "together" next to that, it opens for friends far away,
	 * through the real service, and lets in whoever has waited for six seconds. With a file called "dance" it stands in front of its guest and dances.
	 */
	private void host() {
		TestSingleplayerContext world = c.worldBuilder().create();
		world.getServer().runOnServer(s -> {
			MinecraftServer.MultiplayerScope[] all = MinecraftServer.MultiplayerScope.values();
			MinecraftServer.MultiplayerScope scope = Arrays.stream(all).filter(x -> x.name().contains("LAN")).findFirst().orElse(all[all.length - 1]);
			s.setUsesAuthentication(false); // the test players have made-up names
			System.out.println("OXYGEN: scopes " + Arrays.toString(all) + ", hosting " + ((IntegratedServer) s).publishServer(scope, 25599) + " with " + scope);
		});
		c.runOnClient(mc -> mc.gui.setScreen(new PauseScreen(true))); // lets go of the mouse; an open world keeps running
		Path stop = Path.of(System.getProperty("oxygen.stop")), together = stop.resolveSibling("together"), dance = stop.resolveSibling("dance");
		int step = 0, waits = 0;
		boolean danced = false;
		for (int i = 0; i < 20 * 1500 && !Files.exists(stop); i += 10) {
			c.waitTicks(10);
			if (danced != Files.exists(dance)) {
				danced = !danced;
				boolean now = danced;
				if (now) {
					world.getServer().runCommand("time set noon");
					world.getServer().runCommand("execute as Player0 at @s run tp @s ~ ~ ~ 0 6");
					world.getServer().runCommand("execute at Player0 run tp Host ~ ~ ~3.4 180 0");
					c.waitTicks(10);
				}
				c.runOnClient(mc -> {
					if (now) Dance.play(mc, Dance.find("cheer"));
					else Dance.stop(mc);
				});
				System.out.println("OXYGEN: the host " + (now ? "dances" : "stands"));
			}
			if (step == 0 && Files.exists(together)) {
				c.runOnClient(Together::open);
				step = 1;
			}
			Together.State st = c.computeOnClient(Together::state);
			if (step == 1 && (st == Together.State.OPEN || st == Together.State.TROUBLE)) {
				System.out.println("OXYGEN: together " + (st == Together.State.OPEN ? Together.address() : "nothing, " + Together.problem()));
				c.runOnClient(mc -> mc.gui.setScreen(new TogetherScreen(null)));
				step = 2;
			}
			waits = Together.waiting().isEmpty() ? 0 : waits + 1;
			if (waits == 4) c.takeScreenshot("somebody-waits");
			if (waits > 12) {
				System.out.println("OXYGEN: letting in " + Together.waiting().getFirst().name());
				c.runOnClient(mc -> Together.letIn(Together.waiting().getFirst()));
				waits = 0;
			}
		}
		System.out.flush();
		Runtime.getRuntime().halt(0);
	}

	private void inside() {
		WorldPacks.Pack p = WorldPacks.current();
		if (p == null) throw new AssertionError("Not in a modded world");
		System.out.println("OXYGEN pack: " + p.name + " with " + p.mods.size() + " mods");
		if (!FabricLoader.getInstance().isModLoaded("appleskin")) throw new AssertionError("The picked mod is missing");
		c.waitFor(mc -> mc.gui.screen() instanceof CreateWorldScreen, 20 * 60);
		shot("inside-create");
		c.clickScreenButton("selectWorld.create");
		c.waitFor(mc -> mc.level != null && mc.player != null && mc.gui.screen() == null, 20 * 180);
		c.waitTicks(80);
		shot("inside-world");
		Path save = FabricLoader.getInstance().getGameDir().resolve("saves").resolve(p.name).resolve("level.dat");
		if (!Files.exists(save)) throw new AssertionError("World not saved at " + save);
		System.out.println("OXYGEN: the modded world is there");
		System.out.flush();
		Runtime.getRuntime().halt(0); // leaving the world is checked by hand, without this test tool, in the next step
	}
}
