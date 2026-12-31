package io.github.schoolmcst.oxygen.ui;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Inventories in dark glass (tools/glass.py). The game draws them as always and only gets another picture for the back, so slots and buttons stay
 * where they are. Where a server or a resource pack brings a picture of its own, that one stays.
 */
public final class Glass {
	private Glass() { }

	/** The kinds that there is a picture for. */
	private static final Map<Class<?>, String> KINDS = Map.of(InventoryScreen.class, "inventory", ContainerScreen.class, "generic_54", CraftingScreen.class, "crafting_table",
			ShulkerBoxScreen.class, "shulker_box", DispenserScreen.class, "dispenser", HopperScreen.class, "hopper");

	private static final Map<String, Boolean> PLAIN = new HashMap<>(); // whether the game's own picture would be shown
	private static Object looked; // the resources that this was found out from
	private static Identifier theirs, ours;

	public static boolean on() { return Config.bool("look.glass", false); }

	/** From here to {@link #leave} this screen is being drawn. */
	public static void enter(Object screen) {
		String kind = on() ? KINDS.get(screen.getClass()) : null;
		if (kind == null || !plain(kind)) return;
		theirs = Identifier.withDefaultNamespace("textures/gui/container/" + kind + ".png");
		ours = Oxygen.id("textures/glass/" + kind + ".png");
	}

	public static void leave() { theirs = ours = null; }

	public static boolean inside() { return ours != null; }

	public static Identifier swap(Identifier picture) { return ours != null && picture.equals(theirs) ? ours : picture; }

	/** The game writes dark gray on light gray. */
	public static int ink(int color) { return ours != null && (color & 0xFFFFFF) == 0x404040 ? 0xFFE4E8F6 : color; }

	private static boolean plain(String kind) {
		Minecraft mc = Minecraft.getInstance();
		Object now = mc.getResourceManager().listPacks().toList();
		if (!now.equals(looked)) {
			looked = now;
			PLAIN.clear();
		}
		return PLAIN.computeIfAbsent(kind, k -> mc.getResourceManager().getResource(Identifier.withDefaultNamespace("textures/gui/container/" + k + ".png")).map(r -> r.sourcePackId().equals("vanilla")).orElse(false));
	}
}
