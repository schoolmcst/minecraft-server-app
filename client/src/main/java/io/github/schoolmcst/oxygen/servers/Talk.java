package io.github.schoolmcst.oxygen.servers;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.Tell;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Ui;
import io.github.schoolmcst.oxygen.worlds.WorldPacks;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.resources.Identifier;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Voice chat. Many servers have the free mod Simple Voice Chat, which a player's game needs as well. OXYGEN notices it and offers to get the mod ({@link TalkScreen}). Nothing comes
 * without a click, and the talking itself is all that mod's.
 */
public final class Talk {
	private Talk() { }

	static final String PROJECT = "simple-voice-chat";
	private static final String MOD = "voicechat";
	private static final long SHOWN = 18_000_000_000L;
	private static final Pattern NUMBER = Pattern.compile("\\d+(\\.\\d+)+");

	private static boolean there;
	private static long since;
	/** The version that the server has, as far as it says so. */
	private static String fits = "";
	/** Servers for which it was offered since the game was started: once is enough. */
	private static final Set<String> SAID = new HashSet<>();

	public static boolean installed() { return FabricLoader.getInstance().isModLoaded(MOD); }

	/** The version that this game has, or nothing. */
	static String version() {
		return FabricLoader.getInstance().getModContainer(MOD).map(m -> NUMBER.matcher(m.getMetadata().getVersion().getFriendlyString().replace(WorldPacks.gameVersion(), "")))
				.filter(Matcher::find).map(Matcher::group).orElse("");
	}

	/** A server that knows OXYGEN says what it has. */
	static void hello(String text) {
		for (String line : text.split("\n")) if (line.startsWith("voice=")) fits = line.substring(6).strip();
		if (Tell.ON) Oxygen.LOG.info("OXYGEN: the server says {}", text.strip());
	}

	static String fits() { return fits; }

	/** Where OXYGEN's own mods are: the launcher gives them a folder of their own, otherwise it is the usual one. */
	public static Path folder() {
		String own = System.getProperty("fabric.modsFolder");
		return own != null ? Path.of(own) : Config.home().resolve("mods");
	}

	/** The server, when it has voice chat and this game has not. Null otherwise. Over the free service for friends' worlds voices don't get through, so there it isn't offered. */
	public static ServerData missing(Minecraft mc) {
		if (pretend != null) return pretend;
		ServerData s = mc.getCurrentServer();
		return there && s != null && !s.isRealm() && !s.ip.toLowerCase(Locale.ROOT).contains(".e4mc.link") ? s : null;
	}

	public static void tick(Minecraft mc) {
		if (mc.getConnection() == null || mc.player == null) {
			there = false;
			fits = "";
			return;
		}
		if (there || installed() || mc.player.tickCount % 20 != 0) return;
		for (Identifier c : ClientPlayNetworking.getSendable()) if (c.getNamespace().equals(MOD)) there = true;
		ServerData s = missing(mc);
		if (s == null) return;
		if (Tell.ON) Oxygen.LOG.info("OXYGEN: {} has voice chat", s.ip);
		if (Config.bool("voice.offer", true) && SAID.add(s.ip)) since = System.nanoTime();
	}

	private static boolean asking(Minecraft mc) { return since != 0 && System.nanoTime() - since < SHOWN && mc.gui.screen() == null && missing(mc) != null; }

	/** Over the game, for a moment after joining. Where there is no room next to the game's own messages, it waits for them. */
	public static void draw(Ui ui, Minecraft mc, int sw, int top) {
		if (top > 0 && asking(mc) && !Together.asking(mc)) ui.ask(Sign.MIC, "Voice chat", " is on here", Oxygen.letInKey, "Get it", sw, top);
	}

	/** The key was pressed. */
	public static boolean yes(Minecraft mc) {
		if (!asking(mc)) return false;
		since = 0;
		mc.gui.setScreen(new TalkScreen(null));
		return true;
	}

	/** For the tests: as if this server had it. */
	public static ServerData pretend;

	public static void pretend(ServerData s) {
		pretend = s;
		since = s == null ? 0 : System.nanoTime();
	}
}
