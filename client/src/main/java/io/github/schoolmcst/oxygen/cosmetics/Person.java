package io.github.schoolmcst.oxygen.cosmetics;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Your own character with your own skin and everything you picked to wear, for menus. It needs no world. */
public final class Person {
	private Person() { }

	/** How {@link CosmeticLayer} knows it. No real player has this number. */
	static final int ID = -8_080;
	/** A player is this many blocks high. */
	public static final float TALL = 1.8f;
	private static final long START = System.nanoTime();
	private static Supplier<PlayerSkin> skin;

	private static PlayerSkin skin(Minecraft mc) {
		if (skin == null) {
			PlayerSkin first = DefaultPlayerSkin.get(mc.getUser().getProfileId());
			skin = () -> first;
			// asking for your skin can take a moment, so the menu doesn't wait for it
			CompletableFuture.supplyAsync(mc::getGameProfile, Util.ioPool())
					.thenAcceptAsync(you -> skin = mc.getSkinManager().createLookup(you, false), mc)
					.exceptionally(t -> null);
		}
		return skin.get();
	}

	/** Your face, with whatever your skin wears on its head. */
	public static void face(Ui ui, float cx, float cy, float size) {
		Oxygen.guard("Your face", () -> {
			Minecraft mc = Minecraft.getInstance();
			Identifier skin = skin(mc).body().texturePath();
			ui.squares(skin, cx, cy, size, 8, 8, 8, 64, 64, 0xFFFFFFFF);
			if (mc.options.isModelPartEnabled(PlayerModelPart.HAT)) ui.squares(skin, cx, cy, size, 40, 8, 8, 64, 64, 0xFFFFFFFF);
		});
	}

	/**
	 * Draws the character with its feet at x, y. All sizes are in the game's scaled pixels. With {@code turn} 0 it faces you;
	 * {@code lookX} and {@code lookY} go from -1 to 1 and say where it looks, left to right and up to down.
	 */
	public static void draw(GuiGraphicsExtractor g, float x, float y, float tall, float turn, float lookX, float lookY) {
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
			Cosmetics.wearCape(s);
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
			g.entity(s, block, at, new Quaternionf().rotateZ((float) Math.PI).rotateX(-0.07f), null, x0, y0, x1, y1);
		});
	}
}
