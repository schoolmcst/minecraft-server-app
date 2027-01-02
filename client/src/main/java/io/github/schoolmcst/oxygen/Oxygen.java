package io.github.schoolmcst.oxygen;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.schoolmcst.oxygen.cosmetics.CosmeticLayer;
import io.github.schoolmcst.oxygen.cosmetics.Cosmetics;
import io.github.schoolmcst.oxygen.cosmetics.Dance;
import io.github.schoolmcst.oxygen.cosmetics.Depth;
import io.github.schoolmcst.oxygen.features.Bags;
import io.github.schoolmcst.oxygen.features.Crosshair;
import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.features.HudLayer;
import io.github.schoolmcst.oxygen.features.NewYear;
import io.github.schoolmcst.oxygen.features.Waypoints;
import io.github.schoolmcst.oxygen.menu.ClientMenu;
import io.github.schoolmcst.oxygen.menu.DanceWheel;
import io.github.schoolmcst.oxygen.menu.PauseButtons;
import io.github.schoolmcst.oxygen.menu.QuickWheel;
import io.github.schoolmcst.oxygen.servers.Again;
import io.github.schoolmcst.oxygen.servers.LastPlayed;
import io.github.schoolmcst.oxygen.servers.Relay;
import io.github.schoolmcst.oxygen.servers.Talk;
import io.github.schoolmcst.oxygen.servers.Together;
import io.github.schoolmcst.oxygen.ui.Sky;
import io.github.schoolmcst.oxygen.worlds.WorldPacks;
import io.github.schoolmcst.oxygen.photo.StudioScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Oxygen implements ClientModInitializer {
	public static final String ID = "oxygen";
	public static final Logger LOG = LoggerFactory.getLogger("OXYGEN");

	public static KeyMapping menuKey;
	public static KeyMapping zoomKey;
	public static KeyMapping waypointKey;
	public static KeyMapping watchKey;
	public static KeyMapping danceKey;
	public static KeyMapping photoKey;
	public static KeyMapping quickKey;
	public static KeyMapping letInKey;

	public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(ID, path); }

	public static String version() {
		return FabricLoader.getInstance().getModContainer(ID)
				.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");
	}

	/** For code that runs every frame: one broken piece must never take the whole game down. */
	public static void guard(String what, Runnable r) {
		try {
			r.run();
		} catch (Throwable t) {
			if (Trouble.first(what)) LOG.error("{} failed", what, t);
		}
	}

	@Override
	public void onInitializeClient() {
		Config.load();
		Features.init();
		Relay.open();

		KeyMapping.Category keys = KeyMapping.Category.register(id("keys"));
		menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.oxygen.menu", InputConstants.KEY_RSHIFT, keys));
		zoomKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.oxygen.zoom", InputConstants.KEY_C, keys));
		waypointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.oxygen.waypoint", InputConstants.KEY_B, keys));

		watchKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.oxygen.stopwatch", InputConstants.KEY_J, keys)); // not K, which switches shaders in Iris
		danceKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.oxygen.dance", InputConstants.KEY_X, keys));
		photoKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.oxygen.photo", InputConstants.KEY_F8, keys));
		quickKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.oxygen.quick", InputConstants.KEY_H, keys));
		letInKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.oxygen.letin", InputConstants.KEY_Y, keys));

		HudElementRegistry.addLast(id("hud"), HudLayer::draw);
		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, Crosshair::replace);
		// The game's own effect pictures would only repeat what the timers show.
		HudElementRegistry.replaceElement(VanillaHudElements.MOB_EFFECTS, original -> g -> { if (!Features.POTIONS.on()) original.extractRenderState(g); });

		ClientTickEvents.START_CLIENT_TICK.register(mc -> guard("Features", () -> Features.tick(mc)));
		ClientTickEvents.END_CLIENT_TICK.register(Tell::tick);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (menuKey.consumeClick()) if (mc.gui.screen() == null) mc.gui.setScreen(new ClientMenu(null, ClientMenu.Page.FEATURES));
			while (waypointKey.consumeClick()) if (mc.player != null) Waypoints.addHere(mc);
			while (danceKey.consumeClick()) if (mc.gui.screen() == null && mc.player != null) mc.gui.setScreen(new DanceWheel());
			while (quickKey.consumeClick()) if (Features.QUICK.on() && mc.gui.screen() == null && mc.player != null) mc.gui.setScreen(new QuickWheel());
			while (photoKey.consumeClick()) if (mc.gui.screen() == null && StudioScreen.possible(mc)) mc.gui.setScreen(new StudioScreen(null));
			guard("Dancing", () -> Dance.tick(mc));
			guard("Trails", () -> Cosmetics.tickTrails(mc));
			guard("New Year", () -> NewYear.tick(mc));
			guard("Modded world", () -> WorldPacks.tick(mc));
			guard("Playing together", () -> Together.tick(mc));
			guard("Voice chat", () -> Talk.tick(mc));
			while (letInKey.consumeClick()) if (!Together.yes(mc)) Talk.yes(mc);
			if (mc.level != null) guard("Landscape", Sky::rest);
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> Config.save());
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> LastPlayed.joined(mc));
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			PauseButtons.add(mc, screen);
			guard("Trying again", () -> Again.add(mc, screen));
			guard("Inventory helper", () -> Bags.add(mc, screen));
		});

		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> addLayer(renderer, helper));

		ModContainer me = FabricLoader.getInstance().getModContainer(ID).orElseThrow();
		ResourceLoader.registerBuiltinPack(id("buttons"), me, Component.literal("OXYGEN buttons"), PackActivationType.DEFAULT_ENABLED);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void addLayer(Object renderer, LivingEntityRenderLayerRegistrationCallback.RegistrationHelper helper) {
		if (!(renderer instanceof AvatarRenderer r)) return;
		helper.register(new Depth.Layer(r));
		helper.register(new CosmeticLayer(r));
	}

	public static Minecraft mc() { return Minecraft.getInstance(); }

	private static final class Trouble {
		private static final java.util.Set<String> SEEN = java.util.concurrent.ConcurrentHashMap.newKeySet();
		static boolean first(String what) { return SEEN.add(what); }
	}
}
