package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.features.Feature.Group;
import io.github.schoolmcst.oxygen.menu.QuickScreen;
import io.github.schoolmcst.oxygen.menu.WaypointsScreen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The whole list. The order here is the order in the menu. */
public final class Features {
	private Features() { }

	public static final List<Feature> ALL = new ArrayList<>();
	public static final List<HudFeature> HUD = new ArrayList<>();
	public static HudFeature POTIONS;
	public static HudFeature STOPWATCH;
	public static HudFeature PICKED;
	public static Feature ZOOM, SPRINT, SNEAK, BRIGHT, LOW_FIRE, NO_RAIN, WAYPOINTS, OUTLINE, TIME, NO_BOARD, MY_NAME, CHAT_CLOCK, PINGS, TNT, DETAILS, LOW_HEALTH, FLAT, HAND, HIT_COLOR, STEADY, HINTS, QUICK, BADGE, FACES, MEAL, DEPTH, MOTION, COLORS, BAGS;

	/** What came with this version, for the chip "New" in the menu. */
	public static final Set<String> NEW = Set.of("depth", "motion", "colors", "meal", "picked", "bags", "outline");

	private static final long STARTED = System.currentTimeMillis();
	private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND};

	private static <T extends Feature> T add(T f) {
		ALL.add(f);
		if (f instanceof HudFeature h) HUD.add(h);
		return f;
	}

	private static String server(ServerData s) {
		if (s == null) return "Singleplayer";
		return s.name == null || s.name.isBlank() || s.name.equals(I18n.get("selectServer.defaultName")) ? s.ip : s.name;
	}

	private static String clock() {
		return LocalTime.now().format(DateTimeFormatter.ofPattern(Config.bool("f.clock.day24", false) ? "HH:mm" : "h:mm a", Locale.ENGLISH));
	}

	private static String span(long s) {
		return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
	}

	private static String facing(float yaw) {
		return new String[]{"South", "South-west", "West", "North-west", "North", "North-east", "East", "South-east"}[Math.floorMod(Math.round(yaw / 45f), 8)];
	}

	public static void init() {
		// ------------------------------------------------ on screen
		add(new HudFeature("fps", Sign.SCREEN, "FPS", "Frames per second", 0f, 0f, mc -> List.of(mc.getFps() + " FPS")));
		add(new HudFeature("ping", Sign.SIGNAL, "Ping", "Delay to the server", 0f, 0.085f, mc -> {
			if (mc.getConnection() == null || mc.player == null) return null;
			PlayerInfo i = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			return List.of((i == null ? 0 : i.getLatency()) + " ms");
		}));
		add(new HudFeature("coords", Sign.PIN, "Coordinates", "Where you are", 0f, 0.178f, mc -> {
			if (mc.player == null) return null;
			List<String> l = new ArrayList<>();
			l.add(String.format("%d  %d  %d", mc.player.blockPosition().getX(), mc.player.blockPosition().getY(), mc.player.blockPosition().getZ()));
			if (Config.bool("f.coords.facing", true)) l.add(facing(mc.player.getYRot()));
			return l;
		})).with(new Option.Flip("f.coords.facing", "Show the direction", true));
		add(new Keys());
		add(new HudFeature("cps", Sign.MOUSE, "CPS", "Clicks per second", 0f, 0.655f, mc -> List.of(Clicks.left() + " | " + Clicks.right() + " CPS")));
		add(new Worn());
		POTIONS = add(new Potions());
		add(new HudFeature("food", Sign.FOOD, "Saturation", "Hidden food value", 0f, 1f, mc -> {
			if (mc.player == null) return null;
			return List.of(String.format(Locale.ROOT, "Food %d  Sat %.1f", mc.player.getFoodData().getFoodLevel(), mc.player.getFoodData().getSaturationLevel()));
		}));
		add(new HudFeature("combo", Sign.BURST, "Combo", "Hits in a row", 0.5f, 0.6f, mc -> Combo.count() < 2 ? null : List.of(Combo.count() + " hits")));
		add(new HudFeature("held", Sign.CHEST, "Item count", "How many you have", 0f, 0.915f, mc -> {
			if (mc.player == null) return null;
			ItemStack held = mc.player.getInventory().getSelectedItem();
			if (held.isEmpty()) return null;
			int n = 0;
			for (ItemStack s : mc.player.getInventory().getNonEquipmentItems()) if (s.getItem() == held.getItem()) n += s.getCount();
			return List.of(n + " × " + held.getHoverName().getString());
		}));
		add(new HudFeature("clock", Sign.CLOCK, "Clock", "The real time", 1f, 0f, mc -> List.of(clock()))).with(new Option.Flip("f.clock.day24", "24-hour clock", false));
		add(new HudFeature("day", Sign.SUN, "Day counter", "Days in this world", 1f, 0.085f, mc -> mc.level == null ? null : List.of("Day " + (mc.level.getOverworldClockTime() / 24000 + 1))));
		add(new HudFeature("played", Sign.HOURGLASS, "Play timer", "Since you started", 1f, 0.17f, mc -> List.of(span((System.currentTimeMillis() - STARTED) / 1000))));
		add(new HudFeature("server", Sign.RACK, "Server name", "Where you play", 1f, 0.255f, mc -> List.of(server(mc.getCurrentServer()))));
		add(new Compass());
		add(new Speed());
		add(new HudFeature("reach", Sign.REACH, "Reach", "How far your last hit went", 0.5f, 0.67f, mc -> Combo.reach() == null ? null : List.of(String.format(Locale.ROOT, "%.2f blocks", Combo.reach()))));
		STOPWATCH = add(new Watch());
		add(new HudFeature("biome", Sign.MAP, "Biome", "What kind of place it is", 1f, 0.425f, mc -> {
			if (mc.player == null || mc.level == null) return null;
			return mc.level.getBiome(mc.player.blockPosition()).unwrapKey().map(k -> List.of(I18n.get(k.identifier().toLanguageKey("biome")))).orElse(null);
		}));
		add(new HudFeature("memory", Sign.CHIP, "Memory", "What the game uses", 1f, 0.34f, mc -> {
			Runtime r = Runtime.getRuntime();
			long used = (r.totalMemory() - r.freeMemory()) >> 20, max = r.maxMemory() >> 20;
			return List.of(used + " / " + max + " MB");
		}));

		add(new Seen());
		add(new Breaking());
		PICKED = add(new Picked());

		// ------------------------------------------------ playing
		ZOOM = add(new Feature("zoom", Sign.SEARCH, Group.PLAY, "Zoom", "Hold C to look closer").with(
				new Option.Slide("f.zoom.power", "Strength", 2, 12, 0.5, 4, v -> String.format(Locale.ROOT, "%.1f×", v)),
				new Option.Flip("f.zoom.smooth", "Glide in and out", true)));
		SPRINT = add(new Feature("sprint", Sign.BOOT, Group.PLAY, "Always sprint", "No key to hold") {
			@Override
			public void tick(Minecraft mc) {
				if (mc.player != null && mc.gui.screen() == null) mc.options.keySprint.setDown(true);
			}

			@Override
			protected void changed(boolean on) {
				if (!on) KeyMapping.setAll();
			}
		});
		SNEAK = add(new Feature("sneak", Sign.CROUCH, Group.PLAY, "Toggle sneak", "Tap instead of hold") {
			@Override
			protected void changed(boolean on) {
				Oxygen.mc().options.toggleCrouch().set(on);
				Oxygen.mc().options.save();
			}
		});
		WAYPOINTS = add(new Feature("waypoints", Sign.FLAG, Group.PLAY, "Waypoints", "Mark places with B").with(
				new Option.Flip("f.waypoints.death", "Mark where I die", true),
				new Option.Act("Saved places here", "Open", () -> Oxygen.mc().gui.setScreen(new WaypointsScreen(Oxygen.mc().gui.screen())))));

		CHAT_CLOCK = add(new Feature("chatclock", Sign.CHAT, Group.PLAY, "Chat times", "When somebody wrote it").with(new Option.Flip("f.clock.day24", "24-hour clock", false)));
		FACES = add(new Feature("faces", Sign.FRIENDS, Group.PLAY, "Faces in the chat", "Who wrote it, in front of every line"));
		QUICK = add(new Feature("quick", Sign.SHARE, Group.PLAY, "Quick messages", "Hold H and pick what to say").with(
				new Option.Act("What is on the wheel", "Change", () -> Oxygen.mc().gui.setScreen(new QuickScreen(Oxygen.mc().gui.screen())))));
		HINTS = add(new Feature("hints", Sign.COPY, Group.PLAY, "Scroll long hints", "When one is higher than the window"));
		PINGS = add(new Feature("pings", Sign.BARS, Group.PLAY, "Ping in numbers", "In the list of players"));
		TNT = add(new Feature("tnt", Sign.BOLT, Group.PLAY, "TNT timer", "Seconds until it goes off"));
		BAGS = add(new Feature("bags", Sign.GRID, Group.PLAY, "Inventory helper", "Sort, search and move things faster").with(
				new Option.Flip("f.bags.sort", "Sort button (or press the wheel)", true),
				new Option.Flip("f.bags.find", "Search (Ctrl + F)", true),
				new Option.Flip("f.bags.drag", "Shift + drag moves everything", true),
				new Option.Flip("f.bags.wheel", "The wheel moves one at a time", true)));
		MEAL = add(new Feature("meal", Sign.FOOD, Group.PLAY, "Food preview", "What a food gives you, before you eat it").with(
				new Option.Flip("f.meal.held", "What is in your hand", true),
				new Option.Flip("f.meal.spare", "Gold line for the hidden reserve", true),
				new Option.Flip("f.meal.hint", "In the hint of an item", true)));
		DETAILS = add(new Feature("details", Sign.BOOK, Group.PLAY, "Item details", "What a box holds, what a tool has left"));
		add(new Feature("light", Sign.SPARKLE, Group.PLAY, "Dark spots", "Where monsters can appear") {
			@Override
			public void tick(Minecraft mc) { Light.tick(mc); }
		});

		// ------------------------------------------------ view
		OUTLINE = add(new Feature("outline", Sign.OUTLINE, Group.VIEW, "Block outline", "The line around the block you look at").with( // the menu shows its style and colors above these
				new Option.Color("f.outline.color", "Which one", 0),
				new Option.Slide("f.outline.wide", "Thickness", 1, 8, 1, 3, v -> String.valueOf(Math.round(v))),
				new Option.Slide("f.outline.fill", "Fill", 0, 0.8, 0.05, 0.15, v -> Math.round(v * 100) + "%"),
				new Option.Flip("f.outline.glide", "Glide from block to block", true),
				new Option.Flip("f.outline.mine", "Show how far you are while mining", true),
				new Option.Flip("f.outline.whole", "Doors, beds and big chests as one", true),
				new Option.Flip("f.outline.breathe", "Breathe", false),
				new Option.Flip("f.outline.tool", "Red with the wrong tool", false)));
		DEPTH = add(new Feature("depth", Sign.DEPTH, Group.VIEW, "3D skins", "Hair, jackets and sleeves stand out").with(
				new Option.Slide("f.depth.much", "How far", 0.4, 1.6, 0.1, 1, v -> Math.round(v * 100) + "%"),
				new Option.Flip("f.depth.all", "On everybody, not only on you", true)));
		MOTION = add(new Feature("motion", Sign.MOTION, Group.VIEW, "Motion blur", "Fast moves look soft, like in a film").with(
				new Option.Slide("f.motion.much", "Strength", 1, 10, 1, 5, v -> String.valueOf(Math.round(v)))));
		COLORS = add(new Feature("colors", Sign.PALETTE, Group.VIEW, "Colors", "A look for the whole game").with(
				new Option.Pick("f.colors.look", "Look", Lens.names(), 1),
				new Option.Slide("f.colors.much", "How much of it", 0, 1, 0.05, 1, v -> Math.round(v * 100) + "%"),
				new Option.Slide("f.colors.light", "Light", 0.5, 1.5, 0.05, 1, v -> Math.round(v * 100) + "%"),
				new Option.Slide("f.colors.contrast", "Contrast", 0.5, 1.5, 0.05, 1, v -> Math.round(v * 100) + "%"),
				new Option.Slide("f.colors.colors", "Strong colors", 0, 2, 0.05, 1, v -> Math.round(v * 100) + "%"),
				new Option.Slide("f.colors.warm", "Cold or warm", -1, 1, 0.05, 0, v -> v == 0 ? "As it is" : (v < 0 ? "Cold " : "Warm ") + Math.round(Math.abs(v) * 100) + "%"),
				new Option.Slide("f.colors.edges", "Dark edges", 0, 1, 0.05, 0, v -> Math.round(v * 100) + "%")));
		TIME = add(new Feature("time", Sign.MOON, Group.VIEW, "Time of day", "Only for your eyes").with(
				new Option.Pick("f.time.of", "What you see", List.of("Noon", "Sunset", "Midnight", "Sunrise"), 0)));
		HAND = add(new Feature("hand", Sign.PICKAXE, Group.VIEW, "Smaller hand", "How large and how low what you hold is").with(
				new Option.Slide("f.hand.size", "Size", 0.3, 1.5, 0.05, 0.75, v -> Math.round(v * 100) + "%"),
				new Option.Slide("f.hand.low", "Lower", 0, 0.4, 0.02, 0.06, v -> Math.round(v * 50) + ""),
				new Option.Flip("f.hand.shield", "Shield out of the way", true)));
		HIT_COLOR = add(new Feature("hitcolor", Sign.BRUSH, Group.VIEW, "Hit color", "When you hit somebody").with(
				new Option.Color("f.hitcolor.color", "Color", 1),
				new Option.Slide("f.hitcolor.much", "Strength", 0.2, 0.9, 0.05, 0.5, v -> Math.round(v * 100) + "%")));
		STEADY = add(new Feature("steady", Sign.PHOTO, Group.VIEW, "Steady view", "Only your hand bobs while you walk"));
		BADGE = add(new Feature("badge", Sign.BUBBLES, Group.VIEW, "OXYGEN sign", "Next to friends who show their look"));
		NO_BOARD = add(new Feature("noboard", Sign.LIST, Group.VIEW, "Hide scoreboard", "The list at the right edge"));
		MY_NAME = add(new Feature("myname", Sign.USER, Group.VIEW, "Your own name", "Above you when you press F5"));
		add(new Feature("noshake", Sign.EYE, Group.VIEW, "No hurt shake", "The view stays level") {
			@Override
			protected void changed(boolean on) {
				Oxygen.mc().options.damageTiltStrength().set(on ? 0.0 : 1.0);
				Oxygen.mc().options.save();
			}
		});
		LOW_HEALTH = add(new Feature("lowhealth", Sign.HEART, Group.VIEW, "Low health glow", "Red edges at three hearts"));
		FLAT = add(new Feature("flat", Sign.LAYERS, Group.VIEW, "Items lie flat", "They don't float and turn"));
		BRIGHT = add(new Feature("bright", Sign.LAMP, Group.VIEW, "Full brightness", "See in the dark"));
		LOW_FIRE = add(new Feature("lowfire", Sign.FLAME, Group.VIEW, "Low fire", "Flames out of view"));
		NO_RAIN = add(new Feature("norain", Sign.RAIN, Group.VIEW, "No rain or snow", "Clear air in any weather"));

		Combo.init();
		Details.init();
		Outline.init();
	}

	public static void tick(Minecraft mc) {
		Combo.tick(mc);
		Hits.tick();
		if (WAYPOINTS.on()) Waypoints.tick(mc);
		for (Feature f : ALL) if (f.on()) f.tick(mc);
	}

	/** How long this game has been open, in words. */
	public static String playing() {
		long m = (System.currentTimeMillis() - STARTED) / 60_000;
		return m < 1 ? "less than a minute" : m < 60 ? m + " min" : m / 60 + " h" + (m % 60 == 0 ? "" : " " + m % 60 + " min");
	}

	/** The moment of the day that {@link #TIME} shows, in ticks. */
	public static long shownTime() { return new long[]{6000, 12600, 18000, 23300}[Math.floorMod(Config.integer("f.time.of", 0), 4)]; }

	/** In front of a line in the chat. */
	public static String chatTime() { return "[" + clock() + "] "; }

	// ---------------------------------------------------------------- the ones with their own drawing

	/** A strip with the directions that slides as you turn. */
	private static final class Compass extends HudFeature {
		private static final String[] NAMES = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
		private static final int W = 170, SPAN = 130; // so many degrees are in sight

		Compass() { super("compass", Sign.COMPASS, "Compass", "Which way you look", 0.5f, 0f, mc -> null); }

		@Override
		public int[] measure(Ui ui, Minecraft mc, boolean sample) { return mc.player == null && !sample ? null : new int[]{W, 21}; }

		@Override
		public void paint(Ui ui, Minecraft mc, int w, int h, boolean sample) {
			back(ui, w, h);
			float yaw = mc.player == null ? 0 : mc.player.getYRot(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
			for (int d = 0; d < 360; d += 15) {
				float off = ((d - yaw) % 360 + 540) % 360 - 180;
				if (Math.abs(off) > SPAN / 2f - 3) continue;
				int x = Math.round(w / 2f + off * w / SPAN);
				float a = Math.clamp((SPAN / 2f - Math.abs(off)) / 22f, 0f, 1f);
				if (d % 45 == 0) ui.center(Skin.hud(NAMES[d / 45]), x, 6, Skin.alpha(d == 180 ? Skin.CORAL : ink(), d % 90 == 0 ? a : a * 0.75f));
				else ui.fill(x, 8, 1, 4, Skin.alpha(ink(), a * 0.45f));
			}
			ui.fill(w / 2, h - 4, 1, 3, Skin.SUN);
		}
	}

	private static final class Speed extends HudFeature {
		private static double x, y, z, now;

		Speed() {
			super("speed", Sign.GAUGE, "Speed", "Blocks per second", 0f, 0.74f, mc -> mc.player == null ? null : List.of(String.format(Locale.ROOT, "%.1f blocks/s", now)));
			with(new Option.Flip("f.speed.up", "Count up and down, too", false));
		}

		@Override
		public void tick(Minecraft mc) {
			if (mc.player == null) return;
			double dx = mc.player.getX() - x, dy = Config.bool("f.speed.up", false) ? mc.player.getY() - y : 0, dz = mc.player.getZ() - z, v = Math.sqrt(dx * dx + dy * dy + dz * dz) * 20;
			if (v < 400) now += (v - now) * 0.35;
			if (now < 0.05) now = 0;
			x = mc.player.getX();
			y = mc.player.getY();
			z = mc.player.getZ();
		}
	}

	/** Its key starts it, stops it, and sets it back. */
	private static final class Watch extends HudFeature {
		private static long from, stood;
		private static boolean runs;

		Watch() {
			super("watch", Sign.STOPWATCH, "Stopwatch", "Start and stop with J", 0.5f, 0.09f, mc -> {
				long ms = runs ? System.currentTimeMillis() - from : stood;
				return List.of(String.format(Locale.ROOT, "%d:%02d.%d", ms / 60000, ms / 1000 % 60, ms / 100 % 10));
			});
		}

		@Override
		public void tick(Minecraft mc) {
			while (Oxygen.watchKey.consumeClick()) {
				if (runs) {
					stood = System.currentTimeMillis() - from;
					runs = false;
				} else if (stood > 0) stood = 0;
				else {
					from = System.currentTimeMillis();
					runs = true;
				}
			}
		}
	}

	private static final class Keys extends HudFeature {
		Keys() { super("keys", Sign.KEYS, "Keystrokes", "Keys you press", 0f, 0.40f, mc -> null); }

		@Override
		public int[] measure(Ui ui, Minecraft mc, boolean sample) { return new int[]{58, 70}; }

		@Override
		public void paint(Ui ui, Minecraft mc, int w, int h, boolean sample) {
			key(ui, mc.options.keyUp, "W", 20, 0, 18, 18);
			key(ui, mc.options.keyLeft, "A", 0, 20, 18, 18);
			key(ui, mc.options.keyDown, "S", 20, 20, 18, 18);
			key(ui, mc.options.keyRight, "D", 40, 20, 18, 18);
			key(ui, mc.options.keyAttack, "L", 0, 40, 28, 17);
			key(ui, mc.options.keyUse, "R", 30, 40, 28, 17);
			key(ui, mc.options.keyJump, "", 0, 59, 58, 10);
		}

		private static void key(Ui ui, KeyMapping k, String label, int x, int y, int w, int h) {
			float t = ui.anim("key:" + k.getName(), k.isDown(), 26);
			ui.slab(x, y, w, h, 3, Skin.mix(plate(), 0xE6FFFFFF, t));
			if (label.isEmpty()) ui.fill(x + w / 2 - 9, y + h / 2 - 1, 18, 2, Skin.mix(ink(), Skin.NIGHT, t));
			else {
				String name = label.length() == 1 && "WASD".contains(label) ? k.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT) : label;
				if (name.length() > 2) name = label;
				ui.center(Skin.hud(name), x + w / 2, y + (h - 8) / 2, Skin.mix(ink(), Skin.NIGHT, t));
			}
		}
	}

	private static final class Worn extends HudFeature {
		Worn() {
			super("armor", Sign.ARMOR, "Armor status", "How worn it is", 1f, 1f, mc -> null);
			with(new Option.Flip("f.armor.percent", "Show percent", true));
		}

		private static List<ItemStack> items(Minecraft mc) {
			List<ItemStack> l = new ArrayList<>();
			if (mc.player != null) for (EquipmentSlot s : WORN) if (!mc.player.getItemBySlot(s).isEmpty()) l.add(mc.player.getItemBySlot(s));
			return l;
		}

		private static boolean text() { return Config.bool("f.armor.percent", true); }

		@Override
		public int[] measure(Ui ui, Minecraft mc, boolean sample) {
			int n = items(mc).size();
			if (n == 0 && !sample) return null;
			return new int[]{text() ? 52 : 22, Math.max(1, n) * 17 + 3};
		}

		@Override
		public void paint(Ui ui, Minecraft mc, int w, int h, boolean sample) {
			back(ui, w, h);
			List<ItemStack> l = items(mc);
			if (l.isEmpty()) ui.text(Skin.hud("Armor"), 6, 6, ink());
			int y = 2;
			for (ItemStack s : l) {
				ui.g.item(s, 3, y);
				ui.g.itemDecorations(ui.font, s, 3, y);
				if (text() && s.isDamageableItem()) {
					int left = Math.round(100f * (s.getMaxDamage() - s.getDamageValue()) / s.getMaxDamage());
					ui.right(Skin.hud(left + "%"), w - 4, y + 5, left > 50 ? ink() : left > 20 ? Skin.SUN : Skin.CORAL);
				}
				y += 17;
			}
		}
	}

	/** When the tool in your hand or what you wear is nearly used up. */
	private static final class Breaking extends HudFeature {
		Breaking() {
			super("breaking", Sign.ANVIL, "Breaking soon", "Before a tool or armor breaks", 0.5f, 0.74f, mc -> null);
			with(new Option.Slide("f.breaking.at", "Say it at", 2, 30, 1, 8, v -> Math.round(v) + "% left"));
		}

		private static ItemStack worst(Minecraft mc) {
			ItemStack worst = ItemStack.EMPTY;
			if (mc.player != null) for (EquipmentSlot e : WORN) {
				ItemStack s = mc.player.getItemBySlot(e);
				if (s.isDamageableItem() && left(s) <= Config.num("f.breaking.at", 8) / 100 && (worst.isEmpty() || left(s) < left(worst))) worst = s;
			}
			return worst;
		}

		private static double left(ItemStack s) { return (s.getMaxDamage() - s.getDamageValue()) / (double) s.getMaxDamage(); }

		private static String words(ItemStack s) {
			int n = s.getMaxDamage() - s.getDamageValue();
			return s.isEmpty() ? "Breaking soon" : n <= 1 ? "Breaks now" : n + " uses left";
		}

		@Override
		public int[] measure(Ui ui, Minecraft mc, boolean sample) {
			ItemStack s = worst(mc);
			return s.isEmpty() && !sample ? null : new int[]{ui.width(Skin.hud(words(s))) + (s.isEmpty() ? 12 : 30), s.isEmpty() ? 16 : 20};
		}

		@Override
		public void paint(Ui ui, Minecraft mc, int w, int h, boolean sample) {
			ItemStack s = worst(mc);
			back(ui, w, h);
			if (!s.isEmpty()) {
				ui.frame(0, 0, w, h, 3, Skin.alpha(Skin.CORAL, 0.55f + 0.45f * (float) Math.sin(System.currentTimeMillis() % 1000 / 1000.0 * 2 * Math.PI)));
				ui.g.item(s, 3, 2);
			}
			ui.text(Skin.hud(words(s)), s.isEmpty() ? 6 : 23, (h - 8) / 2, s.isEmpty() ? ink() : Skin.CORAL);
		}
	}

	private static final class Potions extends HudFeature {
		Potions() { super("potions", Sign.POTION, "Effect timers", "Time left on potions", 1f, 0.60f, mc -> null); }

		private static List<MobEffectInstance> effects(Minecraft mc) {
			if (mc.player == null) return List.of();
			return mc.player.getActiveEffects().stream().filter(MobEffectInstance::showIcon).sorted().toList();
		}

		private static String name(MobEffectInstance e) {
			String n = e.getEffect().value().getDisplayName().getString();
			return e.getAmplifier() > 0 ? n + " " + (e.getAmplifier() + 1) : n;
		}

		@Override
		public int[] measure(Ui ui, Minecraft mc, boolean sample) {
			List<MobEffectInstance> l = effects(mc);
			if (l.isEmpty()) return sample ? new int[]{84, 22} : null;
			int w = 40;
			for (MobEffectInstance e : l) w = Math.max(w, ui.width(Skin.hud(name(e))));
			return new int[]{w + 32, l.size() * 22 + 2};
		}

		@Override
		public void paint(Ui ui, Minecraft mc, int w, int h, boolean sample) {
			back(ui, w, h);
			List<MobEffectInstance> l = effects(mc);
			if (l.isEmpty()) ui.text(Skin.hud("Effect timers"), 6, 7, ink());
			int y = 2;
			for (MobEffectInstance e : l) {
				ui.g.blitSprite(GuiPipeline.TEXTURED, Hud.getMobEffectSprite(e.getEffect()), 3, y + 1, 18, 18);
				ui.text(Skin.hud(name(e)), 25, y + 2, ink());
				String t = e.isInfiniteDuration() ? "no limit" : span(e.getDuration() / 20);
				ui.text(t, 25, y + 11, !e.isInfiniteDuration() && e.getDuration() < 200 ? Skin.CORAL : Skin.MUTED);
				y += 22;
			}
		}
	}
}
