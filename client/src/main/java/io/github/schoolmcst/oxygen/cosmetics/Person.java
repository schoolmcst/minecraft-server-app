package io.github.schoolmcst.oxygen.cosmetics;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.core.ClientAsset;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Your own character with your own skin and everything you picked to wear, for menus. It needs no world. */
public final class Person {
	private Person() { }

	/** No real player has this number. */
	private static final int ID = -8_080;
	/** A player is this many blocks high. */
	public static final float TALL = 1.8f;
	private static final long START = System.nanoTime();
	private static Supplier<PlayerSkin> skin;
	private static boolean kept;
	/** One to look at before you wear it. */
	public static Skins.Skin trying;

	private static PlayerSkin skin(Minecraft mc) { return trying != null ? Skins.on(trying, real(mc)) : Skins.yours(real(mc)); }

	/** What Minecraft's server says you wear. */
	static PlayerSkin real(Minecraft mc) {
		if (skin == null) {
			PlayerSkin first = DefaultPlayerSkin.get(mc.getUser().getProfileId());
			skin = () -> first;
			// asking for your skin can take a moment, so the menu doesn't wait for it
			CompletableFuture.supplyAsync(mc::getGameProfile, Util.ioPool())
					.thenAcceptAsync(you -> skin = mc.getSkinManager().createLookup(you, false), mc)
					.exceptionally(t -> null);
		}
		PlayerSkin now = skin.get();
		if (!kept && now.body() instanceof ClientAsset.DownloadedTexture t) {
			kept = true;
			Util.ioPool().execute(() -> keep(t.texturePath().getPath(), now.model() == PlayerModelType.SLIM));
		}
		return now;
	}

	/** Puts a copy of your skin where the launcher finds it, because you stand on the lake there too. It never leaves this computer. */
	public static void keep(String name, boolean slim) {
		try {
			Path from = file(name);
			if (from != null) keep(from, slim);
		} catch (Exception e) {
			Oxygen.LOG.debug("The launcher gets no skin", e);
		}
	}

	/** Where the game keeps a skin that it got, or null. */
	static Path file(String name) {
		List<String> args = List.of(FabricLoader.getInstance().getLaunchArguments(true));
		int at = args.indexOf("--assetsDir");
		if (at < 0 || at + 1 >= args.size()) return null;
		name = name.substring(name.lastIndexOf('/') + 1);
		Path f = Path.of(args.get(at + 1), "skins", name.length() > 2 ? name.substring(0, 2) : "xx", name);
		return Files.exists(f) ? f : null;
	}

	static void keep(Path skin, boolean slim) throws IOException {
		Path to = Config.home().resolve("oxygen");
		Files.createDirectories(to);
		Files.copy(skin, to.resolve(slim ? "you-slim.png" : "you.png"), StandardCopyOption.REPLACE_EXISTING);
		Files.deleteIfExists(to.resolve(slim ? "you.png" : "you-slim.png"));
	}

	/** The picture of the skin that you wear right now. */
	public static Identifier picture() { return Skins.yours(real(Minecraft.getInstance())).body().texturePath(); }

	public static boolean slim() { return Skins.yours(real(Minecraft.getInstance())).model() == PlayerModelType.SLIM; }

	/** Your face, with whatever your skin wears on its head. */
	public static void face(Ui ui, float cx, float cy, float size) {
		Oxygen.guard("Your face", () -> {
			Minecraft mc = Minecraft.getInstance();
			Identifier skin = skin(mc).body().texturePath();
			ui.picture(skin, cx - size / 2, cy - size / 2, size, size * 0.22f, 8, 8, 8, 64, 64);
			if (mc.options.isModelPartEnabled(PlayerModelPart.HAT)) ui.picture(skin, cx - size / 2, cy - size / 2, size, size * 0.22f, 40, 8, 8, 64, 64);
		});
	}

	/**
	 * Draws the character with its feet at x, y. All sizes are in the game's scaled pixels. With {@code turn} 0 it faces you;
	 * {@code lookX} and {@code lookY} go from -1 to 1 and say where it looks, left to right and up to down.
	 */
	public static void draw(GuiGraphicsExtractor g, float x, float y, float tall, float turn, float lookX, float lookY) { draw(g, x, y, tall, turn, lookX, lookY, null); }

	/** The same with a dance, or null. */
	public static void draw(GuiGraphicsExtractor g, float x, float y, float tall, float turn, float lookX, float lookY, Dance dance) { draw(g, x, y, tall, turn, lookX, lookY, dance, 0.07f); }

	/** {@code tilt} is how far it is seen from above. */
	public static void draw(GuiGraphicsExtractor g, float x, float y, float tall, float turn, float lookX, float lookY, Dance dance, float tilt) {
		Oxygen.guard("Your character", () -> {
			Minecraft mc = Minecraft.getInstance();
			float t = (System.nanoTime() - START) / 5e7f; // ticks
			AvatarRenderState s = new AvatarRenderState();
			s.entityType = EntityTypes.PLAYER;
			s.id = ID;
			s.skin = skin(mc);
			s.showHat = mc.options.isModelPartEnabled(PlayerModelPart.HAT);
			s.showJacket = mc.options.isModelPartEnabled(PlayerModelPart.JACKET);
			s.showLeftSleeve = mc.options.isModelPartEnabled(PlayerModelPart.LEFT_SLEEVE);
			s.showRightSleeve = mc.options.isModelPartEnabled(PlayerModelPart.RIGHT_SLEEVE);
			s.showLeftPants = mc.options.isModelPartEnabled(PlayerModelPart.LEFT_PANTS_LEG);
			s.showRightPants = mc.options.isModelPartEnabled(PlayerModelPart.RIGHT_PANTS_LEG);
			s.showCape = mc.options.isModelPartEnabled(PlayerModelPart.CAPE);
			Look look = dance == null ? Look.mine() : Look.mine().bare();
			s.setData(Look.KEY, look);
			Cosmetics.wearCape(s, look);
			if (dance != null) s.setData(Dance.KEY, dance.loop(t / 20));
			Depth.look(s, true);
			s.boundingBoxWidth = 0.6f;
			s.boundingBoxHeight = TALL;
			s.eyeHeight = 1.62f;
			s.speedValue = 1;
			s.ageInTicks = t;
			s.capeLean = 5 + 2.5f * (float) Math.sin(t * 0.06f); // a little wind
			s.capeLean2 = 2 * (float) Math.sin(t * 0.043f);
			s.bodyRot = 180 + turn - 6 * lookX;
			s.yRot = -21 * lookX;
			s.xRot = 16 * lookY;
			float block = tall / TALL, middle = y - tall / 2;
			// Room for wings at the sides and a halo on top. The box always keeps its size and only moves in whole steps,
			// because the game makes a new texture whenever it changes; what is missing is made up for inside of it.
			int wide = (int) Math.ceil(1.3f * block) + 1, up = (int) Math.ceil(1.35f * block) + 1, down = (int) Math.ceil(1.15f * block) + 1;
			int cx = Math.round(x), cy = Math.round(middle);
			int x0 = cx - wide, x1 = cx + wide, y0 = cy - up, y1 = cy + down;
			Vector3f at = new Vector3f((x - (x0 + x1) / 2f) / block, TALL / 2 + (middle - (y0 + y1) / 2f) / block, 0);
			g.entity(s, block, at, new Quaternionf().rotateZ((float) Math.PI).rotateX(-tilt), null, x0, y0, x1, y1);
		});
	}
}
