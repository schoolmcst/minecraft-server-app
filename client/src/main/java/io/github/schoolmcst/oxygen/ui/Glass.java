package io.github.schoolmcst.oxygen.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.BeaconScreen;
import net.minecraft.client.gui.screens.inventory.BlastFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.CartographyTableScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CrafterScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.HorseInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.inventory.NautilusInventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.gui.screens.inventory.SmithingScreen;
import net.minecraft.client.gui.screens.inventory.SmokerScreen;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Inventories, advancements, the hotbar and the messages at the corner in dark glass (tools/glass.py). The game draws them as always and only gets other pictures, so slots and buttons stay where they are.
 * Where a server or a resource pack brings a picture of its own for one, that one stays as it is.
 */
public final class Glass {
	private Glass() { }

	/** The kinds of inventory, and what the game calls the picture behind them. */
	private static final Map<Class<?>, String> KINDS = Map.ofEntries(Map.entry(InventoryScreen.class, "inventory"), Map.entry(ContainerScreen.class, "generic_54"),
			Map.entry(CraftingScreen.class, "crafting_table"), Map.entry(ShulkerBoxScreen.class, "shulker_box"), Map.entry(DispenserScreen.class, "dispenser"),
			Map.entry(HopperScreen.class, "hopper"), Map.entry(FurnaceScreen.class, "furnace"), Map.entry(BlastFurnaceScreen.class, "blast_furnace"), Map.entry(SmokerScreen.class, "smoker"),
			Map.entry(AnvilScreen.class, "anvil"), Map.entry(SmithingScreen.class, "smithing"), Map.entry(GrindstoneScreen.class, "grindstone"),
			Map.entry(CartographyTableScreen.class, "cartography_table"), Map.entry(LoomScreen.class, "loom"), Map.entry(StonecutterScreen.class, "stonecutter"),
			Map.entry(EnchantmentScreen.class, "enchanting_table"), Map.entry(BrewingStandScreen.class, "brewing_stand"), Map.entry(BeaconScreen.class, "beacon"),
			Map.entry(MerchantScreen.class, "villager"), Map.entry(HorseInventoryScreen.class, "horse"), Map.entry(NautilusInventoryScreen.class, "nautilus"),
			Map.entry(CrafterScreen.class, "crafter"), Map.entry(CreativeModeInventoryScreen.class, "creative_inventory/tab_items"), Map.entry(AdvancementsScreen.class, "advancements/window"));

	/** One drawing on the sheet with the parts, in the game's units. With a border, only its middle gets longer; an accent is white there and gets the color of the menus. */
	private record Piece(int x, int y, int w, int h, int border, boolean accent) { }

	private static final int FINE = 4; // pixels of the sheet in one unit
	private static final Identifier SHEET = Oxygen.id("textures/glass/parts.png");
	private static final Map<String, Piece[]> PARTS = new HashMap<>();
	private static int wide, high;

	private static final Map<Identifier, Identifier> BACKS = new HashMap<>(); // what to show for a picture of the game, as far as it was asked for
	private static final Map<String, Boolean> PLAIN = new HashMap<>(); // whether a part of the hotbar is the game's own
	private static Object looked; // the resources that this was found out from
	private static long checked;
	private static boolean inside, toasts, card;

	public static boolean on() { return Config.bool("look.glass", false); }

	/** Forgets what it found out about the game's pictures when there are other resource packs now. */
	private static void look() {
		if (PARTS.isEmpty()) read();
		long time = Util.getMillis();
		if (time - checked < 400) return;
		checked = time;
		Object now = Minecraft.getInstance().getResourceManager().listPacks().toList();
		if (now.equals(looked)) return;
		looked = now;
		BACKS.clear();
		PLAIN.clear();
	}

	/** From here to {@link #leave} this screen is being drawn. */
	public static void enter(Object screen) {
		String kind = on() ? KINDS.get(screen.getClass()) : null;
		if (kind == null) return;
		look();
		Identifier theirs = Identifier.withDefaultNamespace("textures/gui/" + (kind.startsWith("advancements/") ? "" : "container/") + kind + ".png");
		inside = !back(theirs).equals(theirs);
	}

	public static void leave() { inside = false; }

	public static boolean inside() { return inside; }

	/** The game starts or ends to draw its messages at the corner. */
	public static void toasts(boolean now) {
		toasts = now && on();
		card = false;
	}

	/** Whether what is written now stands on one of those messages, in glass. */
	public static boolean card() { return card; }

	/** The picture to show in place of this one. */
	public static Identifier swap(Identifier picture) {
		if (!inside) return picture;
		Identifier ours = back(picture);
		if (ours.equals(picture) && picture.getPath().contains("container/creative_inventory/")) inside = false; // a mod's tab with a picture of its own, and that is light
		return ours;
	}

	private static Identifier back(Identifier picture) { return BACKS.computeIfAbsent(picture, Glass::find); }

	/** Ours, if there is one and the game's own would be shown. */
	private static Identifier find(Identifier p) {
		String at = p.getPath();
		if (!p.getNamespace().equals("minecraft") || !at.startsWith("textures/gui/")) return p;
		Identifier ours = Oxygen.id("textures/glass/" + at.substring("textures/gui/".length()).replace("container/", ""));
		return Minecraft.getInstance().getResourceManager().getResource(ours).isPresent() && plain(p) ? ours : p;
	}

	private static boolean plain(Identifier p) { return Minecraft.getInstance().getResourceManager().getResource(p).map(r -> r.sourcePackId().equals("vanilla")).orElse(false); }

	// ---------------------------------------------------------------- what is drawn on top

	private static void read() {
		try (Reader in = new InputStreamReader(Glass.class.getResourceAsStream("/assets/oxygen/glass.json"), StandardCharsets.UTF_8)) {
			JsonObject all = JsonParser.parseReader(in).getAsJsonObject();
			wide = all.get("width").getAsInt();
			high = all.get("height").getAsInt();
			for (Map.Entry<String, JsonElement> e : all.getAsJsonObject("parts").entrySet()) {
				JsonArray layers = e.getValue().getAsJsonArray();
				Piece[] p = new Piece[layers.size()];
				for (int i = 0; i < p.length; i++) {
					JsonArray n = layers.get(i).getAsJsonArray();
					p[i] = new Piece(n.get(0).getAsInt(), n.get(1).getAsInt(), n.get(2).getAsInt(), n.get(3).getAsInt(), n.get(4).getAsInt(), n.get(5).getAsInt() == 1);
				}
				PARTS.put(e.getKey(), p);
			}
		} catch (Exception e) {
			Oxygen.LOG.warn("Could not read where the parts of the inventories are", e);
			PARTS.put("", new Piece[0]);
		}
	}

	private static Piece[] pieces(Identifier theirs) {
		String name = theirs.getPath();
		if (!theirs.getNamespace().equals("minecraft")) return null;
		if (name.startsWith("hud/") && on() || toasts && name.startsWith("toast/")) {
			look();
			if (!PARTS.containsKey(name)) return null;
			boolean ours = PLAIN.computeIfAbsent(name, n -> plain(Identifier.withDefaultNamespace("textures/gui/sprites/" + n + ".png")));
			if (toasts) card = ours; // the back of a message comes first, then what is written on it
			return ours ? PARTS.get(name) : null;
		}
		if (!inside) return null;
		return PARTS.get(name.startsWith("container/creative_inventory/tab_") ? name.substring(0, name.length() - 2) : name); // those are all the same here, wherever they stand
	}

	private static int tint(Piece p, int color) { return p.accent ? Skin.accent() & 0xFFFFFF | color & 0xFF000000 : color; }

	/** Draws our own part in place of one of the game's, and says whether there is one. */
	public static boolean part(GuiGraphicsExtractor g, GuiPipeline how, Identifier theirs, int x, int y, int w, int h, int color) {
		Piece[] all = pieces(theirs);
		if (all == null) return false;
		for (Piece p : all) {
			if (p.border == 0) {
				cut(g, how, x, y, w, h, p.x, p.y, p.w, p.h, tint(p, color));
				continue;
			}
			int b = Math.min(p.border, Math.min(w, h) / 2);
			int[] at = {0, b, w - b, w}, down = {0, b, h - b, h}, from = {0, b, p.w - b, p.w}, low = {0, b, p.h - b, p.h};
			for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++)
				cut(g, how, x + at[c], y + down[r], at[c + 1] - at[c], down[r + 1] - down[r], p.x + from[c], p.y + low[r], from[c + 1] - from[c], low[r + 1] - low[r], tint(p, color));
		}
		return true;
	}

	/** Only the piece at {@code u}, {@code v} of a picture that is {@code pw} by {@code ph} for the game, like a flame that burns down. */
	public static boolean piece(GuiGraphicsExtractor g, GuiPipeline how, Identifier theirs, int pw, int ph, int u, int v, int x, int y, int w, int h, int color) {
		Piece[] all = pieces(theirs);
		if (all == null) return false;
		for (Piece p : all) cut(g, how, x, y, w, h, p.x + (float) u * p.w / pw, p.y + (float) v * p.h / ph, (float) w * p.w / pw, (float) h * p.h / ph, tint(p, color));
		return true;
	}

	private static void cut(GuiGraphicsExtractor g, GuiPipeline how, int x, int y, int w, int h, float u, float v, float uw, float vh, int color) {
		if (w > 0 && h > 0) g.blit(how, SHEET, x, y, u * FINE, v * FINE, w, h, Math.round(uw * FINE), Math.round(vh * FINE), wide * FINE, high * FINE, color);
	}

	// ---------------------------------------------------------------- lettering

	private static final int DARK = 0x404040, WORDS = 0x685E4A, DIM_WORDS = 0x342F25, PURPLE = 0x500050;

	/** The game writes dark on light gray. */
	public static int ink(int color) {
		if (card) return (color & 0xFFFFFF) == 0 ? 0xFFE4E8F6 : (color & 0xFFFFFF) == PURPLE ? Skin.mix(Skin.accent(), 0xFFFFFFFF, 0.35f) : color;
		if (!inside) return color;
		return switch (color & 0xFFFFFF) {
			case DARK -> 0xFFE4E8F6;
			case WORDS -> 0xFFA9B4DC; // the signs on the enchanting table
			case DIM_WORDS -> 0xFF5B627E;
			default -> color;
		};
	}

	/** Headings that a server wrote in black or dark blue are made for light gray as well. */
	public static FormattedCharSequence readable(FormattedCharSequence s, int color) {
		if (!inside || (color & 0xFFFFFF) != DARK) return s;
		return out -> s.accept((i, style, letter) -> {
			TextColor c = style.getColor();
			int light = c == null ? 255 : ((c.getValue() >> 16 & 255) * 3 + (c.getValue() >> 8 & 255) * 6 + (c.getValue() & 255)) / 10;
			return out.accept(i, light < 100 ? style.withColor(TextColor.fromRgb(Skin.mix(0xFF000000 | c.getValue(), 0xFFFFFFFF, light < 20 ? .85f : .5f) & 0xFFFFFF)) : style, letter);
		});
	}
}
