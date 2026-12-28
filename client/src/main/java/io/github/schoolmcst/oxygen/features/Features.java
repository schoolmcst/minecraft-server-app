package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.features.Feature.Group;
import io.github.schoolmcst.oxygen.menu.WaypointsScreen;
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

/** The whole list. The order here is the order in the menu. */
public final class Features {
	private Features() { }

	public static final List<Feature> ALL = new ArrayList<>();
	public static final List<HudFeature> HUD = new ArrayList<>();
	public static HudFeature POTIONS;
	public static Feature ZOOM, SPRINT, SNEAK, BRIGHT, LOW_FIRE, NO_RAIN, WAYPOINTS;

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
		add(new HudFeature("fps", "FPS", "Frames per second", 0f, 0f, mc -> List.of(mc.getFps() + " FPS")));
		add(new HudFeature("ping", "Ping", "Your delay to the server", 0f, 0.07f, mc -> {
			if (mc.getConnection() == null || mc.player == null) return null;
			PlayerInfo i = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			return List.of((i == null ? 0 : i.getLatency()) + " ms");
		}));
		add(new HudFeature("coords", "Coordinates", "Where you are and which way you face", 0f, 0.14f, mc -> {
			if (mc.player == null) return null;
			List<String> l = new ArrayList<>();
			l.add(String.format("%d  %d  %d", mc.player.blockPosition().getX(), mc.player.blockPosition().getY(), mc.player.blockPosition().getZ()));
			if (Config.bool("f.coords.facing", true)) l.add(facing(mc.player.getYRot()));
			return l;
		})).with(new Option.Flip("f.coords.facing", "Show the direction", true));
		add(new Keys());
		add(new HudFeature("cps", "CPS", "Clicks per second, left and right", 0f, 0.62f, mc -> List.of(Clicks.left() + " | " + Clicks.right() + " CPS")));
		add(new Worn());
		POTIONS = add(new Potions());
		add(new HudFeature("food", "Saturation", "Food and the hidden number that heals you", 0f, 1f, mc -> {
			if (mc.player == null) return null;
			return List.of(String.format(Locale.ROOT, "Food %d  Sat %.1f", mc.player.getFoodData().getFoodLevel(), mc.player.getFoodData().getSaturationLevel()));
		}));
		add(new HudFeature("combo", "Combo", "Hits in a row without being hit back", 0.5f, 0.6f, mc -> Combo.count() < 2 ? null : List.of(Combo.count() + " hits")));
		add(new HudFeature("held", "Item count", "How many of the held item you carry", 0f, 0.93f, mc -> {
			if (mc.player == null) return null;
			ItemStack held = mc.player.getInventory().getSelectedItem();
			if (held.isEmpty()) return null;
			int n = 0;
			for (ItemStack s : mc.player.getInventory().getNonEquipmentItems()) if (s.getItem() == held.getItem()) n += s.getCount();
			return List.of(n + " × " + held.getHoverName().getString());
		}));
		add(new HudFeature("clock", "Clock", "The real time", 1f, 0f, mc -> List.of(clock()))).with(new Option.Flip("f.clock.day24", "24-hour clock", false));
		add(new HudFeature("day", "Day counter", "How many days this world has seen", 1f, 0.07f, mc -> mc.level == null ? null : List.of("Day " + (mc.level.getOverworldClockTime() / 24000 + 1))));
		add(new HudFeature("played", "Play timer", "Time since you started the game", 1f, 0.14f, mc -> List.of(span((System.currentTimeMillis() - STARTED) / 1000))));
		add(new HudFeature("server", "Server name", "Which server you are on", 1f, 0.21f, mc -> List.of(server(mc.getCurrentServer()))));
		add(new HudFeature("memory", "Memory", "How much memory the game uses", 1f, 0.28f, mc -> {
			Runtime r = Runtime.getRuntime();
			long used = (r.totalMemory() - r.freeMemory()) >> 20, max = r.maxMemory() >> 20;
			return List.of(used + " / " + max + " MB");
		}));

		// ------------------------------------------------ playing
		ZOOM = add(new Feature("zoom", Group.PLAY, "Zoom", "Hold C to look closer, scroll to go further").with(
				new Option.Slide("f.zoom.power", "Strength", 2, 12, 0.5, 4, v -> String.format(Locale.ROOT, "%.1f×", v)),
				new Option.Flip("f.zoom.smooth", "Glide in and out", true)));
		SPRINT = add(new Feature("sprint", Group.PLAY, "Always sprint", "Runs without holding the sprint key") {
			@Override
			public void tick(Minecraft mc) {
				if (mc.player != null && mc.gui.screen() == null) mc.options.keySprint.setDown(true);
			}

			@Override
			protected void changed(boolean on) {
				if (!on) KeyMapping.setAll();
			}
		});
		SNEAK = add(new Feature("sneak", Group.PLAY, "Toggle sneak", "Tap to sneak, tap again to stand up") {
			@Override
			protected void changed(boolean on) {
				Oxygen.mc().options.toggleCrouch().set(on);
				Oxygen.mc().options.save();
			}
		});
		WAYPOINTS = add(new Feature("waypoints", Group.PLAY, "Waypoints", "Press B to mark a place. Marks where you died, too").with(
				new Option.Flip("f.waypoints.death", "Mark where I die", true),
				new Option.Act("Saved places here", "Open", () -> Oxygen.mc().gui.setScreen(new WaypointsScreen(Oxygen.mc().gui.screen())))));

		// ------------------------------------------------ view
		BRIGHT = add(new Feature("bright", Group.VIEW, "Full brightness", "See in caves and at night as if it were day"));
		LOW_FIRE = add(new Feature("lowfire", Group.VIEW, "Low fire", "Keeps the flames out of your view while you burn"));
		NO_RAIN = add(new Feature("norain", Group.VIEW, "Hide rain and snow", "Clear air in any weather. Only on your screen"));

		Combo.init();
	}

	public static void tick(Minecraft mc) {
		Combo.tick(mc);
		if (WAYPOINTS.on()) Waypoints.tick(mc);
		for (Feature f : ALL) if (f.on()) f.tick(mc);
	}

	// ---------------------------------------------------------------- the ones with their own drawing

	private static final class Keys extends HudFeature {
		Keys() { super("keys", "Keystrokes", "Shows the keys and buttons you press", 0f, 0.36f, mc -> null); }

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
			ui.plate(x, y, w, h, Skin.mix(0x8C06111A, Skin.accent(), t));
			if (label.isEmpty()) ui.plate(x + w / 2 - 9, y + h / 2 - 1, 18, 2, Skin.mix(ink(), Skin.INK, t));
			else {
				String name = label.length() == 1 && "WASD".contains(label) ? k.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT) : label;
				if (name.length() > 2) name = label;
				ui.center(Skin.heavy(name), x + w / 2, y + (h - 8) / 2, Skin.mix(ink(), Skin.INK, t));
			}
		}
	}

	private static final class Worn extends HudFeature {
		Worn() {
			super("armor", "Armor status", "What you wear and hold, and how worn out it is", 1f, 1f, mc -> null);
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
			if (l.isEmpty()) ui.heavy("Armor", 6, 6, ink());
			int y = 2;
			for (ItemStack s : l) {
				ui.g.item(s, 3, y);
				ui.g.itemDecorations(ui.font, s, 3, y);
				if (text() && s.isDamageableItem()) {
					int left = Math.round(100f * (s.getMaxDamage() - s.getDamageValue()) / s.getMaxDamage());
					ui.right(Skin.heavy(left + "%"), w - 4, y + 5, left > 50 ? ink() : left > 20 ? Skin.SUN : Skin.CORAL);
				}
				y += 17;
			}
		}
	}

	private static final class Potions extends HudFeature {
		Potions() { super("potions", "Effect timers", "Your potion effects and how long they last", 1f, 0.52f, mc -> null); }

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
			for (MobEffectInstance e : l) w = Math.max(w, ui.width(Skin.heavy(name(e))));
			return new int[]{w + 32, l.size() * 22 + 2};
		}

		@Override
		public void paint(Ui ui, Minecraft mc, int w, int h, boolean sample) {
			back(ui, w, h);
			List<MobEffectInstance> l = effects(mc);
			if (l.isEmpty()) ui.heavy("Effect timers", 6, 7, ink());
			int y = 2;
			for (MobEffectInstance e : l) {
				ui.g.blitSprite(GuiPipeline.TEXTURED, Hud.getMobEffectSprite(e.getEffect()), 3, y + 1, 18, 18);
				ui.heavy(name(e), 25, y + 2, ink());
				String t = e.isInfiniteDuration() ? "no limit" : span(e.getDuration() / 20);
				ui.text(t, 25, y + 11, !e.isInfiniteDuration() && e.getDuration() < 200 ? Skin.CORAL : Skin.MUTED);
				y += 22;
			}
		}
	}
}
