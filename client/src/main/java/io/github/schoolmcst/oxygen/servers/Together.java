package io.github.schoolmcst.oxygen.servers;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.HttpUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Friends in a world of your own, without a server. The game can open a world to the computers in the same house; {@link Tunnel} makes an address out of that which works from
 * everywhere. OXYGEN asks before anybody new comes in. Who joins needs nothing but the game.
 */
public final class Together {
	private Together() { }

	public enum State { CLOSED, GETTING, OPENING, OPEN, TROUBLE }

	public record Guest(UUID id, String name, long last) { }

	/** What somebody reads who has to wait. OXYGEN on their side knows these words, and tries again by itself. */
	static final String WAIT = "has to let you in first";
	private static final Pattern ADDRESS = Pattern.compile("[a-z0-9-]+(\\.[a-z0-9-]+)*\\.e4mc\\.link(:\\d+)?");

	private static volatile String address, problem;
	private static volatile boolean ours, getting;
	private static volatile float share;
	private static long since;
	private static final Map<UUID, Guest> WAITING = Collections.synchronizedMap(new LinkedHashMap<>());
	private static final Set<UUID> TURNED_AWAY = ConcurrentHashMap.newKeySet();

	// ---------------------------------------------------------------- how it stands

	public static boolean possible(Minecraft mc) { return mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null && mc.allowsMultiplayer() && (Tunnel.fits() || pretend); }

	public static State state(Minecraft mc) {
		if (getting) return State.GETTING;
		IntegratedServer s = mc.getSingleplayerServer();
		if (s == null) problem = null;
		if (s == null || !s.isPublished()) {
			address = null;
			ours = false;
			WAITING.clear();
		}
		if (problem != null) return State.TROUBLE;
		if (!ours) return State.CLOSED;
		if (pretend) return State.OPEN;
		String way = Tunnel.state();
		if (address != null && way.equals("STARTED")) return State.OPEN;
		if (address == null && !way.equals("UNHEALTHY") && System.nanoTime() - since < 30_000_000_000L) return State.OPENING;
		problem = address != null ? "The address is gone, the way to the free service broke off. Open your world again for a new one." : "The free service that makes the address doesn't answer right now.";
		address = null;
		return State.TROUBLE;
	}

	public static String address() { return address; }

	public static String problem() { return problem; }

	/** How much of it has come, while it is being fetched. */
	static float share() { return share; }

	/** A line for the chat: true if it was about the address, which has a better place here. */
	public static boolean heard(Component line) {
		if (!ours || !(line.getContents() instanceof TranslatableContents t) || !t.getKey().startsWith("text.e4mc_minecraft.")) return false;
		for (Object a : t.getArgs()) {
			String s = a instanceof Component c ? c.getString() : String.valueOf(a);
			if (ADDRESS.matcher(s).matches()) address = s;
		}
		if (t.getKey().endsWith(".error")) problem = "The way to the free service is blocked, or it doesn't answer right now.";
		return true;
	}

	// ---------------------------------------------------------------- opening and closing

	public static void open(Minecraft mc) {
		if (getting || mc.getSingleplayerServer() == null) return;
		IntegratedServer s = mc.getSingleplayerServer();
		problem = null;
		if (pretend) {
			go(mc, s);
			return;
		}
		getting = true;
		share = 0;
		Thread t = new Thread(() -> {
			try {
				Tunnel.get(n -> share = (float) n);
				mc.execute(() -> {
					getting = false;
					if (mc.getSingleplayerServer() == s) go(mc, s);
				});
			} catch (Exception | LinkageError e) {
				Oxygen.LOG.warn("Playing together could not be set up", e);
				problem = e instanceof java.io.IOException ? "It could not be downloaded. Check your internet and try again." : "This part doesn't work on your computer yet.";
				getting = false;
			}
		}, "OXYGEN together");
		t.setDaemon(true);
		t.start();
	}

	private static void go(Minecraft mc, IntegratedServer s) {
		address = null;
		WAITING.clear();
		TURNED_AWAY.clear();
		since = System.nanoTime();
		boolean cheats = Config.bool("together.cheats", false);
		if (s.isPublished()) s.setGuestCommandAccess(cheats); // open to the computers in the house already
		else if (!s.publishServer(MinecraftServer.MultiplayerScope.LAN, cheats, HttpUtil.getAvailablePort())) {
			problem = "Minecraft could not open this world.";
			return;
		}
		ours = true;
		if (pretend) {
			address = "amber-otter-lake.us-east.e4mc.link";
			return;
		}
		try {
			Tunnel.start();
		} catch (ReflectiveOperationException | LinkageError e) {
			Oxygen.LOG.warn("The way out of the world could not be opened", e);
			problem = "This part doesn't work on your computer yet.";
		}
	}

	public static void close(Minecraft mc) {
		IntegratedServer s = mc.getSingleplayerServer();
		if (s != null && s.isPublished()) s.unpublishServer(); // tells everybody
		ours = false;
		address = problem = null;
		WAITING.clear();
		Thread.ofVirtual().start(() -> {
			try {
				Thread.sleep(600); // so that they can still hear it
			} catch (InterruptedException ignored) { }
			if (!ours) Tunnel.stop();
		});
	}

	// ---------------------------------------------------------------- who may come in

	/** Those who come in without asking. */
	static Map<UUID, String> friends() {
		Map<UUID, String> all = new LinkedHashMap<>();
		for (String one : Config.str("together.friends", "").split(";")) {
			int sp = one.indexOf(' ');
			if (sp == 36) all.put(UUID.fromString(one.substring(0, sp)), one.substring(sp + 1));
		}
		return all;
	}

	private static void friends(Map<UUID, String> all) {
		StringBuilder b = new StringBuilder();
		all.forEach((id, name) -> b.append(b.isEmpty() ? "" : ";").append(id).append(' ').append(name));
		Config.set("together.friends", b.isEmpty() ? null : b.toString());
	}

	/** Somebody wants to come into your world. Null lets them in. */
	public static Component knock(NameAndId who) {
		if (!ours || !Config.bool("together.ask", true) || friends().containsKey(who.id())) return null;
		if (TURNED_AWAY.contains(who.id())) return Component.literal("You can't join this world right now.");
		WAITING.put(who.id(), new Guest(who.id(), who.name(), System.currentTimeMillis()));
		return Component.literal(Minecraft.getInstance().getUser().getName() + " " + WAIT + ". Tell them, and try again in a moment.");
	}

	/** Who waits at the door, without those who have given up. */
	public static List<Guest> waiting() {
		long now = System.currentTimeMillis();
		synchronized (WAITING) {
			WAITING.values().removeIf(g -> now - g.last > 120_000);
			return new ArrayList<>(WAITING.values());
		}
	}

	public static void letIn(Guest g) {
		Map<UUID, String> all = friends();
		all.put(g.id, g.name);
		friends(all);
		WAITING.remove(g.id);
	}

	static void turnAway(Guest g) {
		WAITING.remove(g.id);
		TURNED_AWAY.add(g.id);
	}

	/** Out of the world, and they can't come back before it is opened again. */
	static void sendAway(Minecraft mc, UUID id) {
		Map<UUID, String> all = friends();
		all.remove(id);
		friends(all);
		TURNED_AWAY.add(id);
		IntegratedServer s = mc.getSingleplayerServer();
		if (s != null) s.execute(() -> {
			ServerPlayer p = s.getPlayerList().getPlayer(id);
			if (p != null) p.connection.disconnect(Component.literal("You are out of this world for now."));
		});
	}

	/** Everybody has to ask again. */
	static void forget() { friends(Map.of()); }

	/** Over the game: somebody waits, and one key lets them in. */
	public static void draw(Ui ui, Minecraft mc, int sw) {
		if (!ours || mc.gui.screen() != null) return;
		List<Guest> all = waiting();
		if (all.isEmpty()) return;
		Component key = Skin.heavy(Oxygen.letInKey.getTranslatedKeyMessage().getString()), name = Skin.heavy(ui.trimHeavy(all.getFirst().name, 90)), text = Skin.body(" wants to play with you"), act = Skin.body("Let in");
		int kw = Math.max(14, ui.width(key) + 8), w = 26 + ui.width(name) + ui.width(text) + 14 + kw + 5 + ui.width(act) + 10, x = (sw - w) / 2, y = 24, tx = x + 26;
		ui.pane(x, y, w, 22, 1, 0);
		ui.sign(Sign.FRIENDS, x + 14, y + 11, 12, Skin.TEXT);
		ui.text(name, tx, y + 7, Skin.TEXT);
		tx += ui.width(name);
		ui.text(text, tx, y + 7, Skin.TEXT);
		tx += ui.width(text) + 14;
		ui.slab(tx, y + 4, kw, 14, 3, Skin.white(0.16f));
		ui.frame(tx, y + 4, kw, 14, 3, Skin.white(0.3f));
		ui.text(key, tx + (kw - ui.width(key)) / 2, y + 7, Skin.TEXT);
		ui.text(act, tx + kw + 5, y + 7, Skin.SUN);
	}

	public static void tick(Minecraft mc) {
		if (ours) state(mc); // notices when the world or the way out is gone
		while (Oxygen.letInKey.consumeClick()) if (ours && mc.player != null) waiting().stream().findFirst().ifPresent(Together::letIn);
	}

	// ---------------------------------------------------------------- joining somebody else

	/** An address like that on the clipboard, or null. Asked only when the page with the servers opens. */
	static String copied(Minecraft mc) {
		String s = mc.keyboardHandler.getClipboard();
		if (s == null || s.length() > 200) return null;
		s = s.trim().toLowerCase(Locale.ROOT);
		return ADDRESS.matcher(s).matches() ? s : null;
	}

	/** For the tests: as if the service had answered. */
	public static boolean pretend;
}
