package io.github.schoolmcst.oxygen.test;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import com.sun.net.httpserver.HttpServer;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.cosmetics.Aura;
import io.github.schoolmcst.oxygen.cosmetics.Person;
import io.github.schoolmcst.oxygen.cosmetics.Look;
import io.github.schoolmcst.oxygen.cosmetics.Dance;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.Shine;
import io.github.schoolmcst.oxygen.cosmetics.Skins;
import io.github.schoolmcst.oxygen.features.Bags;
import net.minecraft.world.item.ItemStack;
import io.github.schoolmcst.oxygen.servers.Relay;
import io.github.schoolmcst.oxygen.servers.Talk;
import io.github.schoolmcst.oxygen.servers.TalkScreen;
import io.github.schoolmcst.oxygen.servers.Together;
import io.github.schoolmcst.oxygen.servers.TogetherScreen;
import net.minecraft.server.players.NameAndId;
import io.github.schoolmcst.oxygen.features.Feature;
import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.features.Outline;
import io.github.schoolmcst.oxygen.features.HudEditor;
import io.github.schoolmcst.oxygen.features.Lens;
import io.github.schoolmcst.oxygen.features.HudFeature;
import io.github.schoolmcst.oxygen.features.NewYear;
import io.github.schoolmcst.oxygen.features.Quality;
import io.github.schoolmcst.oxygen.features.Sets;
import io.github.schoolmcst.oxygen.menu.ClientMenu;
import io.github.schoolmcst.oxygen.menu.DanceWheel;
import io.github.schoolmcst.oxygen.menu.PauseMenu;
import io.github.schoolmcst.oxygen.menu.QuickScreen;
import io.github.schoolmcst.oxygen.photo.PrintScreen;
import io.github.schoolmcst.oxygen.photo.StudioScreen;
import io.github.schoolmcst.oxygen.servers.LastPlayed;
import io.github.schoolmcst.oxygen.servers.ServerRows;
import io.github.schoolmcst.oxygen.servers.ServersScreen;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Sky;
import io.github.schoolmcst.oxygen.ui.Ui;
import io.github.schoolmcst.oxygen.worlds.ModPickerScreen;
import io.github.schoolmcst.oxygen.worlds.PacksScreen;
import io.github.schoolmcst.oxygen.worlds.RestartScreen;
import io.github.schoolmcst.oxygen.worlds.WorldsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.core.ClientAsset;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.world.level.storage.LevelStorageSource;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.net.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HexFormat;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** Opens every OXYGEN screen in the real game and takes a picture of it. */
public class ScreensTest implements FabricClientGameTest {
	private ClientGameTestContext c;

	private void shot(String name) {
		c.waitTicks(12);
		c.takeScreenshot(name);
		reach(name);
	}

	private void open(String name, Function<Screen, Screen> make) {
		c.runOnClient(mc -> mc.gui.setScreen(make.apply(new TitleScreen())));
		shot(name);
	}

	/** Servers to look at, without any network. */
	private void servers() {
		c.runOnClient(mc -> {
			ServerData sky = new ServerData("Skyblock", "localhost:24", ServerData.Type.OTHER), friends = new ServerData("Friends", "localhost:25", ServerData.Type.OTHER);
			sky.players = new ServerStatus.Players(500, 214, List.of());
			sky.ping = 24;
			friends.players = new ServerStatus.Players(20, 3, List.of());
			friends.ping = 9;
			ServerRows.pretend = List.of(sky, friends, new ServerData("Building club", "localhost:26", ServerData.Type.OTHER));
			ServerRows.changed();
		});
	}

	/** Whether other mods have buttons in the pause menu. */
	private static boolean more;

	private void size(int[] s) {
		c.getInput().resizeWindow(s[0], s[1]);
		c.runOnClient(mc -> mc.options.guiScale().set(s[2]));
		c.runOnClient(mc -> mc.resizeGui());
	}

	private void press(String button) {
		c.runOnClient(mc -> { if (!((OxScreen) mc.gui.screen()).ui.press(button)) System.out.println("OXYGEN test: no button " + button); });
	}

	/** A real click of the mouse on this button. */
	private void click(String button) {
		int[] at = c.computeOnClient(mc -> places(mc).get(button));
		if (at == null) throw new AssertionError("No button " + button);
		c.getInput().setCursorPos(at[0], at[1]);
		c.waitTicks(2);
		c.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		c.waitTicks(2);
	}

	/** Where the middle of every button is, in pixels of the window. */
	private static Map<String, int[]> places(Minecraft mc) {
		Map<String, int[]> all = new LinkedHashMap<>();
		if (!(mc.gui.screen() instanceof OxScreen s)) return all;
		int k = (int) mc.getWindow().getGuiScale();
		for (String one : s.ui.places().split(" \\| ")) {
			int a = one.lastIndexOf(" @"), b = one.lastIndexOf(',');
			if (a > 0) all.put(one.substring(0, a), new int[]{Integer.parseInt(one.substring(a + 2, b)) * k, Integer.parseInt(one.substring(b + 1)) * k});
		}
		return all;
	}

	/** Whether a click in the middle of each button gets to it, and not to something that lies over it. */
	private void reach(String where) {
		String lost = c.computeOnClient(mc -> {
			StringBuilder b = new StringBuilder();
			int k = (int) mc.getWindow().getGuiScale();
			if (mc.gui.screen() instanceof DanceWheel) return "";
			for (Map.Entry<String, int[]> e : places(mc).entrySet()) {
				String[] got = {"nothing"};
				Ui.probe = id -> got[0] = id;
				try {
					MouseButtonEvent at = new MouseButtonEvent(e.getValue()[0] / (double) k, e.getValue()[1] / (double) k, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
					mc.gui.screen().mouseClicked(at, false);
					mc.gui.screen().mouseReleased(at);
				} finally {
					Ui.probe = null;
				}
				if (!got[0].equals(e.getKey())) b.append(' ').append(e.getKey()).append(" (").append(got[0]).append(')');
			}
			return b.toString();
		});
		if (!lost.isEmpty()) System.out.println("OXYGEN test: the mouse can't reach on " + where + ":" + lost);
	}

	private static Quality.Step step(String id) { return Quality.all().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow(); }

	/** The video settings that the three steps change. */
	private static String video(Minecraft mc) {
		return List.of(mc.options.renderDistance().get(), mc.options.simulationDistance().get(), mc.options.entityDistanceScaling().get(), mc.options.cloudStatus().get(),
				mc.options.particles().get(), mc.options.entityShadows().get(), mc.options.ambientOcclusion().get(), mc.options.cutoutLeaves().get(), mc.options.biomeBlendRadius().get(),
				mc.options.weatherRadius().get(), mc.options.enableVsync().get(), mc.options.framerateLimit().get()).toString();
	}

	private void set(String key, Object value) { c.runOnClient(mc -> Config.set(key, value)); }

	/** The launcher shows your character too, so the game leaves a copy of your skin for it. */
	private static void skin() {
		try {
			List<String> args = List.of(FabricLoader.getInstance().getLaunchArguments(true));
			Path store = Path.of(args.get(args.indexOf("--assetsDir") + 1), "skins", "0x"), copy = Config.home().resolve("oxygen").resolve("you-slim.png");
			Files.createDirectories(store);
			Files.writeString(store.resolve("0xtest"), "a skin");
			Person.keep("skins/0xtest", true);
			Files.delete(store.resolve("0xtest"));
			if (!Files.readString(copy).equals("a skin")) throw new AssertionError("Another skin");
			Files.delete(copy);
		} catch (IOException e) {
			throw new AssertionError("The launcher gets no skin", e);
		}
	}

	/** For things that other threads do: the ticks of these tests can be much faster than real ones. */
	private void wait(Predicate<Minecraft> what) {
		for (int i = 0; i < 300 && !c.computeOnClient(what::test); i++) {
			try {
				Thread.sleep(50);
			} catch (InterruptedException e) {
				throw new AssertionError(e);
			}
			c.waitTick();
		}
		if (!c.computeOnClient(what::test)) throw new AssertionError("It never happened");
	}

	/** Gets a skin by name, tries it on, wears it, with a stand-in for Minecraft's servers. */
	private void skins() {
		List<String> sent = Collections.synchronizedList(new ArrayList<>());
		HttpServer web;
		try {
			web = HttpServer.create(new InetSocketAddress("localhost", 25580), 0);
			web.createContext("/", x -> {
				String path = x.getRequestURI().getPath();
				byte[] got = x.getRequestBody().readAllBytes(), say = new byte[0];
				int code = 200;
				if (path.startsWith("/users/profiles/minecraft/")) {
					String name = path.substring(path.lastIndexOf('/') + 1);
					if (name.equals("Nobody")) code = 404;
					else say = ("{\"id\":\"" + name + "\",\"name\":\"" + name + "\"}").getBytes(StandardCharsets.UTF_8);
				} else if (path.startsWith("/session/minecraft/profile/")) {
					String skin = "{\"textures\":{\"SKIN\":{\"url\":\"http://localhost:25580/texture/" + path.substring(path.lastIndexOf('/') + 1) + "\"}}}";
					say = ("{\"properties\":[{\"name\":\"textures\",\"value\":\"" + Base64.getEncoder().encodeToString(skin.getBytes(StandardCharsets.UTF_8)) + "\"}]}").getBytes(StandardCharsets.UTF_8);
				} else if (path.equals("/texture/last")) {
					say = lastSkin;
				} else if (path.startsWith("/texture/")) {
					try (InputStream in = ScreensTest.class.getResourceAsStream("/skins/" + path.substring(9).toLowerCase(Locale.ROOT) + ".png")) {
						say = in.readAllBytes();
					}
				} else if (path.equals("/minecraft/profile/skins")) {
					sent.add(x.getRequestMethod() + " " + x.getRequestHeaders().getFirst("Authorization") + " " + x.getRequestHeaders().getFirst("Content-Type").split(";")[0] + " " + new String(got, StandardCharsets.ISO_8859_1).split("\r\n\r\n|\r\n--")[1]
							+ " " + new String(got, StandardCharsets.ISO_8859_1).contains("PNG"));
					String all = new String(got, StandardCharsets.ISO_8859_1);
					lastSkin = Arrays.copyOfRange(got, all.indexOf("image/png\r\n\r\n") + 13, all.lastIndexOf("\r\n--"));
				}
				x.sendResponseHeaders(code, say.length == 0 ? -1 : say.length);
				if (say.length > 0) x.getResponseBody().write(say);
				x.close();
			});
			web.start();
			System.setProperty("oxygen.skins", "http://localhost:25580");
		} catch (IOException e) {
			throw new AssertionError("No stand-in for the skin server", e);
		}
		c.runOnClient(mc -> Skins.get("Juno"));
		wait(mc -> !Skins.busy);
		c.runOnClient(mc -> Skins.get("Maple"));
		wait(mc -> !Skins.busy);
		c.runOnClient(mc -> Skins.get("Nobody"));
		wait(mc -> !Skins.busy);
		if (!c.computeOnClient(mc -> "Nobody is called Nobody.".equals(Skins.said()))) throw new AssertionError("A name that nobody has");
		press("w:SKINS");
		wait(mc -> Skins.all.size() >= 5); // two of them and the three that come along
		c.waitTicks(60);
		press("skinadd");
		shot("skins-get");
		c.runOnClient(mc -> mc.gui.screen().onClose());
		c.waitTicks(3);
		press("skinJuno");
		shot("skins-try");
		press("wearit");
		wait(mc -> !Skins.busy && Skins.worn() != null);
		shot("skins-worn");
		System.out.println("OXYGEN test: sent " + sent);
		if (sent.size() != 1 || !sent.get(0).matches("POST Bearer \\S+ multipart/form-data (classic|slim) true")) throw new AssertionError("The skin was sent like this: " + sent);

		// the look goes into the skin, and out of it again in somebody else's game
		for (String[] w : new String[][]{{"cape", "aurora"}, {"hat", "year"}, {"pet", "pip"}, {"extra", "glasswings"}, {"trail", "confetti"}}) set("wear." + w[0], w[1]);
		press("w:HATS");
		shot("look-button");
		press("share");
		shot("look-ask");
		press("showthem");
		wait(mc -> !Skins.busy);
		shot("look-shown");
		Look mine = c.computeOnClient(mc -> Look.mine());
		CompletableFuture<ClientAsset.Texture> got = c.computeOnClient(mc -> new SkinTextureDownloader(Proxy.NO_PROXY, mc.getTextureManager(), mc)
				.downloadAndRegisterSkin(Oxygen.id("skins/friend"), mc.gameDirectory.toPath().resolve("friend.png"), "http://localhost:25580/texture/last", true));
		wait(mc -> got.isDone());
		friend = new PlayerSkin(got.join(), null, null, PlayerModelType.WIDE, true);
		if (!c.computeOnClient(mc -> Look.of(friend)).equals(mine)) throw new AssertionError("The look did not come back: " + mine + " -> " + Look.of(friend));
		press("share");
		shot("look-hide");
		press("showthem");
		wait(mc -> !Skins.busy);
		CompletableFuture<ClientAsset.Texture> plain = c.computeOnClient(mc -> new SkinTextureDownloader(Proxy.NO_PROXY, mc.getTextureManager(), mc)
				.downloadAndRegisterSkin(Oxygen.id("skins/plain"), mc.gameDirectory.toPath().resolve("plain.png"), "http://localhost:25580/texture/last", true));
		wait(mc -> plain.isDone());
		if (!c.computeOnClient(mc -> Look.of(new PlayerSkin(plain.join(), null, null, PlayerModelType.WIDE, true))).equals(Look.NONE)) throw new AssertionError("The look is still in the skin");
		for (String w : new String[]{"cape", "hat", "pet", "extra", "trail", "aura"}) set("wear." + w, "");
		press("w:AURAS");
		set("wear.aura", "runes");
		shot("menu-auras");
		set("wear.aura", "floor");
		shot("menu-auras-floor");
		set("wear.aura", "");
		press("w:DANCES");
		shot("menu-dances");
		press("dancecheer");
		c.waitTicks(9);
		shot("menu-dances-cheer");
		c.waitTicks(9);
		shot("menu-dances-later");
		web.stop(0);
	}

	/** The photo mode: a pose, another light, and what becomes of the picture. */
	private void photos(TestSingleplayerContext world) {
		world.getServer().runCommand("time set noon");
		world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 30 0");
		for (String[] w : new String[][]{{"hat", "crown"}, {"cape", "lake"}, {"pet", "pip"}, {"aura", "runes"}}) set("wear." + w[0], w[1]);
		c.waitTicks(5);
		c.getInput().pressKey(InputConstants.KEY_F8);
		c.waitTicks(3);
		c.runOnClient(mc -> { if (!(mc.gui.screen() instanceof StudioScreen) || !mc.gui.hud.isHidden()) throw new AssertionError("No photo mode: " + mc.gui.screen()); });
		shot("photo");
		click("pose2");
		shot("photo-pose");
		c.runOnClient(mc -> mc.gui.screen().mouseScrolled(mc.gui.screen().width - 60, 100, 0, -6));
		c.waitTicks(10);
		shot("photo-more");
		click("partLIGHT");
		click("time3");
		shot("photo-light");
		click("partYOU");
		click("armor");
		click("hands");
		click("lamp");
		shot("photo-you");
		click("partLENS");
		c.getInput().setCursorPos(400, 300); // turns you, and looks around
		c.waitTicks(1);
		c.runOnClient(mc -> {
			Screen s = mc.gui.screen();
			for (int b : new int[]{InputConstants.MOUSE_BUTTON_LEFT, InputConstants.MOUSE_BUTTON_RIGHT}) {
				MouseButtonEvent at = new MouseButtonEvent(130, 60, new MouseButtonInfo(b, 0));
				s.mouseClicked(at, false);
				s.mouseDragged(at, 40, b == InputConstants.MOUSE_BUTTON_LEFT ? 0 : 24);
				s.mouseReleased(at);
			}
			s.mouseScrolled(130, 60, 0, 3);
		});
		shot("photo-lens");
		click("partPOSE");
		click("partPOSE"); // shut
		shot("photo-shut");
		click("shoot");
		wait(mc -> mc.gui.screen() instanceof PrintScreen);
		c.waitTicks(25);
		shot("print");
		for (String look : new String[]{"look5", "look9"}) {
			reveal(look);
			click(look);
			c.waitTicks(12);
			shot("print-" + look);
		}
		click("partFRAME");
		for (String frame : new String[]{"frame2", "frame5", "frame7"}) {
			reveal(frame);
			click(frame);
			c.runOnClient(mc -> mc.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).forEach(b -> b.setValue("Back at base")));
			c.waitTicks(12);
			shot("print-" + frame);
		}
		click("partLOOK");
		reveal("look1");
		click("look1");
		click("partSHAPE");
		click("cut2");
		c.waitTicks(12);
		shot("print-shape");
		long had = c.computeOnClient(mc -> pictures());
		click("save");
		wait(mc -> pictures() > had);
		c.waitTicks(3);
		shot("print-saved");
		if (c.computeOnClient(mc -> pictures()) != had + 1) throw new AssertionError("The picture is not with the screenshots");
		click("back");
		c.waitTicks(3);
		c.runOnClient(mc -> { if (!(mc.gui.screen() instanceof StudioScreen)) throw new AssertionError("Not back in the photo mode: " + mc.gui.screen()); });
		c.getInput().pressKey(InputConstants.KEY_F8);
		c.waitTicks(3);
		c.runOnClient(mc -> { if (mc.gui.screen() != null || mc.gui.hud.isHidden() || mc.options.getCameraType() != CameraType.FIRST_PERSON) throw new AssertionError("The photo mode leaves something behind: " + mc.gui.screen() + ", " + mc.options.getCameraType()); });
		for (String k : new String[]{"photo.tone", "photo.frame", "photo.cut"}) set(k, null);
		for (String w : new String[]{"hat", "cape", "pet", "aura"}) set("wear." + w, "");
		world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");
	}

	/** Turns the wheel over the small pictures until this one is in sight. */
	private void reveal(String button) {
		for (int i = 0; i < 24 && !c.computeOnClient(mc -> places(mc).containsKey(button)); i++) {
			int down = i < 12 ? -1 : 1;
			c.runOnClient(mc -> mc.gui.screen().mouseScrolled(mc.gui.screen().width - 70, mc.gui.screen().height / 2.0, 0, down));
			c.waitTicks(4);
		}
	}

	/** How many pictures the game has saved. */
	private static long pictures() {
		try (Stream<Path> l = Files.list(Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots"))) {
			return l.filter(p -> p.getFileName().toString().matches("20\\d\\d-\\d\\d-\\d\\d_.*\\.png")).count();
		} catch (IOException e) {
			return 0;
		}
	}

	private Feature feature(String id) { return Features.ALL.stream().filter(f -> f.id.equals(id)).findFirst().orElseThrow(); }

	/** What is in front of you, what you hold, hits, long hints, quick messages. */
	private void helpers(TestSingleplayerContext world) {
		c.runOnClient(mc -> { for (String id : new String[]{"seen", "breaking"}) feature(id).set(true); });
		String[][] steps = {{"ore", "setblock ~ ~1 ~2 minecraft:iron_ore"}, {"crop", "setblock ~ ~ ~2 minecraft:farmland", "setblock ~ ~1 ~2 minecraft:wheat[age=5]"},
				{"hive", "setblock ~ ~1 ~2 minecraft:beehive[honey_level=5]"}, {"horse", "setblock ~ ~1 ~2 minecraft:air", "setblock ~ ~ ~2 minecraft:air", "summon minecraft:horse ~ ~ ~2.2 {NoAI:1b,Tame:1b}"}};
		world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:wooden_shovel[damage=56]");
		for (String[] s : steps) {
			for (int i = 1; i < s.length; i++) world.getServer().runCommand("execute as @p at @s run " + s[i]);
			if (s[0].equals("horse")) c.runOnClient(mc -> mc.player.setXRot(18));
			shot("seen-" + s[0]);
		}
		c.runOnClient(mc -> {
			mc.player.setXRot(0);
			for (String id : new String[]{"seen", "breaking"}) feature(id).set(false);
			Features.HIT_COLOR.set(true);
		});
		for (int accent : new int[]{1, 4}) {
			set("f.hitcolor.color", accent);
			c.waitTicks(12);
			world.getServer().runCommand("damage @e[type=minecraft:horse,limit=1] 1");
			c.waitTicks(3);
			c.takeScreenshot("hit-color-" + accent);
		}
		c.runOnClient(mc -> Features.HIT_COLOR.set(false));
		c.waitTicks(12);
		world.getServer().runCommand("damage @e[type=minecraft:horse,limit=1] 1");
		c.waitTicks(3);
		c.takeScreenshot("hit-color-off");
		world.getServer().runCommand("kill @e[type=minecraft:horse]");
		world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:netherite_sword");
		world.getServer().runCommand("item replace entity @p weapon.offhand with minecraft:shield");
		c.waitTicks(12);
		shot("hand-plain");
		c.runOnClient(mc -> Features.HAND.set(true));
		shot("hand-small");
		c.runOnClient(mc -> Features.HAND.set(false));
		StringBuilder lore = new StringBuilder();
		for (int i = 1; i <= 34; i++) lore.append(i == 1 ? "" : ",").append("\"Line ").append(i).append(" of a very long story\"");
		world.getServer().runCommand("item replace entity @p hotbar.1 with minecraft:book[minecraft:lore=[" + lore + "]]");
		c.runOnClient(mc -> {
			Features.HINTS.set(true);
			mc.gui.setScreen(new InventoryScreen(mc.player));
		});
		c.waitTicks(4);
		c.getInput().setCursorPos((125 + 8 + 18 + 8) * 3, (37 + 142 + 8) * 3);
		c.waitTicks(4);
		shot("hint-long");
		c.getInput().scroll(0, -5);
		c.waitTicks(3);
		shot("hint-scrolled");
		c.runOnClient(mc -> {
			Features.HINTS.set(false);
			mc.gui.setScreen(new QuickScreen(null));
		});
		shot("quick-page");
		c.runOnClient(mc -> {
			mc.gui.setScreen(null);
			Features.QUICK.set(true);
			Features.FACES.set(true);
		});
		c.getInput().holdKey(InputConstants.KEY_H);
		c.waitTicks(4);
		c.getInput().setCursorPos(900, 160);
		c.waitTicks(3);
		shot("quick");
		try {
			Thread.sleep(300);
		} catch (InterruptedException e) {
			throw new AssertionError(e);
		}
		c.getInput().releaseKey(InputConstants.KEY_H);
		c.waitTicks(8);
		shot("quick-sent");
		c.runOnClient(mc -> {
			Features.QUICK.set(false);
			Features.FACES.set(false);
		});
		world.getServer().runCommand("item replace entity @p weapon.offhand with minecraft:air");
		world.getServer().runCommand("item replace entity @p hotbar.1 with minecraft:air");
	}

	/** With "[shaders]" the run brings Iris and a few shader packs along. */
	private static String[] packs() {
		String all = System.getenv("SHADERS");
		return all == null || all.isBlank() ? new String[0] : all.split(":");
	}

	private void shaders(String pack) {
		c.runOnClient(mc -> {
			try {
				Path zip = Path.of(pack), to = mc.gameDirectory.toPath().resolve("shaderpacks");
				Files.createDirectories(to);
				if (!Files.exists(to.resolve(zip.getFileName()))) Files.copy(zip, to.resolve(zip.getFileName()));
				Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
				Object config = iris.getMethod("getIrisConfig").invoke(null);
				config.getClass().getMethod("setShaderPackName", String.class).invoke(config, zip.getFileName().toString());
				config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, true);
				config.getClass().getMethod("save").invoke(config);
				iris.getMethod("reload").invoke(null);
			} catch (ReflectiveOperationException | IOException e) {
				throw new AssertionError("No shader pack", e);
			}
		});
		c.waitTicks(20);
		c.runOnClient(mc -> { if (!Shine.shaders()) throw new AssertionError("The shader pack is not on: " + pack); });
	}

	/** Not in a whole run: what shines, with several shader packs. First drawn as it is then, and then the way the game would without them. */
	private void shining(TestSingleplayerContext world) {
		size(new int[]{854, 480, 2});
		c.runOnClient(mc -> mc.gui.hud.toggle());
		world.getServer().runCommand("execute as @p at @s align xyz run tp @s ~0.5 ~ ~0.5 27 -28"); // from the front the view is from above then
		for (String pack : packs()) {
			shaders(pack);
			String name = pack.substring(pack.lastIndexOf('/') + 1).replaceAll("[^A-Za-z].*", "").toLowerCase(Locale.ROOT);
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			for (int kind : new int[]{-1, 0}) {
				c.runOnClient(mc -> Shine.pretend(kind));
				for (String time : new String[]{"noon", "midnight"}) {
					world.getServer().runCommand("time set " + time);
					for (String aura : new String[]{"blossoms", "galaxy"}) {
						set("wear.aura", aura);
						c.waitTicks(8);
						c.takeScreenshot("shine-" + name + "-" + (kind < 0 ? "ours" : "plain") + "-" + time + "-" + aura);
					}
				}
			}
			set("wear.aura", "");
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		}
		c.runOnClient(mc -> Shine.pretend(-1));
		c.runOnClient(mc -> mc.gui.hud.toggle());
	}

	/** New in game 1.0, part one: skins with depth, motion blur and colors, food, and what was picked up. */
	private void lenses(TestSingleplayerContext world) {
		world.getServer().runCommand("time set 2000");
		world.getServer().runCommand("gamemode survival @p");
		world.getServer().runCommand("execute as @p at @s align xyz run tp @s ~0.5 ~ ~0.5 27 4");
		c.runOnClient(mc -> Skins.look());
		wait(mc -> Skins.all.stream().anyMatch(s -> s.name.equals("Skater")));
		c.runOnClient(mc -> Skins.pretend(Skins.all.stream().filter(s -> s.name.equals("Skater")).findFirst().orElseThrow()));
		for (boolean on : new boolean[]{false, true}) {
			set("f.depth", on);
			for (CameraType t : new CameraType[]{CameraType.THIRD_PERSON_FRONT, CameraType.THIRD_PERSON_BACK, CameraType.FIRST_PERSON}) {
				c.runOnClient(mc -> mc.options.setCameraType(t));
				c.waitTicks(6);
				c.takeScreenshot("depth-" + (on ? "on" : "off") + "-" + t.name().toLowerCase(Locale.ROOT).replace('_', '-'));
			}
		}
		c.runOnClient(mc -> mc.gui.setScreen(new ClientMenu(null, ClientMenu.Page.COSMETICS)));
		shot("depth-menu");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		if (packs().length > 0) {
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			c.waitTicks(10);
			c.takeScreenshot("depth-shaders");
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		}

		// something to look at: water, flowers, a lamp, animals
		run(world, "fill ~-3 ~-1 ~6 ~2 ~-1 ~10 minecraft:water");
		run(world, "fill ~4 ~ ~6 ~5 ~3 ~7 minecraft:cherry_log");
		run(world, "fill ~2 ~4 ~4 ~7 ~6 ~9 minecraft:cherry_leaves");
		run(world, "setblock ~-1 ~ ~4 minecraft:poppy");
		run(world, "setblock ~-2 ~ ~5 minecraft:cornflower");
		run(world, "setblock ~1 ~ ~5 minecraft:dandelion");
		run(world, "fill ~-5 ~ ~7 ~-5 ~2 ~7 minecraft:oak_log");
		run(world, "setblock ~-5 ~3 ~7 minecraft:glowstone");
		run(world, "summon minecraft:sheep ~0.5 ~ ~7 {NoAI:1b,Color:4b,Rotation:[160f,0f]}");
		run(world, "tp @s ~ ~ ~ 0 8");
		c.waitTicks(20);
		set("f.colors", true);
		for (int i = 0; i < Lens.LOOKS.size(); i++) {
			set("f.colors.look", i);
			c.waitTicks(5);
			c.takeScreenshot("colors-" + Lens.LOOKS.get(i).name().toLowerCase(Locale.ROOT).replace(' ', '-'));
		}
		set("f.colors.look", 0);
		for (Object[] o : new Object[][]{{"light", 1.4}, {"contrast", 0.6}, {"colors", 1.8}, {"warm", -0.9}, {"edges", 1.0}}) {
			set("f.colors." + o[0], o[1]);
			c.waitTicks(4);
			c.takeScreenshot("colors-by-hand-" + o[0]);
			set("f.colors." + o[0], null);
		}
		set("f.motion", true);
		c.waitTicks(5);
		if (!c.computeOnClient(Lens::works)) throw new AssertionError("Motion blur and colors are not drawn");
		set("f.colors", false);
		for (int much : new int[]{3, 6, 10}) {
			set("f.motion.much", much);
			for (int i = 0; i < 12; i++) {
				c.runOnClient(mc -> mc.player.setYRot(mc.player.getYRot() + 3));
				c.waitTick();
			}
			c.takeScreenshot("motion-" + much);
			c.waitTicks(40);
			c.takeScreenshot("motion-" + much + "-after");
			c.runOnClient(mc -> mc.player.setYRot(0));
			c.waitTicks(30);
		}
		set("f.motion.much", null);
		set("f.motion", false);

		// food, and things from the ground
		set("f.meal", true);
		set("f.picked", true);
		world.getServer().runOnServer(s -> {
			s.getPlayerList().getPlayers().get(0).getFoodData().setFoodLevel(9);
			s.getPlayerList().getPlayers().get(0).getFoodData().setSaturation(5);
		});
		world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:cooked_beef 12");
		c.waitTicks(15);
		c.takeScreenshot("meal-beef");
		world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:cookie 12");
		c.waitTicks(15);
		c.takeScreenshot("meal-cookie");
		world.getServer().runCommand("item replace entity @p hotbar.3 with minecraft:golden_carrot 5");
		world.getServer().runCommand("item replace entity @p hotbar.5 with minecraft:cobblestone 40");
		run(world, "summon minecraft:item ~ ~ ~ {Item:{id:\"minecraft:diamond\",count:3}}");
		run(world, "summon minecraft:item ~ ~ ~ {Item:{id:\"minecraft:cobblestone\",count:12}}");
		run(world, "summon minecraft:item ~ ~ ~ {Item:{id:\"minecraft:waxed_lightly_weathered_cut_copper_stairs\",count:2}}");
		c.waitTicks(25);
		c.runOnClient(mc -> mc.gui.toastManager().clear());
		c.waitTicks(2);
		c.takeScreenshot("picked");
		run(world, "summon minecraft:item ~ ~ ~ {Item:{id:\"minecraft:cobblestone\",count:5}}");
		c.waitTicks(14);
		c.takeScreenshot("picked-more");
		c.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
		c.waitTicks(4);
		int[] at = c.computeOnClient(mc -> { // the golden carrots in the bar at the bottom
			int k = (int) mc.getWindow().getGuiScale(), x = (mc.getWindow().getGuiScaledWidth() - 176) / 2, y = (mc.getWindow().getGuiScaledHeight() - 166) / 2;
			return new int[]{(x + 8 + 3 * 18 + 8) * k, (y + 142 + 8) * k};
		});
		c.getInput().setCursorPos(at[0], at[1]);
		c.waitTicks(6);
		c.takeScreenshot("meal-hint");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		for (String f : new String[]{"depth", "motion", "colors", "meal", "picked"}) {
			c.runOnClient(mc -> mc.gui.setScreen(new ClientMenu(null, ClientMenu.Page.FEATURES)));
			c.waitTicks(3);
			press(f.equals("meal") ? "g:PLAY" : f.equals("picked") ? "g:SCREEN" : "g:VIEW");
			c.waitTicks(3);
			reveal("o:" + f);
			press("o:" + f);
			if (f.equals("colors")) {
				c.waitTicks(4);
				click("look2");
			}
			shot("settings-" + f);
		}
		c.runOnClient(mc -> mc.gui.setScreen(null));
		c.runOnClient(mc -> Skins.pretend(null));
	}

	/** New in game 1.0, part two: chests and the bag get sorted, searched, and moved by dragging and with the wheel. */
	private void bags(TestSingleplayerContext world) {
		world.getServer().runCommand("gamemode survival @p");
		world.getServer().runCommand("execute as @p at @s align xyz run tp @s ~0.5 ~ ~0.5 0 30");
		run(world, "setblock ~ ~ ~2 minecraft:chest[facing=north,type=right]");
		run(world, "setblock ~-1 ~ ~2 minecraft:chest[facing=north,type=left]");
		String[] things = {"cobblestone 40", "diamond 3", "oak_log 12", "cobblestone 30", "iron_ingot 64", "apple 2", "oak_log 60", "torch 20", "diamond 1", "iron_ingot 10", "stone_pickaxe 1", "bread 5", "apple 9", "torch 50",
				"white_wool 7", "red_wool 30", "white_wool 64", "cobblestone 64", "iron_sword[damage=40] 1", "iron_sword 1", "ender_pearl 9", "ender_pearl 16"};
		int[] where = {1, 4, 5, 9, 11, 13, 17, 20, 22, 26, 3, 8, 15, 24, 0, 6, 12, 19, 25, 10, 2, 23};
		for (int i = 0; i < things.length; i++) run(world, "item replace block ~" + (where[i] % 2 == 0 ? "" : "-1") + " ~ ~2 container." + where[i] + " with minecraft:" + things[i]);
		for (int i = 0; i < 14; i++) world.getServer().runCommand("item replace entity @p inventory." + (i * 5 + 2) % 27 + " with minecraft:" + things[(i * 3 + 1) % things.length]);
		world.getServer().runCommand("item replace entity @p hotbar.0 with minecraft:stick 3");
		set("f.bags", true);
		c.waitTicks(10);
		c.runOnClient(mc -> mc.gui.toastManager().clear());
		for (boolean glass : new boolean[]{false, true}) {
			set("look.glass", glass);
			c.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			c.waitFor(mc -> mc.gui.screen() instanceof AbstractContainerScreen<?>);
			c.waitTicks(5);
			c.takeScreenshot("bags-before" + (glass ? "-glass" : ""));
			if (!glass) {
				List<String> had = things(), bar = bar();
				bag("sortCONTAINER");
				c.waitTicks(4);
				bag("sortINVENTORY");
				c.waitTicks(8);
				if (!had.equals(things())) throw new AssertionError("Sorting has lost or made something: " + had + " / " + things());
				if (!bar.equals(bar())) throw new AssertionError("The bar at the bottom is not as it was: " + bar + " / " + bar());
				c.takeScreenshot("bags-sorted");
				bag("find");
				c.getInput().typeChars("wool");
				c.waitTicks(4);
				c.takeScreenshot("bags-search");
				c.getInput().pressKey(InputConstants.KEY_ESCAPE);
				c.waitTicks(3);
				over(0);
				c.runOnClient(mc -> mc.gui.toastManager().clear());
				c.getInput().scroll(-1);
				c.waitTicks(2);
				c.getInput().scroll(-1);
				c.waitTicks(4);
				c.takeScreenshot("bags-wheel");
				c.getInput().holdShift();
				for (int i : new int[]{45, 2, 3, 4, 5, 6}) { // the button goes down where nothing lies
					over(i);
					if (i == 45) c.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
					c.waitTicks(2);
				}
				c.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
				c.getInput().releaseShift();
				c.waitTicks(4);
				c.takeScreenshot("bags-dragged");
				if (!had.equals(things())) throw new AssertionError("Moving has lost or made something");
			}
			c.getInput().pressKey(InputConstants.KEY_ESCAPE);
			c.waitTicks(5);
		}
		c.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
		c.waitTicks(5);
		c.takeScreenshot("bags-own-glass");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		set("look.glass", false);
		c.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
		c.waitTicks(5);
		c.takeScreenshot("bags-own");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		c.runOnClient(mc -> mc.gui.setScreen(new ClientMenu(null, ClientMenu.Page.FEATURES)));
		c.waitTicks(3);
		press("g:PLAY");
		c.waitTicks(3);
		press("o:bags");
		shot("settings-bags");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		set("f.bags", false);
	}

	/** Everything in the chest and the bag, by name and number. */
	private List<String> things() {
		return c.computeOnClient(mc -> {
			Map<String, Integer> all = new java.util.TreeMap<>();
			List<ItemStack> in = new java.util.ArrayList<>(mc.player.containerMenu.getItems());
			in.add(mc.player.containerMenu.getCarried());
			for (ItemStack s : in) if (!s.isEmpty()) all.merge(s.getItem() + " " + s.getDamageValue(), s.getCount(), Integer::sum);
			return all.entrySet().stream().map(Object::toString).toList();
		});
	}

	private List<String> bar() { return c.computeOnClient(mc -> mc.player.getInventory().getNonEquipmentItems().subList(0, 9).stream().map(Object::toString).toList()); }

	private void bag(String button) {
		if (!c.computeOnClient(mc -> Bags.press(button))) throw new AssertionError("No button " + button);
		c.waitTicks(2);
	}

	/** The mouse over this place of what is open. */
	private void over(int slot) {
		int[] at = c.computeOnClient(mc -> Bags.place(slot));
		c.getInput().setCursorPos(at[0], at[1]);
		c.waitTicks(2);
	}

	/** Only with "[best]": OXYGEN together with all the mods that the launcher recommends. */
	private void best(TestSingleplayerContext world) {
		System.out.println("OXYGEN test: there are " + FabricLoader.getInstance().getAllMods().size() + " mods: " + FabricLoader.getInstance().getAllMods().stream().map(m -> m.getMetadata().getId()).filter(i -> !i.startsWith("fabric-")).sorted().toList());
		world.getServer().runCommand("time set noon");
		for (String s : List.of("fill ~-12 ~-1 ~4 ~12 ~-1 ~20 grass_block", "fill ~-9 ~-1 ~8 ~-4 ~-1 ~14 water", "fill ~-1 ~ ~9 ~3 ~3 ~9 glass", "place feature fancy_oak ~6 ~ ~10", "place feature cherry ~-2 ~ ~16", "setblock ~4 ~ ~6 torch", "summon cow ~2 ~ ~6", "give @p torch 3", "give @p enchanted_book[stored_enchantments={sharpness:5}]", "give @p shulker_box[container=[{slot:0,item:{id:diamond,count:5}}]]"))
			world.getServer().runCommand("execute as @p at @s rotated 0 0 run " + s);
		world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 8");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		c.waitTicks(120);
		c.runOnClient(mc -> mc.gui.toastManager().clear());
		c.takeScreenshot("best-noon");
		world.getServer().runCommand("time set midnight");
		c.waitTicks(40);
		c.takeScreenshot("best-night");
		world.getServer().runCommand("time set 1000");
		world.getServer().runCommand("weather rain");
		c.waitTicks(140);
		c.takeScreenshot("best-rain");
		world.getServer().runCommand("weather clear");
		c.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		c.waitTicks(20);
		c.takeScreenshot("best-you");
		c.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		c.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
		c.waitTicks(20);
		c.takeScreenshot("best-bag");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		c.runOnClient(mc -> mc.gui.setScreen(new PauseScreen(true)));
		c.waitTicks(20);
		c.takeScreenshot("best-pause");
		c.runOnClient(mc -> mc.gui.setScreen(new ClientMenu(null, ClientMenu.Page.FEATURES)));
		shot("best-menu");
		c.runOnClient(mc -> mc.gui.setScreen(null));
	}

	/** New in game 1.0, part three: friends in a world of your own. This goes through the real service; when that doesn't answer, the pages are looked at without it. */
	private void together(TestSingleplayerContext world) {
		set("together.friends", null);
		c.runOnClient(mc -> { // a key of ours that the game itself needs would do two things
			java.util.Map<String, String> keys = new java.util.TreeMap<>();
			for (net.minecraft.client.KeyMapping k : mc.options.keyMappings) keys.merge(k.getDefaultKey().getName(), k.getName(), (a, b) -> a + " " + b);
			System.out.println("OXYGEN test: keys " + keys);
		});
		c.runOnClient(mc -> mc.gui.setScreen(new PauseScreen(true)));
		c.waitTicks(20);
		c.takeScreenshot("together-pause");
		c.runOnClient(mc -> mc.gui.setScreen(new TogetherScreen(null)));
		shot("together-closed");
		world.getServer().runOnServer(s -> s.setUsesAuthentication(false)); // there are no Microsoft accounts here
		click("open");
		c.takeScreenshot("together-getting");
		wait(mc -> Together.state(mc) != Together.State.GETTING);
		c.waitTicks(3);
		c.takeScreenshot("together-opening");
		for (int i = 0; i < 4; i++) wait(mc -> Together.state(mc) != Together.State.OPENING);
		Together.State st = c.computeOnClient(Together::state);
		String at = Together.address();
		System.out.println("OXYGEN test: together is " + st + " at " + at + ", " + Together.problem());
		UUID id = UUID.nameUUIDFromBytes("OfflinePlayer:Maple".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		if (st == Together.State.OPEN) {
			String look = answer(Stranger.look(at, SharedConstants.getCurrentVersion().protocolVersion()));
			System.out.println("OXYGEN test: from far away it looks like " + look.substring(0, Math.min(200, look.length())));
			if (!look.contains("\"players\"")) throw new AssertionError("The address doesn't lead into the world: " + look);
			String no = answer(Stranger.come(at, SharedConstants.getCurrentVersion().protocolVersion(), "Maple", id));
			System.out.println("OXYGEN test: somebody at the door hears " + no);
			if (!no.contains("has to let you in first")) throw new AssertionError("Somebody came in without a yes: " + no);
		} else {
			shot("together-trouble");
			c.runOnClient(Together::close);
			c.runOnClient(mc -> Together.pretend = true);
			c.runOnClient(Together::open);
			if (c.computeOnClient(mc -> Together.knock(new NameAndId(id, "Maple"))) == null) throw new AssertionError("Somebody came in without a yes");
		}
		shot("together-open");
		c.runOnClient(mc -> mc.gui.toastManager().clear());
		c.computeOnClient(mc -> Together.knock(new NameAndId(UUID.nameUUIDFromBytes(new byte[]{1}), "Juno")));
		shot("together-asked");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		c.waitTicks(5);
		c.takeScreenshot("together-door");
		c.getInput().pressKey(Oxygen.letInKey);
		c.waitTicks(4);
		if (c.computeOnClient(mc -> Together.knock(new NameAndId(id, "Maple"))) != null) throw new AssertionError("The one who was let in can't come in");
		if (st == Together.State.OPEN) {
			String yes = answer(Stranger.come(at, SharedConstants.getCurrentVersion().protocolVersion(), "Maple", id));
			System.out.println("OXYGEN test: after a yes the door says " + yes);
			if (!yes.equals("2") && !yes.equals("3")) throw new AssertionError("The one who was let in can't come in: " + yes);
		}
		c.runOnClient(mc -> mc.gui.setScreen(new PauseScreen(true)));
		c.waitTicks(20);
		c.takeScreenshot("together-pause-open");
		c.runOnClient(mc -> mc.gui.setScreen(new TogetherScreen(null)));
		c.waitTicks(3);
		click("copy");
		shot("together-copied");
		click("close");
		shot("together-again");
		if (c.computeOnClient(mc -> mc.getSingleplayerServer().isPublished())) throw new AssertionError("The world is still open");
		if (st == Together.State.OPEN) {
			String gone = answer(Stranger.look(at, SharedConstants.getCurrentVersion().protocolVersion()));
			System.out.println("OXYGEN test: once it is closed it looks like " + gone.substring(0, Math.min(160, gone.length())));
		}
		c.runOnClient(mc -> mc.keyboardHandler.setClipboard("quiet-maple.eu-central.e4mc.link"));
		c.runOnClient(mc -> mc.gui.setScreen(new ServersScreen(null)));
		shot("together-join");
		c.runOnClient(mc -> mc.keyboardHandler.setClipboard(""));
		c.runOnClient(mc -> mc.gui.setScreen(null));
		c.runOnClient(mc -> Together.pretend = false);
		set("together.friends", null);
	}

	private static FriendlyByteBuf bytes(String hex) { return new FriendlyByteBuf(Unpooled.wrappedBuffer(HexFormat.of().parseHex(hex))); }

	private static final UUID[] FRIENDS = new UUID[4];

	/** What the server says every two seconds as long as somebody dances. */
	private static void dance(int age) {
		String[] what = {"cheer", "robot", "groove", "disco"};
		for (int i = 0; i < what.length; i++) Dance.heard(FRIENDS[i], what[i], age + 350 * i);
	}

	private static Object hidden(Class<?> of, String name) {
		try {
			java.lang.reflect.Field f = of.getDeclaredField(name);
			f.setAccessible(true);
			return f.get(null);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			throw new AssertionError(e);
		}
	}

	/** New in game 1.1: friends who dance, and voice chat with one click. */
	@SuppressWarnings("unchecked")
	private void friends(TestSingleplayerContext world) {
		// what the plugin of the owner's server app sends and takes, byte for byte (written down from its Dances.java)
		UUID robin = UUID.fromString("7a51c2a5-0000-4000-8000-000000000001");
		if (!Relay.Theirs.CODEC.decode(bytes("7a51c2a50000400080000000000000010477617665000004d2")).equals(new Relay.Theirs(robin, "wave", 1234))) throw new AssertionError("A dance from the server app is read wrong");
		if (!Relay.Theirs.CODEC.decode(bytes("7a51c2a50000400080000000000000010000000000" + "aabb")).equals(new Relay.Theirs(robin, "", 0))) throw new AssertionError("The end of a dance is read wrong");
		if (!Relay.Hello.CODEC.decode(bytes("0d766f6963653d322e362e32350a")).text().equals("voice=2.6.25\n")) throw new AssertionError("The hello of the server app is read wrong");
		FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());
		Relay.Mine.CODEC.encode(out, new Relay.Mine("wave"));
		if (!out.equals(bytes("0477617665"))) throw new AssertionError("The server app would not understand a dance");
		for (Dance d : Dance.ALL) if (!d.id().matches("[a-z0-9_]{1,24}")) throw new AssertionError("The server would not pass on " + d.id());

		// four friends next to each other, and you in front of them
		world.getServer().runCommand("time set 1000");
		world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 4");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		Path fourth = Skins.folder().resolve("Birch.png");
		c.runOnClient(mc -> Skins.look());
		wait(mc -> Skins.all.size() >= 3);
		try {
			Files.copy(Skins.all.getFirst().file, fourth);
		} catch (IOException e) {
			throw new AssertionError(e);
		}
		for (int i = 0; i < 40 && Skins.all.size() < 4; i++) {
			sleep(250);
			c.runOnClient(mc -> Skins.look());
			c.waitTick();
		}
		c.runOnClient(mc -> {
			String[] names = {"Robin", "Juno", "Maple", "Birch"};
			Look[] looks = {new Look("koi", "crown", "", "glasswings", "", ""), new Look("", "year", "pip", "halo", "", ""), new Look("galaxy", "", "", "butterfly", "", ""), new Look("aurora", "crown", "", "", "", "")};
			Map<Identifier, Look> seen = (Map<Identifier, Look>) hidden(Look.class, "SEEN");
			for (int i = 0; i < names.length; i++) {
				FRIENDS[i] = new UUID(names[i].hashCode(), i + 1);
				Skins.Skin s = Skins.all.get(i % Skins.all.size());
				PlayerSkin skin = new PlayerSkin(new ClientAsset.ResourceTexture(s.picture, s.picture), null, null, s.slim() ? PlayerModelType.SLIM : PlayerModelType.WIDE, true);
				seen.put(s.picture, looks[i]);
				AbstractClientPlayer p = new RemotePlayer(mc.level, new GameProfile(FRIENDS[i], names[i])) {
					@Override
					public PlayerSkin getSkin() { return skin; }
				};
				p.setId(47_200 + i);
				double side = (i - 1.5) * 1.75, z = 4.4 - Math.abs(i - 1.5) * 0.35;
				p.snapTo(mc.player.getX() - side, mc.player.getY(), mc.player.getZ() + z, 180 - (float) (i - 1.5) * 12, 0);
				p.yBodyRot = p.yBodyRotO = p.yHeadRot = p.yHeadRotO = p.getYRot();
				mc.level.addEntity(p);
			}
		});
		c.waitTicks(10);
		c.takeScreenshot("friends-stand");
		c.runOnClient(mc -> dance(900));
		c.waitTicks(8);
		c.takeScreenshot("friends-dance");
		sleep(500);
		c.waitTicks(6);
		c.takeScreenshot("friends-dance-later");
		c.runOnClient(mc -> Dance.heard(FRIENDS[1], "", 0));
		sleep(400);
		c.waitTicks(2);
		if (c.computeOnClient(mc -> Dance.theirs(FRIENDS[1])) != null || c.computeOnClient(mc -> Dance.theirs(FRIENDS[0])) == null) throw new AssertionError("The wrong one has stopped");
		c.runOnClient(mc -> Dance.heard(FRIENDS[1], "robot", 0)); // the same again is a new one
		c.runOnClient(mc -> Dance.heard(FRIENDS[2], "a_new_one_from_later", 0));
		sleep(400);
		if (c.computeOnClient(mc -> Dance.theirs(FRIENDS[1])) == null || c.computeOnClient(mc -> Dance.theirs(FRIENDS[2])) != null) throw new AssertionError("Dancing again doesn't work");
		c.runOnClient(mc -> Dance.heard(FRIENDS[3], "wave", 100));
		sleep(3000);
		if (c.computeOnClient(mc -> Dance.theirs(FRIENDS[3])) != null) throw new AssertionError("A short one doesn't end by itself");
		c.runOnClient(mc -> Dance.heard(FRIENDS[3], "wave", 3100)); // said again a little late
		if (c.computeOnClient(mc -> Dance.theirs(FRIENDS[3])) != null) throw new AssertionError("A short one begins again");
		sleep(3000);
		for (UUID id : FRIENDS) c.computeOnClient(mc -> Dance.theirs(id));
		sleep(300);
		for (UUID id : FRIENDS) if (c.computeOnClient(mc -> Dance.theirs(id)) != null) throw new AssertionError("The server is silent, and somebody still dances");

		// a world of your own passes on what you do
		c.runOnClient(mc -> {
			if (!Relay.works()) throw new AssertionError("A world of your own doesn't pass dances on");
			Dance.play(mc, Dance.find("cheer"));
		});
		c.waitTicks(6);
		Map<UUID, ?> doing = (Map<UUID, ?>) hidden(Relay.class, "DOING");
		String during = world.getServer().computeOnServer(s -> doing.toString());
		c.runOnClient(mc -> { // the camera looks back at you now, so they stand behind you
			double[][] at = {{-3, -1.1}, {-1.5, -2}, {1.5, -2}, {3, -1.1}};
			for (int i = 0; i < at.length; i++) {
				Entity e = mc.level.getEntity(47_200 + i);
				e.snapTo(mc.player.getX() + at[i][0], mc.player.getY(), mc.player.getZ() + at[i][1], (float) at[i][0] * 5, 0);
				if (e instanceof AbstractClientPlayer p) p.yBodyRot = p.yBodyRotO = p.yHeadRot = p.yHeadRotO = p.getYRot();
			}
		});
		c.runOnClient(mc -> dance(700));
		sleep(600);
		c.waitTicks(4);
		c.takeScreenshot("friends-all");
		c.getInput().holdKeyFor(InputConstants.KEY_W, 3);
		c.waitTicks(12);
		String after = world.getServer().computeOnServer(s -> doing.toString());
		System.out.println("OXYGEN test: the world knows of " + during + ", then of " + after);
		if (!during.contains("cheer") || !after.equals("{}")) throw new AssertionError("The world doesn't know who dances");
		c.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		c.runOnClient(mc -> mc.gui.setScreen(new ClientMenu(null, ClientMenu.Page.COSMETICS)));
		c.waitTicks(3);
		press("w:DANCES");
		shot("friends-menu");
		press("w:CAPES"); // the menu remembers it, and what comes next begins there
		c.waitTicks(2);
		c.runOnClient(mc -> mc.gui.setScreen(null));
		c.runOnClient(mc -> { for (int i = 0; i < FRIENDS.length; i++) mc.level.removeEntity(47_200 + i, Entity.RemovalReason.DISCARDED); });
		c.runOnClient(mc -> Skins.all.stream().filter(s -> s.name.equals("Birch")).toList().forEach(Skins::remove));

		// Voice chat says things from a thread of its own, with letters that haven't been shown before. Without ChatMixin the whole game closes here.
		Thread other = new Thread(() -> Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Component.literal("Microphone unavailable \u0174\u0219\u0127 \u0416\u0429\u042E \u03A8\u03A9")));
		other.start();
		try {
			other.join(5000);
		} catch (InterruptedException e) {
			throw new AssertionError(e);
		}
		c.waitTicks(6);
		c.takeScreenshot("friends-chat");

		// voice chat: the server has it, this game hasn't
		if (FabricLoader.getInstance().isModLoaded("voicechat")) return;
		ServerData there = new ServerData("Friends", "localhost:25", ServerData.Type.OTHER);
		c.runOnClient(mc -> mc.gui.toastManager().clear());
		c.runOnClient(mc -> Talk.pretend(there));
		c.waitTicks(5);
		c.takeScreenshot("talk-offer");
		// most servers for friends bring this message along, right when you join
		c.runOnClient(mc -> SystemToast.add(mc.gui.toastManager(), SystemToast.SystemToastId.UNSECURE_SERVER_WARNING, Component.translatable("multiplayer.unsecureserver.toast.title"),
				Component.translatable("multiplayer.unsecureserver.toast")));
		for (int i = 0; i < 6; i++) {
			sleep(250);
			c.waitTicks(4);
		}
		c.takeScreenshot("talk-offer-low");
		c.runOnClient(mc -> mc.options.guiScale().set(1));
		for (int i = 0; i < 4; i++) {
			sleep(250);
			c.waitTicks(4);
		}
		c.takeScreenshot("talk-offer-wide");
		c.runOnClient(mc -> mc.options.guiScale().set(3));
		c.runOnClient(mc -> mc.gui.toastManager().clear());
		c.runOnClient(mc -> PauseMenu.pretend = there);
		c.runOnClient(mc -> PauseMenu.pretendOn = List.of(new PlayerInfo(new GameProfile(new UUID(1, 1), "Player0"), false), new PlayerInfo(new GameProfile(new UUID(2, 2), "Maple"), false)));
		c.runOnClient(mc -> mc.gui.setScreen(new PauseScreen(true)));
		c.waitTicks(20);
		shot("talk-pause");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		c.waitTicks(3);
		c.getInput().pressKey(Oxygen.letInKey);
		c.waitTicks(4);
		if (!(c.computeOnClient(mc -> mc.gui.screen()) instanceof TalkScreen)) throw new AssertionError("The key doesn't open the page for voice chat");
		shot("talk-page");
		Path dry = Config.home().resolve("talk.txt");
		System.setProperty("oxygen.dryrun", dry.toString());
		click("get");
		c.takeScreenshot("talk-getting");
		for (int i = 0; i < 6 && !Files.exists(dry); i++) wait(mc -> Files.exists(dry));
		c.waitTicks(3);
		c.takeScreenshot("talk-restart");
		try (Stream<Path> s = Files.list(Talk.folder())) {
			List<Path> got = s.filter(p -> p.getFileName().toString().startsWith("voicechat-fabric-")).toList();
			String cmd = Files.exists(dry) ? Files.readString(dry) : "nothing";
			System.out.println("OXYGEN test: got " + got + ", then starts with " + cmd.substring(Math.max(0, cmd.length() - 260)).replace("\n", " "));
			if (got.size() != 1 || !cmd.contains("--quickPlayMultiplayer\nlocalhost:25")) throw new AssertionError("Voice chat was not set up");
			Files.delete(got.getFirst()); // the next game of this test does without
			Files.delete(dry);
		} catch (IOException e) {
			throw new AssertionError(e);
		}
		System.clearProperty("oxygen.dryrun");
		c.runOnClient(mc -> {
			Talk.pretend(null);
			PauseMenu.pretend = null;
			mc.gui.setScreen(null);
		});
	}

	/** Waits for somebody far away while the game goes on. */
	private String answer(java.util.concurrent.CompletableFuture<String> from) {
		wait(mc -> from.isDone());
		wait(mc -> from.isDone());
		return from.getNow("no answer");
	}

	/** The block outline: its settings, every way it can look in the world, how it glides to the next block, and mining. */
	private void outlines(TestSingleplayerContext world) {
		String[] keys = {"style", "paint", "color", "color.hue", "color.tone", "fill", "wide", "breathe", "tool", "glide", "whole", "mine"};
		for (String k : keys) set("f.outline." + k, null);
		world.getServer().runCommand("time set noon");
		run(world, "fill ~-8 ~ ~1 ~6 ~4 ~9 minecraft:air");
		world.getServer().runCommand("kill @e[type=minecraft:item]");
		world.getServer().runCommand("execute as @p at @s align xyz run tp @s ~0.5 ~ ~0.5 27 27"); // the block at ~-1 ~ ~2 is seen over its corner
		world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:air");

		c.runOnClient(mc -> mc.gui.setScreen(new ClientMenu(null, ClientMenu.Page.FEATURES)));
		c.waitTicks(3);
		press("g:VIEW");
		c.waitTicks(3);
		click("o:outline");
		shot("outline-settings-off");
		click("sheetswitch");
		c.waitTicks(40);
		shot("outline-settings");
		click("opf.outline.style1");
		click("opf.outline.paint2");
		c.waitTicks(20);
		shot("outline-settings-neon");
		click("opf.outline.style2");
		click("opf.outline.paint0");
		click("colf.outline.color8");
		c.waitTicks(3);
		click("huef.outline.color"); // the middle of it
		c.waitTicks(30);
		shot("outline-settings-own");
		size(new int[]{1280, 720, 2});
		shot("outline-settings-large");
		size(new int[]{960, 720, 3});
		shot("outline-settings-small");
		size(new int[]{1280, 720, 3});
		c.waitTicks(4);
		c.runOnClient(mc -> mc.gui.screen().mouseScrolled(mc.gui.screen().width - 70, mc.gui.screen().height / 2.0, 0, -9));
		shot("outline-settings-low");
		c.runOnClient(mc -> mc.gui.setScreen(new ClientMenu(null, ClientMenu.Page.CROSSHAIR)));
		set("cross.color", 8);
		shot("crosshair-own");
		c.runOnClient(mc -> mc.gui.screen().mouseScrolled(mc.gui.screen().width - 70, mc.gui.screen().height - 40, 0, -9));
		shot("crosshair-own-low");
		click("tooutline");
		c.runOnClient(mc -> { if (!places(mc).containsKey("sheetswitch")) throw new AssertionError("No way from the crosshair to the outline: " + places(mc).keySet()); });
		set("cross.color", null);
		c.runOnClient(mc -> mc.gui.setScreen(null));
		c.runOnClient(mc -> { if (!Features.OUTLINE.on()) throw new AssertionError("The outline is not on"); });

		// what it is called, what has to be there, and the settings for it
		Object[][] all = {{"first", "setblock ~-1 ~ ~2 minecraft:stone"},
				{"thick", "setblock ~-1 ~ ~2 minecraft:bookshelf", "paint", 0, "color", 3, "wide", 6, "fill", 0},
				{"rainbow", "setblock ~-1 ~ ~2 minecraft:smooth_quartz", "paint", 2, "wide", 4},
				{"corners", "setblock ~-1 ~ ~2 minecraft:chest[type=left,facing=north]", "setblock ~ ~ ~2 minecraft:chest[type=right,facing=north]", "style", 2, "paint", 0, "color", 1, "wide", 6},
				{"half", "setblock ~-1 ~ ~2 minecraft:chest[type=left,facing=north]", "setblock ~ ~ ~2 minecraft:chest[type=right,facing=north]", "whole", false},
				{"door", "setblock ~-1 ~ ~2 minecraft:oak_door[half=lower,facing=south]", "setblock ~-1 ~1 ~2 minecraft:oak_door[half=upper,facing=south]", "fill", 0.3},
				{"stairs", "setblock ~-1 ~ ~2 minecraft:stone_brick_stairs[facing=south]", "style", 3, "fill", 0.5},
				{"fence", "setblock ~-1 ~ ~2 minecraft:oak_fence[east=true,north=true]", "paint", 0, "color", 4, "fill", 0.4},
				{"block", "setblock ~-1 ~ ~2 minecraft:gold_block", "paint", 3, "fill", 0.3},
				{"glass", "fill ~-5 ~ ~5 ~2 ~2 ~5 minecraft:light_blue_stained_glass", "setblock ~-1 ~ ~2 minecraft:light_blue_stained_glass", "wide", 5, "fill", 0.3},
				{"tool", "setblock ~-1 ~ ~2 minecraft:diamond_ore", "tool", true, "wide", 4, "fill", 0.25},
				{"night", "setblock ~-1 ~ ~2 minecraft:deepslate_bricks", "style", 1, "paint", 2, "fill", 0.1}};
		for (Object[] a : all) {
			for (String k : keys) set("f.outline." + k, null);
			run(world, "fill ~-5 ~ ~1 ~2 ~2 ~5 minecraft:air");
			if (a[0].equals("night")) world.getServer().runCommand("time set midnight");
			for (int i = 1; i < a.length; i++) {
				if (a[i].toString().contains("minecraft:")) run(world, a[i].toString());
				else set("f.outline." + a[i], a[++i]);
			}
			c.waitTicks(14);
			c.takeScreenshot("outline-" + a[0]);
		}
		world.getServer().runCommand("time set noon");
		for (String k : keys) set("f.outline." + k, null);
		// from a stone to a slab two blocks further, and then into the sky
		run(world, "setblock ~-1 ~ ~2 minecraft:stone");
		run(world, "setblock ~1 ~ ~2 minecraft:oak_slab");
		set("f.outline.wide", 5);
		long clock = 1_000_000_000_000L;
		c.runOnClient(mc -> Outline.pretend(clock));
		c.waitTicks(3);
		for (int i = 1; i <= 8; i++) {
			long now = clock + i * 100_000_000L;
			c.runOnClient(mc -> Outline.pretend(now));
			c.waitTicks(1);
		}
		float[][] looks = {{-27, 30}, {-27, 30}, {-27, 30}, {-27, 30}, {-27, -40}, {-27, -40}};
		int[] later = {20, 55, 110, 400, 440, 700};
		for (int i = 0; i < looks.length; i++) {
			float[] to = looks[i];
			long now = clock + 800_000_000L + later[i] * 1_000_000L;
			if (i == 0 || i == 4) { // first only the head, with the clock standing still
				c.runOnClient(mc -> {
					mc.player.setYRot(to[0]);
					mc.player.setXRot(to[1]);
				});
				c.waitTicks(3);
			}
			c.runOnClient(mc -> Outline.pretend(now));
			c.waitTicks(1);
			c.takeScreenshot("outline-glide-" + later[i]);
		}
		c.runOnClient(mc -> Outline.pretend(0));
		world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 27 27");
		run(world, "setblock ~1 ~ ~2 minecraft:air");
		set("f.outline.wide", null);
		run(world, "setblock ~-1 ~ ~2 minecraft:cobblestone");
		world.getServer().runCommand("gamemode survival @p");
		c.waitTicks(5);
		c.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		c.waitTicks(60);
		c.takeScreenshot("outline-mining");
		c.waitTicks(70);
		c.takeScreenshot("outline-mining-later");
		c.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		c.runOnClient(mc -> Features.OUTLINE.set(false));
		c.waitTicks(6);
		c.takeScreenshot("outline-off");
		run(world, "setblock ~-1 ~ ~2 minecraft:air");
		world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");
		world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:netherite_sword");
	}

	/** Dark spots, things that lie on the ground, TNT, what is in a box, and little health. */
	private void more(TestSingleplayerContext world) {
		c.waitTicks(5); // it has just been moved
		c.runOnClient(mc -> {
			for (Feature f : Features.ALL) if (List.of("light", "tnt", "flat", "details", "lowhealth").contains(f.id)) f.set(true);
			mc.player.setXRot(24);
		});
		for (String cmd : new String[]{"setblock ~11 ~ ~7 minecraft:torch", "fill ~-7 ~2 ~3 ~-2 ~2 ~8 minecraft:oak_planks",
				"summon minecraft:item ~1.4 ~0.4 ~3 {Item:{id:\"minecraft:diamond\",count:5}}", "summon minecraft:item ~0.4 ~0.4 ~3.4 {Item:{id:\"minecraft:grass_block\",count:3}}",
				"summon minecraft:item ~-0.7 ~0.4 ~3 {Item:{id:\"minecraft:iron_pickaxe\",count:1}}", "summon minecraft:tnt ~2.5 ~ ~4 {fuse:70}"})
			world.getServer().runCommand("execute as @p at @s run " + cmd);
		c.waitTicks(24);
		shot("dark-items-tnt");
		world.getServer().runCommand("kill @e[type=minecraft:tnt]");
		c.waitTicks(5);
		world.getServer().runCommand("execute as @p at @s run damage @s 15 minecraft:out_of_world");
		c.waitTicks(14);
		shot("low-health");
		c.runOnClient(mc -> mc.player.setXRot(0));
		StringBuilder in = new StringBuilder();
		String[] what = {"diamond", "torch", "oak_log", "cooked_beef", "golden_apple", "ender_pearl", "iron_ingot", "bread", "stone", "cobblestone", "bow", "arrow"};
		for (int i = 0; i < what.length; i++) in.append(i == 0 ? "" : ",").append("{slot:").append(i * 2).append(",item:{id:\"minecraft:").append(what[i]).append("\",count:").append(i % 4 == 1 ? 16 : 1).append("}}");
		world.getServer().runCommand("item replace entity @p hotbar.1 with minecraft:purple_shulker_box[minecraft:container=[" + in + "]]");
		c.waitTicks(4);
		c.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
		c.waitTicks(4);
		c.getInput().setCursorPos((125 + 8 + 18 + 8) * 3, (37 + 142 + 8) * 3);
		c.waitTicks(4);
		shot("details-box");
		c.getInput().setCursorPos((125 + 8 + 8) * 3, (37 + 8 + 8) * 3); // the helmet has been used
		c.waitTicks(4);
		shot("details-tool");
		c.runOnClient(mc -> Config.set("look.glass", true));
		c.getInput().setCursorPos(900, 60);
		c.waitTicks(3);
		shot("glass-inventory");
		c.getInput().setCursorPos((125 + 8 + 18 + 8) * 3, (37 + 142 + 8) * 3);
		c.waitTicks(3);
		shot("glass-inventory-tip");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		world.getServer().runCommand("execute as @p at @s run setblock ~1 ~ ~2 minecraft:chest[facing=north]{Items:[{Slot:3b,id:\"minecraft:diamond\",count:12},{Slot:11b,id:\"minecraft:oak_log\",count:64},{Slot:24b,id:\"minecraft:apple\",count:5}]}");
		world.getServer().runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().get(0);
			p.openMenu(p.level().getBlockState(p.blockPosition().offset(1, 0, 2)).getMenuProvider(p.level(), p.blockPosition().offset(1, 0, 2)));
		});
		wait(mc -> mc.gui.screen() instanceof ContainerScreen);
		c.waitTicks(4);
		shot("glass-chest");
		c.runOnClient(mc -> {
			mc.player.closeContainer();
			Config.set("look.glass", null);
		});
		c.waitTicks(3);
		c.runOnClient(mc -> {
			mc.gui.setScreen(null);
			for (Feature f : Features.ALL) f.set(false);
		});
		world.getServer().runCommand("item replace entity @p hotbar.1 with minecraft:air");
		world.getServer().runCommand("effect give @p minecraft:instant_health 1 5");
		c.waitTicks(5);
	}

	/** Every kind of inventory in dark glass, and next to it as the game draws it. Things go from the hotbar into the slots like with a shift-click. */
	private void inventories(TestSingleplayerContext world) {
		String water = ",components:{\"minecraft:potion_contents\":{potion:\"minecraft:water\"}}}";
		String[][] all = { // name, block, and what is put into it
				{"crafting", "crafting_table"},
				{"furnace", "furnace[lit=true]{Items:[{Slot:0b,id:\"minecraft:beef\",count:12},{Slot:1b,id:\"minecraft:coal\",count:5},{Slot:2b,id:\"minecraft:cooked_beef\",count:3}],lit_time_remaining:900s,lit_total_time:1600s,cooking_time_spent:120s,cooking_total_time:200s}"},
				{"brewing", "brewing_stand{Items:[{Slot:0b,id:\"minecraft:potion\",count:1" + water + ",{Slot:1b,id:\"minecraft:potion\",count:1" + water + ",{Slot:3b,id:\"minecraft:nether_wart\",count:4},{Slot:4b,id:\"minecraft:blaze_powder\",count:2}],BrewTime:200s,Fuel:12b}"},
				{"anvil", "anvil", "diamond_sword[damage=900]", "diamond 2"},
				{"smithing", "smithing_table", "netherite_upgrade_smithing_template", "diamond_chestplate", "netherite_ingot"},
				{"grindstone", "grindstone", "iron_axe[enchantments={\"minecraft:efficiency\":3}]"},
				{"grindstone-wrong", "grindstone", "iron_axe", "iron_hoe"},
				{"cartography", "cartography_table", "filled_map[map_id=0]", "paper 3"},
				{"loom", "loom", "white_banner", "blue_dye 4"},
				{"stonecutter", "stonecutter", "stone 20"},
				{"enchanting", "enchanting_table", "golden_sword", "lapis_lazuli 12"},
				{"beacon", "beacon", "iron_ingot"},
				{"crafter", "crafter{disabled_slots:[I;2,6],Items:[{Slot:0b,id:\"minecraft:oak_log\",count:5}]}"},
				{"dispenser", "dispenser{Items:[{Slot:4b,id:\"minecraft:arrow\",count:32}]}"},
				{"hopper", "hopper"},
				{"shulker", "purple_shulker_box"},
				{"heading", "chest{CustomName:[{text:\"Black, \",color:\"black\"},{text:\"dark blue \",color:\"dark_blue\"},{text:\"and red\",color:\"red\"}]}"},
		};
		run(world, "clear @p");
		run(world, "xp set @p 30 levels");
		run(world, "fill ~ ~-1 ~1 ~2 ~-1 ~3 minecraft:iron_block"); // what a beacon stands on
		c.getInput().setCursorPos(900, 60);
		for (String[] a : all) {
			for (int i = 2; i < a.length; i++) run(world, "item replace entity @p hotbar." + i + " with minecraft:" + a[i]);
			run(world, "setblock ~1 ~ ~2 minecraft:air");
			run(world, "setblock ~1 ~ ~2 minecraft:" + a[1]);
			c.waitTicks(a[0].equals("beacon") ? 170 : 2);
			world.getServer().runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().get(0);
				p.openMenu(p.level().getBlockState(p.blockPosition().offset(1, 0, 2)).getMenuProvider(p.level(), p.blockPosition().offset(1, 0, 2)));
				for (int i = 2; i < a.length; i++) p.containerMenu.quickMoveStack(p, p.containerMenu.slots.size() - 9 + i);
				if (a[0].equals("loom") || a[0].equals("stonecutter")) p.containerMenu.clickMenuButton(p, 2);
				p.containerMenu.broadcastChanges();
			});
			both(a[0]);
			run(world, "clear @p");
		}
		run(world, "setblock ~1 ~ ~2 minecraft:air");
		run(world, "fill ~ ~-1 ~1 ~2 ~-1 ~3 minecraft:grass_block");

		String offer = "{buy:{id:\"minecraft:%s\",count:%d},sell:{id:\"minecraft:%s\",count:%d},maxUses:16,uses:%d,rewardExp:1b,xp:2,priceMultiplier:0.05f}";
		run(world, "item replace entity @p hotbar.2 with minecraft:wheat 40");
		run(world, "summon minecraft:villager ~1 ~ ~2 {NoAI:1b,Silent:1b,VillagerData:{profession:\"minecraft:farmer\",level:2,type:\"minecraft:plains\"},Xp:40,Offers:{Recipes:[" + String.format(offer, "wheat", 20, "emerald", 1, 0) + ","
				+ String.format(offer, "emerald", 1, "bread", 6, 3) + "," + String.format(offer, "emerald", 3, "golden_carrot", 3, 16) + "]}}");
		c.waitTicks(3);
		world.getServer().runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().get(0);
			for (Villager v : p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(8))) p.interactOn(v, InteractionHand.MAIN_HAND, Vec3.ZERO);
			if (p.containerMenu instanceof MerchantMenu m) {
				m.setSelectionHint(0);
				m.tryMoveItems(0);
				m.broadcastChanges();
			}
		});
		both("villager");
		run(world, "kill @e[type=minecraft:villager]");
		run(world, "summon minecraft:donkey ~1 ~ ~2 {Tame:1b,ChestedHorse:1b,NoAI:1b,Silent:1b,Items:[{Slot:0b,id:\"minecraft:wheat\",count:9}],equipment:{saddle:{id:\"minecraft:saddle\",count:1}}}");
		c.waitTicks(3);
		world.getServer().runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().get(0);
			for (AbstractHorse h : p.level().getEntitiesOfClass(AbstractHorse.class, p.getBoundingBox().inflate(8))) h.openCustomInventoryScreen(p);
		});
		both("donkey");
		run(world, "kill @e[type=minecraft:donkey]");

		run(world, "recipe give @p *");
		run(world, "effect give @p minecraft:speed 90 1");
		run(world, "effect give @p minecraft:night_vision 90 0");
		run(world, "item replace entity @p hotbar.2 with minecraft:oak_log 20");
		run(world, "item replace entity @p hotbar.3 with minecraft:bundle[minecraft:bundle_contents=[{id:\"minecraft:diamond\",count:3},{id:\"minecraft:apple\",count:9},{id:\"minecraft:arrow\",count:20}]]");
		c.waitTicks(3);
		c.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
		c.waitTicks(3);
		c.getInput().setCursorPos((125 + 8 + 18 * 3 + 8) * 3, (37 + 142 + 8) * 3);
		c.waitTicks(3);
		picture("bundle");
		c.getInput().setCursorPos((125 + 104 + 10) * 3, (120 - 22 + 9) * 3);
		c.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		c.waitTicks(3);
		c.getInput().setCursorPos(1100, 60);
		picture("book");
		c.getInput().setCursorPos((125 + 77 + 104 + 10) * 3, (120 - 22 + 9) * 3);
		c.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		c.waitTicks(3);
		run(world, "effect clear @p");
		run(world, "gamemode creative @p");
		c.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
		c.waitTicks(3);
		c.getInput().setCursorPos(900, 60);
		picture("creative");
		c.getInput().setCursorPos((116 + 195 - 13) * 3, (52 - 14) * 3);
		c.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		c.waitTicks(3);
		picture("creative-search");
		c.getInput().setCursorPos((116 + 195 - 13) * 3, (52 + 136 + 14) * 3);
		c.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		c.waitTicks(3);
		picture("creative-yours");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		run(world, "gamemode survival @p");
		String[] bar = {"diamond_pickaxe[damage=700]", "oak_log 34", "torch 64", "cooked_beef 12", "water_bucket", "bow", "arrow 40"};
		for (int i = 0; i < bar.length; i++) run(world, "item replace entity @p hotbar." + i + " with minecraft:" + bar[i]);
		run(world, "item replace entity @p weapon.offhand with minecraft:shield");
		run(world, "xp add @p 60 points");
		run(world, "effect give @p minecraft:speed 90 1");
		c.waitTicks(14);
		picture("hotbar");
		run(world, "advancement grant @p until minecraft:story/mine_diamond");
		run(world, "advancement grant @p only minecraft:nether/root");
		run(world, "advancement grant @p only minecraft:adventure/root");
		run(world, "advancement grant @p only minecraft:husbandry/root");
		c.waitTicks(4);
		c.getInput().pressKey(o -> o.keyAdvancements);
		c.waitTicks(4);
		picture("advancements");
		c.getInput().setCursorPos(640, 380);
		c.waitTicks(4);
		picture("advancements-hint");
		c.runOnClient(mc -> mc.gui.setScreen(null));
		run(world, "effect clear @p");
		run(world, "clear @p");
		c.waitTicks(3);
	}

	/** At the player. */
	private void run(TestSingleplayerContext world, String cmd) { world.getServer().runCommand("execute as @p at @s run " + cmd); }

	private void both(String name) {
		wait(mc -> mc.gui.screen() instanceof AbstractContainerScreen<?>);
		c.waitTicks(3);
		picture(name);
		c.runOnClient(mc -> mc.player.closeContainer());
		c.waitTicks(2);
	}

	private void picture(String name) {
		if (System.getenv("LOOK") != null) c.takeScreenshot("theirs-" + name); // for comparing, not in every run
		c.runOnClient(mc -> Config.set("look.glass", true));
		c.waitTicks(2);
		c.takeScreenshot("glass-" + name);
		c.runOnClient(mc -> Config.set("look.glass", null));
	}

	private volatile byte[] lastSkin;
	private PlayerSkin friend;

	/** The world list with a few copies of the world that was just played. */
	private void worlds() {
		c.runOnClient(mc -> {
			try {
				LevelStorageSource source = mc.getLevelSource();
				Path first;
				try (Stream<Path> all = Files.list(source.getBaseDir())) {
					first = all.filter(p -> Files.exists(p.resolve("level.dat"))).findFirst().orElseThrow();
				}
				for (String name : List.of("Lakeside", "Castle build", "Skyblock with friends", "Redstone lab", "A very long name for a small world")) {
					Path to = source.getBaseDir().resolve(name);
					try (Stream<Path> files = Files.walk(first)) {
						for (Path f : files.toList()) {
							Path at = to.resolve(first.relativize(f).toString());
							if (Files.isDirectory(f)) Files.createDirectories(at);
							else if (!f.endsWith("session.lock")) Files.copy(f, at);
						}
					}
					Files.deleteIfExists(to.resolve("icon.png"));
					try (InputStream icon = ScreensTest.class.getResourceAsStream("/worlds/" + name.split(" ")[0].toLowerCase(Locale.ROOT) + ".png")) {
						if (icon != null) Files.copy(icon, to.resolve("icon.png"));
					}
					try (LevelStorageSource.LevelStorageAccess at = source.createAccess(name)) {
						at.renameLevel(name);
					}
				}
			} catch (IOException e) {
				throw new AssertionError("No worlds to list", e);
			}
		});
		c.getInput().setCursorPos(500, 250);
		open("world-list", SelectWorldScreen::new);
		c.waitTicks(20);
		shot("world-list");
		press("full");
		shot("world-list-full");
		open("world-list", SelectWorldScreen::new);
		c.waitTicks(20);
		c.getInput().setCursorPos(900, 210); // the small buttons are only there under the mouse
		c.waitTicks(6);
		press("del1");
		shot("world-delete");
		press("delete");
		c.waitTicks(20);
		shot("world-deleted");
		c.getInput().setCursorPos(400, 210);
		c.waitTicks(6);
		press("edit0");
		shot("world-edit");
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (System.getProperty("oxygen.test") != null) return; // the modded world test has this run
		c = context;
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (more && screen instanceof PauseScreen) for (String s : List.of("Mods", "Voice chat", "Server rules"))
				Screens.getWidgets(screen).add(Button.builder(Component.literal(s), b -> { }).build());
		});
		skin();
		c.getInput().resizeWindow(1280, 720);
		c.runOnClient(mc -> mc.options.guiScale().set(3));
		c.runOnClient(mc -> mc.getWindow().setGuiScale(3));
		String only = System.getenv("ONLY");
		if (only != null && !only.isBlank()) { // "[only outlines]": one part of it, for working on that
			try (TestSingleplayerContext world = c.worldBuilder().create()) {
				world.getConnection().waitForChunksRender();
				c.waitTicks(20);
				if (packs().length > 0) shaders(packs()[0]);
				for (String part : only.trim().split(" +")) switch (part) {
					case "shining" -> shining(world);
					case "outlines" -> outlines(world);
					case "lenses" -> lenses(world);
					case "bags" -> bags(world);
					case "together" -> together(world);
					case "friends" -> friends(world);
					case "best" -> best(world);
					case "photos" -> photos(world);
					case "helpers" -> helpers(world);
					default -> throw new AssertionError("There is no part called " + part);
				}
			}
			return;
		}
		c.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
		shot("title-new"); // nothing played, no servers yet
		servers();
		set("last.server.ip", "localhost:26"); // as if a server had been the last thing
		set("last.server.name", "Building club");
		set("last.server.when", System.currentTimeMillis() + 60_000);
		c.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
		String[] extras = {"", "glasswings", "halo", "emberwings", "orbit"};
		float[] hours = {6.4f, 23, 18.6f, 12, 17.2f};
		int[][] mouse = {{392, 221}, {190, 221}, {900, 480}, {260, 528}, {840, 610}}; // on a tile, on another, on Continue, on Client, on a server
		for (int i = 0; i < hours.length; i++) {
			float h = hours[i];
			c.runOnClient(mc -> Sky.pretendHour(h));
			set("wear.extra", extras[i]);
			c.getInput().setCursorPos(mouse[i][0], mouse[i][1]);
			shot("title-" + (int) h);
		}
		set("wear.extra", "");
		c.getInput().setCursorPos(700, 20);
		c.runOnClient(mc -> Sky.pretendParty(true));
		c.runOnClient(mc -> NewYear.pretend(LocalDateTime.of(2026, 12, 31, 16, 38, 55)));
		set("wear.hat", "party");
		set("wear.pet", "pip");
		open("title-party", t -> t);
		c.waitTicks(25);
		shot("title-party-2");
		c.runOnClient(mc -> Sky.pretendParty(false));
		c.runOnClient(mc -> NewYear.pretend(LocalDateTime.of(2026, 7, 1, 12, 0)));
		set("wear.hat", "");
		set("wear.pet", "");
		c.runOnClient(mc -> Sky.pretendHour(6.4f));
		// a server that isn't there: try again, or keep trying
		c.runOnClient(mc -> LastPlayed.join(mc, mc.gui.screen(), new ServerData("Friends", "localhost:1", ServerData.Type.OTHER)));
		wait(mc -> mc.gui.screen() instanceof DisconnectedScreen);
		c.waitTicks(3);
		shot("off-server");
		c.clickScreenButton("Keep trying");
		c.waitTicks(3);
		shot("off-server-keep");
		Screen first = c.computeOnClient(mc -> mc.gui.screen());
		wait(mc -> mc.gui.screen() != first && mc.gui.screen() instanceof DisconnectedScreen); // it has tried once more
		c.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
		c.waitTicks(3);
		open("menu-features", t -> new ClientMenu(t, ClientMenu.Page.FEATURES));
		press("o:coords");
		shot("feature-settings");
		open("menu-features-2", t -> new ClientMenu(t, ClientMenu.Page.FEATURES));
		press("g:sets");
		c.waitTicks(3);
		shot("menu-sets");
		open("menu-crosshair-off", t -> new ClientMenu(t, ClientMenu.Page.CROSSHAIR));
		set("cross.on", true);
		open("menu-crosshair", t -> new ClientMenu(t, ClientMenu.Page.CROSSHAIR));
		set("wear.cape", "aurora");
		open("menu-cosmetics", t -> new ClientMenu(t, ClientMenu.Page.COSMETICS));
		press("w:HATS");
		c.waitTicks(3); // a page has to be there before something on it can be pressed
		press("hatcrown");
		shot("menu-hats");
		press("w:PETS");
		c.waitTicks(3);
		press("petglub");
		shot("menu-pets");
		press("w:WINGS");
		shot("menu-wings");
		press("w:TRAILS");
		shot("menu-trails");
		skins();
		press("w:CAPES");
		set("wear.hat", "");
		set("wear.pet", "");
		open("menu-look", t -> new ClientMenu(t, ClientMenu.Page.LOOK));
		c.getInput().setCursorPos(880, 200);
		open("servers", ServersScreen::new);
		press("add");
		shot("add-server");
		open("worlds", PacksScreen::new);
		open("mods", t -> new ModPickerScreen(new PacksScreen(t), null));
		c.waitTicks(100);
		shot("mods-loaded");
		open("restart", t -> new RestartScreen(t, null));
		open("worlds-none", SelectWorldScreen::new);
		press("first");
		c.waitTicks(40);
		shot("create-world");
		open("options", t -> new OptionsScreen(t, Minecraft.getInstance().options));
		System.out.println("OXYGEN test: video " + c.tryClickScreenButton("options.video"));
		shot("options-video");
		c.getInput().pressKey(InputConstants.KEY_ESCAPE);
		System.out.println("OXYGEN test: controls " + c.tryClickScreenButton("options.controls"));
		shot("options-controls");

		set("wear.cape", "");
		try (TestSingleplayerContext world = c.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("item replace entity @p armor.head with diamond_helmet[damage=120]");
			world.getServer().runCommand("item replace entity @p armor.legs with iron_leggings[damage=190]");
			world.getServer().runCommand("give @p diamond_sword");
			shot("game-clean");
			c.runOnClient(mc -> { for (Feature f : Features.ALL) f.set(true); });
			set("f.zoom.smooth", false);
			c.getInput().pressKey(InputConstants.KEY_B);
			c.waitTicks(240); // the game's own pop-ups are gone by then
			world.getServer().runCommand("effect give @p speed 90 1");
			world.getServer().runCommand("effect give @p fire_resistance 9");
			world.getServer().runCommand("say Hello from the test");
			c.getInput().holdKey(InputConstants.KEY_W);
			shot("game-everything");
			c.getInput().releaseKey(InputConstants.KEY_W);
			float wide = c.computeOnClient(mc -> mc.gameRenderer.mainCamera().getFov());
			c.getInput().holdKey(InputConstants.KEY_C);
			shot("game-zoom");
			float close = c.computeOnClient(mc -> mc.gameRenderer.mainCamera().getFov());
			c.getInput().scroll(3);
			c.waitTicks(4);
			float closer = c.computeOnClient(mc -> mc.gameRenderer.mainCamera().getFov());
			c.getInput().releaseKey(InputConstants.KEY_C);
			System.out.println("OXYGEN zoom: " + wide + " -> " + close + " -> " + closer);
			if (!(close < wide / 3 && closer < close * 0.8f)) throw new AssertionError("Zoom does not zoom");
			c.runOnClient(mc -> mc.gui.setScreen(new HudEditor(null)));
			shot("hud-editor");
			c.getInput().pressKey(InputConstants.KEY_ESCAPE);
			c.getInput().pressKey(InputConstants.KEY_RSHIFT);
			shot("menu-in-game");
			c.runOnClient(mc -> mc.gui.setScreen(new ClientMenu(null, ClientMenu.Page.LOOK)));
			shot("look-in-game");
			String before = c.computeOnClient(mc -> video(mc));
			press("q:fast");
			c.waitTicks(20);
			c.runOnClient(mc -> { if (!Quality.on(step("fast")) || mc.options.renderDistance().get() != 8) throw new AssertionError("Fast does not set the video settings: " + video(mc)); });
			shot("look-fast");
			press("q:pretty");
			c.waitTicks(3);
			c.runOnClient(mc -> { if (!Quality.on(step("pretty"))) throw new AssertionError("Beautiful does not set the video settings: " + video(mc)); });
			press("q:mine");
			c.waitTicks(20);
			c.runOnClient(mc -> { if (!video(mc).equals(before)) throw new AssertionError("The video settings did not come back: " + before + " -> " + video(mc)); });
			c.runOnClient(mc -> mc.gui.setScreen(new ClientMenu(null, ClientMenu.Page.FEATURES)));
			c.waitTicks(3);
			press("set:fight");
			c.runOnClient(mc -> { if (!Features.ZOOM.on() || Features.ALL.stream().filter(Feature::on).noneMatch(f -> f.id.equals("cps"))) throw new AssertionError("A set switches the wrong things"); });
			shot("menu-sets-fight");
			press("g:new");
			shot("menu-new");
			press("g:all");
			c.runOnClient(mc -> mc.gui.setScreen(null));
			c.getInput().holdKey(InputConstants.KEY_W);
			shot("game-fight");
			c.getInput().releaseKey(InputConstants.KEY_W);
			c.runOnClient(mc -> Sets.use(Sets.all().stream().filter(k -> k.id().equals("explore")).findFirst().orElseThrow()));
			shot("game-explore");
			c.runOnClient(mc -> Sets.use(Sets.all().get(0)));
			c.runOnClient(mc -> { if (Features.ALL.stream().filter(Feature::on).count() != Features.ALL.size()) throw new AssertionError("What was on before did not come back"); });
			c.runOnClient(mc -> { for (Feature f : Features.ALL) f.set(false); });
			set("sets.mine", null);
			world.getServer().runCommand("time set midnight");
			world.getServer().runCommand("setblock 0 -60 12 minecraft:gold_block");
			shot("night-plain");
			c.runOnClient(mc -> Features.BRIGHT.set(true));
			shot("night-bright");
			c.runOnClient(mc -> Features.BRIGHT.set(false));
			c.runOnClient(mc -> Features.TIME.set(true)); // it stays midnight on the server
			shot("night-as-noon");
			c.runOnClient(mc -> Features.TIME.set(false));
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("scoreboard objectives add test dummy \"A list\"");
			world.getServer().runCommand("scoreboard players set Maple test 7");
			world.getServer().runCommand("scoreboard players set Juno test 3");
			world.getServer().runCommand("scoreboard objectives setdisplay sidebar test");
			world.getServer().runCommand("execute as @p at @s run setblock ~ ~ ~2 minecraft:stone");
			world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 48");
			c.runOnClient(mc -> mc.gui.setScreen(null));
			c.waitTicks(10);
			shot("outline-plain");
			c.runOnClient(mc -> Features.OUTLINE.set(true));
			c.runOnClient(mc -> Features.NO_BOARD.set(true));
			shot("outline-wide");
			c.runOnClient(mc -> Features.OUTLINE.set(false));
			c.runOnClient(mc -> Features.NO_BOARD.set(false));

			world.getServer().runCommand("execute as @p at @s run setblock ~ ~ ~2 minecraft:air");
			// a friend with OXYGEN on the same server
			c.runOnClient(mc -> {
				Features.BADGE.set(true);
				AbstractClientPlayer robin = new RemotePlayer(mc.level, new GameProfile(UUID.fromString("7a51c2a5-0000-4000-8000-000000000001"), "Robin")) {
					@Override
					public PlayerSkin getSkin() { return friend; }
				};
				Vec3 to = mc.player.position().add(Vec3.directionFromRotation(0, mc.player.getYRot()).scale(3.2));
				robin.setId(47_110);
				robin.snapTo(to.x, mc.player.getY(), to.z, mc.player.getYRot() + 150, 0);
				robin.yBodyRot = robin.yBodyRotO = robin.yHeadRot = robin.yHeadRotO = robin.getYRot();
				mc.level.addEntity(robin);
				mc.player.setXRot(8);
			});
			c.waitTicks(20);
			shot("friend");
			c.runOnClient(mc -> Features.BADGE.set(false));
			c.runOnClient(mc -> mc.level.removeEntity(47_110, Entity.RemovalReason.DISCARDED));

			// dances: the wheel while the key is held, and what you see then
			c.getInput().holdKey(InputConstants.KEY_X);
			c.waitTicks(4);
			c.getInput().setCursorPos(900, 160);
			c.waitTicks(3);
			shot("wheel");
			c.getInput().scroll(0, -1);
			c.waitTicks(3);
			shot("wheel-2");
			c.getInput().scroll(0, 1);
			c.waitTicks(2);
			try {
				Thread.sleep(300);
			} catch (InterruptedException e) {
				throw new AssertionError(e);
			}
			c.getInput().releaseKey(InputConstants.KEY_X);
			c.waitTicks(3);
			c.runOnClient(mc -> { if (mc.gui.screen() != null || Dance.now() == null) throw new AssertionError("No dance after the wheel: " + mc.gui.screen() + ", " + Dance.now()); });
			c.runOnClient(mc -> Dance.play(mc, Dance.find("cheer")));
			c.waitTicks(9);
			shot("dance-cheer");
			for (String d : List.of("robot", "sit", "floor", "stars", "pushups")) {
				c.runOnClient(mc -> Dance.play(mc, Dance.find(d)));
				c.waitTicks(14);
				shot("dance-" + d);
			}
			c.getInput().holdKeyFor(InputConstants.KEY_W, 3);
			c.waitTicks(10);
			c.runOnClient(mc -> { if (Dance.now() != null || mc.options.getCameraType() != CameraType.FIRST_PERSON) throw new AssertionError("Still dancing"); });

			// midnight on New Year's Eve
			c.runOnClient(mc -> {
				mc.player.setXRot(-28);
				NewYear.pretend(LocalDateTime.of(2026, 12, 31, 23, 59, 54));
			});
			c.getInput().pressKey(InputConstants.KEY_ESCAPE);
			c.waitTicks(4);
			shot("eve-pause");
			c.runOnClient(mc -> mc.gui.setScreen(null));
			for (double at : new double[]{3.6, -2, -7}) {
				wait(mc -> NewYear.left() < at);
				shot("eve" + at);
			}
			c.runOnClient(mc -> {
				mc.player.setXRot(0);
				NewYear.pretend(LocalDateTime.of(2026, 7, 1, 12, 0));
			});

			// everything of ours, and everything that the game itself draws at the edges
			for (String who : new String[]{"Robin", "Ash", "Wren", "Moss", "Pip", "Somebody_with_a_long_name"}) world.getServer().runCommand("scoreboard players set " + who + " test " + who.length());
			world.getServer().runCommand("bossbar add test:one \"The first boss\"");
			world.getServer().runCommand("bossbar set test:one players @a");
			for (String e : new String[]{"speed", "haste", "slowness"}) world.getServer().runCommand("effect give @p " + e + " 60 0");
			c.runOnClient(mc -> { for (HudFeature f : Features.HUD) f.set(f != Features.POTIONS); });
			for (int[] s : new int[][]{{1920, 1080, 4}, {1280, 720, 3}, {1280, 720, 2}}) {
				size(s);
				shot("crowded-" + s[0] + "-" + s[2]);
			}
			size(new int[]{1280, 720, 3});
			world.getServer().runCommand("bossbar remove test:one");
			c.runOnClient(mc -> { for (HudFeature f : Features.HUD) f.set(false); });
			world.getServer().runCommand("scoreboard objectives setdisplay list test");
			c.runOnClient(mc -> Features.PINGS.set(true));
			c.getInput().holdKey(InputConstants.KEY_TAB);
			c.waitTicks(4);
			shot("pings");
			c.getInput().releaseKey(InputConstants.KEY_TAB);
			c.runOnClient(mc -> Features.PINGS.set(false));
			world.getServer().runCommand("scoreboard objectives remove test");
			world.getServer().runCommand("execute as @p at @s run setblock ~ ~ ~2 minecraft:air");
			world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");
			world.getServer().runCommand("effect clear @p");
			more(world);
			inventories(world);
			photos(world);
			helpers(world);
			outlines(world);
			lenses(world);
			bags(world);
			together(world);
			friends(world);
			world.getServer().runCommand("gamemode survival @p");
			world.getServer().runCommand("setblock ~ ~ ~ minecraft:fire");
			world.getServer().runCommand("execute as @p at @s run setblock ~ ~ ~ minecraft:lava");
			c.waitTicks(6);
			world.getServer().runCommand("execute as @p at @s run setblock ~ ~ ~ minecraft:air");
			c.waitTicks(3);
			c.takeScreenshot("fire-plain");
			c.runOnClient(mc -> Features.LOW_FIRE.set(true));
			c.waitTicks(3);
			c.takeScreenshot("fire-low");
			c.runOnClient(mc -> Features.LOW_FIRE.set(false));
			c.runOnClient(mc -> Features.WAYPOINTS.set(true));
			world.getServer().runCommand("kill @p");
			c.waitTicks(30);
			c.takeScreenshot("died");
			c.runOnClient(mc -> mc.player.respawn());
			c.waitTicks(30);
			c.runOnClient(mc -> mc.gui.setScreen(null));
			world.getServer().runCommand("execute as @p at @s run tp @s 0 -60 -30 0 0");
			c.waitTicks(20);
			shot("waypoint");
			c.runOnClient(mc -> Features.WAYPOINTS.set(false));

			world.getServer().runCommand("execute as @p at @s run setblock ~ ~ ~ minecraft:water"); // it was still on fire
			c.waitTicks(10);
			world.getServer().runCommand("execute as @p at @s run setblock ~ ~ ~ minecraft:air");
			world.getServer().runCommand("effect give @p instant_health 1 9 true");
			c.waitTicks(220);
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			for (String cape : new String[]{"lake", "koi", "galaxy", "fireworks", "rainbow", "checkers"}) {
				set("wear.cape", cape);
				c.waitTicks(3);
				c.takeScreenshot("cape-" + cape);
			}
			for (String[] wear : new String[][]{{"aurora", "orbit"}, {"tide", "halo"}, {"", "glasswings"}, {"", "butterfly"}, {"", "dragonwings"}, {"", "angelwings"}, {"", "icewings"}}) {
				set("wear.cape", wear[0]);
				set("wear.extra", wear[1]);
				shot("wear-" + wear[1]);
			}
			set("wear.cape", "");
			set("wear.extra", "");
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			for (String[] wear : new String[][]{{"crown", "pip"}, {"wizard", "glub"}, {"shades", "miso"}, {"propeller", "rusty"}, {"froghat", "cinder"}, {"viking", "orbi"}, {"cowboy", "jelly"}, {"chef", "flake"}, {"antlers", "bot"}}) {
				set("wear.hat", wear[0]);
				set("wear.pet", wear[1]);
				shot("wear-" + wear[0]);
			}
			c.runOnClient(mc -> mc.gui.hud.toggle());
			for (Aura.Thing a : Aura.ALL) {
				set("wear.aura", a.id());
				c.waitTicks(3);
				c.takeScreenshot("aura-" + a.id());
			}
			c.runOnClient(mc -> mc.gui.hud.toggle());
			world.getServer().runCommand("execute as @p at @s run fill ~1 ~ ~-1 ~1 ~ ~1 minecraft:stone_brick_slab");
			world.getServer().runCommand("execute as @p at @s run fill ~-1 ~-1 ~-1 ~-1 ~-1 ~1 minecraft:air");
			world.getServer().runCommand("execute as @p at @s run setblock ~ ~ ~-1 minecraft:oak_stairs");
			set("wear.aura", "runes");
			c.runOnClient(mc -> mc.player.setXRot(-38)); // seen from above
			c.waitTicks(8);
			shot("aura-steps");
			world.getServer().runCommand("time set midnight");
			c.waitTicks(4);
			shot("aura-night");
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("execute as @p at @s run fill ~-1 ~ ~-1 ~1 ~ ~1 minecraft:air");
			world.getServer().runCommand("execute as @p at @s run fill ~-1 ~-1 ~-1 ~-1 ~-1 ~1 minecraft:grass_block");
			c.runOnClient(mc -> mc.player.setXRot(0));
			set("wear.aura", "");
			c.waitTicks(8);
			c.runOnClient(mc -> Features.MY_NAME.set(true));
			shot("my-name");
			c.runOnClient(mc -> Features.MY_NAME.set(false));
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			set("wear.cape", "sunrise");
			c.runOnClient(mc -> mc.gui.setScreen(new ClientMenu(null, ClientMenu.Page.COSMETICS)));
			shot("wardrobe");
			Look wore = c.computeOnClient(mc -> Look.mine());
			click("surprise");
			shot("wardrobe-surprise");
			if (c.computeOnClient(mc -> Look.mine()).equals(wore)) throw new AssertionError("No surprise: " + wore);
			click("earlier");
			if (!c.computeOnClient(mc -> Look.mine()).equals(wore)) throw new AssertionError("It did not go back to " + wore);
			set("wear.trail", "o2");
			c.runOnClient(mc -> mc.gui.setScreen(null));
			c.getInput().holdKey(InputConstants.KEY_W);
			shot("wear-trail");
			c.getInput().releaseKey(InputConstants.KEY_W);
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			c.getInput().setCursorPos(700, 20);
			c.getInput().pressKey(InputConstants.KEY_ESCAPE);
			shot("pause");
			c.getInput().setCursorPos(500, 330);
			set("wear.hat", "crown");
			set("wear.pet", "pip");
			shot("pause-lit");
			c.getInput().pressKey(InputConstants.KEY_ESCAPE);
			c.waitTicks(4);
			c.runOnClient(mc -> { if (mc.gui.screen() != null) throw new AssertionError("Escape does not leave the pause menu but shows " + mc.gui.screen()); });
			for (int n : new int[]{4, 23}) { // on a server with friends, and on a large one
				c.runOnClient(mc -> {
					PauseMenu.pretend = new ServerData("Friends", "localhost:25", ServerData.Type.OTHER);
					List<PlayerInfo> on = new ArrayList<>();
					for (String s : List.of("Player0", "Birch", "Juno", "Maple")) on.add(new PlayerInfo(new GameProfile(new UUID(s.hashCode(), n), s), false));
					for (int i = 4; i < n; i++) on.add(new PlayerInfo(new GameProfile(new UUID(i * 77L, n), "Somebody_" + i), false));
					PauseMenu.pretendOn = on;
				});
				c.getInput().pressKey(InputConstants.KEY_ESCAPE);
				shot("pause-friends-" + n);
				c.getInput().pressKey(InputConstants.KEY_ESCAPE);
				c.waitTicks(3);
			}
			c.runOnClient(mc -> PauseMenu.pretend = null);
			more = true;
			for (int[] s : new int[][]{{1280, 720, 3}, {1920, 1080, 4}, {854, 480, 2}, {1024, 768, 3}}) {
				size(s);
				c.getInput().pressKey(InputConstants.KEY_ESCAPE);
				shot("pause-more-" + s[0]);
				c.getInput().pressKey(InputConstants.KEY_ESCAPE);
				c.waitTicks(3);
			}
			more = false;
			size(new int[]{1280, 720, 3});
			set("look.pause", false);
			c.getInput().pressKey(InputConstants.KEY_ESCAPE);
			shot("pause-plain");
			c.getInput().pressKey(InputConstants.KEY_ESCAPE);
			set("look.pause", true);
			set("wear.hat", "");
			set("wear.pet", "");
		}
		c.waitForScreen(TitleScreen.class);
		c.waitTicks(20);
		worlds();
		int n = 0;
		set("last.server.name", "Friend's server");
		set("last.server.when", System.currentTimeMillis() + 60_000);
		for (int[] s : new int[][]{{1920, 1080, 4}, {1920, 1080, 3}, {1920, 1080, 2}, {1280, 720, 3}, {1280, 720, 2}, {854, 480, 2}, {1720, 720, 3}, {1024, 768, 3}}) {
			float hour = new float[]{6.4f, 23, 18.6f, 12}[n++ % 4];
			c.runOnClient(mc -> Sky.pretendHour(hour));
			size(s);
			if (s[2] == 2) set("last.server.name", "The Building Club of Friends");
			shot("title-" + s[0] + "x" + s[1] + "-" + s[2]);
			open("menu-" + s[0] + "x" + s[1] + "-" + s[2], t -> new ClientMenu(t, ClientMenu.Page.COSMETICS));
			open("features-" + s[0] + "x" + s[1] + "-" + s[2], t -> new ClientMenu(t, ClientMenu.Page.FEATURES));
			open("world-list-" + s[0] + "x" + s[1] + "-" + s[2], WorldsScreen::new);
			c.waitTicks(20);
			shot("world-list-" + s[0] + "x" + s[1] + "-" + s[2]);
			c.runOnClient(mc -> mc.gui.setScreen(new TitleScreen()));
		}
	}
}
