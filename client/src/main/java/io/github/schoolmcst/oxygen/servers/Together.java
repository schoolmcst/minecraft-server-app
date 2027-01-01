package io.github.schoolmcst.oxygen.servers;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import io.github.schoolmcst.oxygen.worlds.Modrinth;
import io.github.schoolmcst.oxygen.worlds.Relaunch;
import io.github.schoolmcst.oxygen.worlds.WorldPacks;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.HttpUtil;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Friends in a world of your own, without a server. The game can open a world to the computers in the same house; e4mc, a small free mod by somebody else, makes an
 * address out of that which works from everywhere. OXYGEN fetches it from Modrinth when somebody wants to play like that, opens the world, shows the address, and asks
 * before anybody new comes in. Who joins needs nothing but the game.
 */
public final class Together {
	private Together() { }

	public enum State { MISSING, CLOSED, OPENING, OPEN, TROUBLE }

	public record Guest(UUID id, String name, long since) { }

	private static final String MOD = "e4mc";
	/** What somebody reads who has to wait. OXYGEN on their side knows these words, and tries again by itself. */
	static final String WAIT = "has to let you in first";
	private static final Pattern ADDRESS = Pattern.compile("[a-z0-9-]+(\\.[a-z0-9-]+)*\\.e4mc\\.link(:\\d+)?");

	private static volatile String address;
	private static volatile boolean ours;
	private static long since;
	private static String problem;
	private static final Map<UUID, Guest> WAITING = Collections.synchronizedMap(new LinkedHashMap<>());
	private static final Map<UUID, Boolean> TURNED_AWAY = Collections.synchronizedMap(new LinkedHashMap<>());

	// ---------------------------------------------------------------- how it stands

	public static boolean possible(Minecraft mc) { return mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null; }

	private static boolean there() { return FabricLoader.getInstance().isModLoaded(MOD) || pretend; }

	public static State state(Minecraft mc) {
		IntegratedServer s = mc.getSingleplayerServer();
		if (s == null || !s.isPublished()) {
			address = null;
			ours = false;
			return !there() ? State.MISSING : problem != null ? State.TROUBLE : State.CLOSED;
		}
		if (!there()) return State.MISSING;
		if (address != null) return State.OPEN;
		String how = session();
		return how.equals("UNHEALTHY") || how.equals("STOPPED") || System.nanoTime() - since > 30_000_000_000L ? State.TROUBLE : State.OPENING;
	}

	public static String address() { return address; }

	static boolean hadTrouble() { return problem != null; }

	public static String problem() { return problem != null ? problem : "The free service that makes the address doesn't answer right now."; }

	/** What e4mc says about itself. It is only there when it was fetched, so it is asked without being linked to. */
	private static String session() {
		try {
			Object s = Class.forName("link.e4mc.E4mcClient").getField("session").get(null);
			return s == null ? "" : String.valueOf(s.getClass().getField("state").get(s));
		} catch (ReflectiveOperationException | LinkageError e) {
			return "";
		}
	}

	private static void hangUp() {
		try {
			Object s = Class.forName("link.e4mc.E4mcClient").getField("session").get(null);
			if (s != null) s.getClass().getMethod("stop").invoke(s);
		} catch (ReflectiveOperationException | LinkageError e) {
			Oxygen.LOG.debug("e4mc could not be stopped", e);
		}
	}

	/** A line for the chat: true if it was e4mc with the address, which has a better place here. */
	public static boolean heard(Component line) {
		if (!(line.getContents() instanceof TranslatableContents t)) return false;
		if (!t.getKey().equals("text.e4mc_minecraft.domainAssigned")) return false;
		for (Object a : t.getArgs()) {
			String s = a instanceof Component c ? c.getString() : String.valueOf(a);
			if (ADDRESS.matcher(s).matches()) address = s;
		}
		return address != null && ours;
	}

	// ---------------------------------------------------------------- opening and closing

	public static void open(Minecraft mc) {
		IntegratedServer s = mc.getSingleplayerServer();
		if (s == null) return;
		address = null;
		problem = null;
		since = System.nanoTime();
		WAITING.clear();
		TURNED_AWAY.clear();
		if (s.isPublished()) close(mc);
		ours = true;
		if (!s.publishServer(MinecraftServer.MultiplayerScope.LAN, Config.bool("together.cheats", false), HttpUtil.getAvailablePort())) problem = "Minecraft could not open this world.";
		if (pretend) address = "amber-otter-lake.us-east.e4mc.link";
	}

	public static void close(Minecraft mc) {
		hangUp();
		IntegratedServer s = mc.getSingleplayerServer();
		if (s != null && s.isPublished()) s.unpublishServer();
		address = null;
		problem = null;
		ours = false;
		WAITING.clear();
	}

	// ---------------------------------------------------------------- who may come in

	private static Map<UUID, String> friends() {
		Map<UUID, String> all = new LinkedHashMap<>();
		for (String one : Config.str("together.friends", "").split(";")) {
			int sp = one.indexOf(' ');
			if (sp > 0) all.put(UUID.fromString(one.substring(0, sp)), one.substring(sp + 1));
		}
		return all;
	}

	private static void friends(Map<UUID, String> all) {
		StringBuilder b = new StringBuilder();
		all.forEach((id, name) -> b.append(b.isEmpty() ? "" : ";").append(id).append(' ').append(name));
		Config.set("together.friends", b.toString());
	}

	/** Somebody wants to come into your world. Null lets them in. */
	public static Component knock(NameAndId who) {
		if (!ours && address == null || !Config.bool("together.ask", true) || friends().containsKey(who.id())) return null;
		if (TURNED_AWAY.containsKey(who.id())) return Component.literal("You can't join this world right now.");
		WAITING.compute(who.id(), (id, g) -> new Guest(id, who.name(), g == null ? System.currentTimeMillis() : g.since));
		KNOCKED.put(who.id(), System.currentTimeMillis());
		return Component.literal(Minecraft.getInstance().getUser().getName() + " " + WAIT + ". Tell them, and try again in a moment.");
	}

	private static final Map<UUID, Long> KNOCKED = Collections.synchronizedMap(new LinkedHashMap<>());

	/** Who waits at the door, without those who have given up. */
	public static List<Guest> waiting() {
		long now = System.currentTimeMillis();
		synchronized (WAITING) {
			WAITING.keySet().removeIf(id -> now - KNOCKED.getOrDefault(id, 0L) > 120_000);
			return new ArrayList<>(WAITING.values());
		}
	}

	public static void letIn(Guest g) {
		Map<UUID, String> all = friends();
		all.put(g.id, g.name);
		friends(all);
		WAITING.remove(g.id);
	}

	public static void turnAway(Guest g) {
		WAITING.remove(g.id);
		TURNED_AWAY.put(g.id, true);
	}

	/** Out of the world, and next time they have to ask again. */
	public static void sendAway(Minecraft mc, UUID id) {
		Map<UUID, String> all = friends();
		all.remove(id);
		friends(all);
		TURNED_AWAY.put(id, true);
		IntegratedServer s = mc.getSingleplayerServer();
		if (s != null) s.execute(() -> {
			ServerPlayer p = s.getPlayerList().getPlayer(id);
			if (p != null) p.connection.disconnect(Component.literal("The world was closed for you."));
		});
	}

	/** Over the game: somebody waits, and one key lets them in. */
	public static void draw(Ui ui, Minecraft mc, int sw) {
		if (address == null && !ours) return;
		List<Guest> all = waiting();
		if (all.isEmpty() || mc.gui.screen() != null) return;
		Guest g = all.getFirst();
		Component key = Skin.heavy(Oxygen.letInKey.getTranslatedKeyMessage().getString()), name = Skin.heavy(g.name), text = Skin.body(" wants to play with you"), act = Skin.body("Let in");
		int kw = Math.max(13, ui.width(key) + 8), w = 30 + ui.width(name) + ui.width(text) + 12 + kw + 5 + ui.width(act) + 10, x = (sw - w) / 2, y = 24;
		ui.pane(x, y, w, 22, 1, 0);
		ui.sign(Sign.FRIENDS, x + 14, y + 11, 12, Skin.TEXT);
		int tx = x + 26;
		ui.text(name, tx, y + 7, Skin.TEXT);
		tx += ui.width(name);
		ui.text(text, tx, y + 7, Skin.TEXT);
		tx += ui.width(text) + 12;
		ui.slab(tx, y + 4, kw, 14, 3, Skin.white(0.16f));
		ui.frame(tx, y + 4, kw, 14, 3, Skin.white(0.3f));
		ui.text(key, tx + (kw - ui.width(key)) / 2, y + 7, Skin.TEXT);
		ui.text(act, tx + kw + 5, y + 7, Skin.SUN);
	}

	public static void tick(Minecraft mc) {
		while (Oxygen.letInKey.consumeClick()) if (mc.player != null) waiting().stream().findFirst().ifPresent(Together::letIn);
		resume(mc);
	}

	// ---------------------------------------------------------------- joining somebody else

	/** An address like that on the clipboard, or null. Asked only when the page with the servers opens. */
	public static String copied(Minecraft mc) {
		String s = mc.keyboardHandler.getClipboard();
		if (s == null || s.length() > 200) return null;
		s = s.trim().toLowerCase(java.util.Locale.ROOT);
		return ADDRESS.matcher(s).matches() ? s : null;
	}

	// ---------------------------------------------------------------- getting it

	public static volatile boolean busy;
	public static volatile float share;

	/** Fetches e4mc, and starts the game again: mods can only load while it starts. */
	public static void get(Minecraft mc) {
		if (busy) return;
		busy = true;
		share = 0;
		problem = null;
		String world = mc.getSingleplayerServer() == null ? "" : mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
		Thread t = new Thread(() -> {
			try {
				String version = WorldPacks.gameVersion();
				Modrinth.File f = Modrinth.newest(MOD, version, "fabric");
				if (f == null) f = Modrinth.close(MOD, version, "fabric"); // it says so a little late when it works with a new version
				if (f == null) throw new IllegalStateException("e4mc isn't out for Minecraft " + version + " yet.");
				long size = Math.max(1, f.size());
				long[] had = {0};
				Path to = WorldPacks.current() != null ? WorldPacks.current().folder().resolve("mods") : System.getProperty("fabric.modsFolder") != null ? Path.of(System.getProperty("fabric.modsFolder")) : Config.home().resolve("mods");
				Modrinth.download(f, to, n -> share = Math.min(1, (had[0] += n) / (float) size));
				Config.set("together.world", world);
				Config.set("together.when", System.currentTimeMillis());
				Process p = Relaunch.start(WorldPacks.current());
				if (p == null) return; // picture test
				for (int i = 0; i < 25; i++) {
					Thread.sleep(100);
					if (!p.isAlive()) throw new IllegalStateException("The new game closed right away.");
				}
				mc.execute(mc::stop);
			} catch (Exception e) {
				Oxygen.LOG.warn("Playing together could not be set up", e);
				problem = e instanceof java.io.IOException ? "No internet, or Modrinth doesn't answer." : e.getMessage();
				busy = false;
			}
		}, "OXYGEN together");
		t.setDaemon(true);
		t.start();
	}

	private static int waited;

	/** After that restart: back into the world, with the page open. */
	private static void resume(Minecraft mc) {
		String world = Config.str("together.world", "");
		if (world.isEmpty()) return;
		if (System.currentTimeMillis() - (long) Config.num("together.when", 0) > 600_000) {
			Config.set("together.world", null);
			return;
		}
		if (mc.player != null && mc.gui.screen() == null && possible(mc)) {
			Config.set("together.world", null);
			mc.gui.setScreen(new TogetherScreen(null));
		} else if (WorldPacks.current() == null && mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null && ++waited == 10) mc.createWorldOpenFlows().openWorld(world, () -> mc.gui.setScreen(new TitleScreen()));
	}

	// ---------------------------------------------------------------- for the tests

	/** As if e4mc were there and had an address. */
	public static boolean pretend;
}
