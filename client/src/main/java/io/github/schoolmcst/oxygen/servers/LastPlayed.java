package io.github.schoolmcst.oxygen.servers;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;

import java.time.Duration;
import java.util.function.Consumer;

/** Remembers the last world or server, for the Continue button. */
public final class LastPlayed {
	private LastPlayed() { }

	public record Entry(boolean server, String id, String name, long when) {
		public String detail() {
			Duration ago = Duration.ofMillis(Math.max(0, System.currentTimeMillis() - when));
			String t = ago.toDays() > 1 ? ago.toDays() + " days ago" : ago.toHours() > 23 ? "yesterday" : ago.toHours() > 1 ? ago.toHours() + " hours ago"
					: ago.toMinutes() > 59 ? "an hour ago" : ago.toMinutes() > 1 ? ago.toMinutes() + " minutes ago" : "just now";
			return (server ? "Server" : "World") + ", played " + t;
		}
	}

	public static void joined(Minecraft mc) {
		ServerData s = mc.getCurrentServer();
		Again.joined(s);
		if (s == null || s.isRealm() || s.isLan()) return;
		Config.set("last.server.ip", s.ip);
		Config.set("last.server.name", s.name);
		Config.set("last.server.when", System.currentTimeMillis());
		Config.save();
	}

	public static void find(Minecraft mc, Consumer<Entry> found) {
		String ip = Config.str("last.server.ip", "");
		Entry server = ip.isEmpty() ? null : new Entry(true, ip, Config.str("last.server.name", ip), (long) Config.num("last.server.when", 0));
		found.accept(server);
		try {
			LevelStorageSource src = mc.getLevelSource();
			src.loadLevelSummaries(src.findLevelCandidates()).thenAccept(all -> {
				LevelSummary best = null;
				for (LevelSummary l : all) if (!l.isDisabled() && (best == null || l.getLastPlayed() > best.getLastPlayed())) best = l;
				if (best != null && (server == null || best.getLastPlayed() > server.when)) {
					Entry e = new Entry(false, best.getLevelId(), best.getLevelName(), best.getLastPlayed());
					mc.execute(() -> found.accept(e));
				}
			}).exceptionally(t -> null);
		} catch (Exception e) {
			Oxygen.LOG.debug("No worlds to list", e);
		}
	}

	public static void play(Minecraft mc, Screen back, Entry e) {
		if (e.server) join(mc, back, new ServerData(e.name, e.id, ServerData.Type.OTHER));
		else mc.createWorldOpenFlows().openWorld(e.id, () -> mc.gui.setScreen(back));
	}

	public static void join(Minecraft mc, Screen back, ServerData s) {
		// From inside a world the game leaves it first, so there is no going back to a menu of that world.
		if (mc.level != null) back = new ServersScreen(new TitleScreen());
		Again.tried(s);
		ConnectScreen.startConnecting(back, mc, ServerAddress.parseString(s.ip), s, false, null);
	}
}
