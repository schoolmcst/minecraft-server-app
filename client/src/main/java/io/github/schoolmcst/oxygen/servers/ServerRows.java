package io.github.schoolmcst.oxygen.servers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.server.network.EventLoopGroupHolder;

import java.util.ArrayList;
import java.util.List;

/** Your own servers first, then the ones you saved, and who is on. The servers page and the main menu both show them. */
public final class ServerRows {
	public static final class Row {
		public final ServerData data;
		/** Set when the server was made with the Minecraft Server app on this PC. */
		public final LocalServers.Local local;
		volatile int state; // 0 not asked, 1 asking, 2 on, 3 off

		Row(ServerData data, LocalServers.Local local) {
			this.data = data;
			this.local = local;
		}

		public boolean on() { return state == 2 || data.players != null; }

		public boolean off() { return !on() && state == 3; }
	}

	/** Goes up when a server is added or removed, so that other lists know that they are old. */
	private static int changes;

	/** Only for the picture tests: these in place of the real ones. */
	public static List<ServerData> pretend;

	public final List<Row> rows = new ArrayList<>();
	private final ServerStatusPinger pinger = new ServerStatusPinger();
	private ServerList saved;
	private int seen = -1;
	private long loaded;

	/** Reads the list again and asks the first {@code most} servers who is on. */
	void load(int most) {
		Minecraft mc = Minecraft.getInstance();
		seen = changes;
		loaded = System.nanoTime();
		rows.clear();
		if (pretend != null) {
			for (ServerData d : pretend) {
				Row r = new Row(d, null);
				r.state = d.players == null ? 3 : 2;
				rows.add(r);
			}
			return;
		}
		for (LocalServers.Local l : LocalServers.list()) rows.add(new Row(new ServerData(l.name(), l.address(), ServerData.Type.OTHER), l));
		saved = new ServerList(mc);
		saved.load();
		for (int i = 0; i < saved.size(); i++) rows.add(new Row(saved.get(i), null));
		for (int i = 0; i < Math.min(most, rows.size()); i++) ask(rows.get(i));
	}

	/** The same, but only if the list has changed or is more than a minute old. */
	public void keep(int most) { if (seen != changes || System.nanoTime() - loaded > 60_000_000_000L) load(most); }

	/** Lists that are kept read themselves again. */
	public static void changed() { changes++; }

	void add(ServerData s) {
		saved.add(s, false);
		saved.save();
		changes++;
	}

	void remove(Row r) {
		saved.remove(r.data);
		saved.save();
		rows.remove(r);
		changes++;
	}

	private void ask(Row r) {
		r.state = 1;
		Thread t = new Thread(() -> {
			try {
				pinger.pingServer(r.data, () -> { }, () -> r.state = 2, EventLoopGroupHolder.remote(false));
				Thread.sleep(7000);
				if (r.state == 1) r.state = r.data.players != null ? 2 : 3;
			} catch (Exception e) {
				r.state = 3;
			}
		}, "OXYGEN server check");
		t.setDaemon(true);
		t.start();
	}

	/** About twenty times a second while somebody looks at them. */
	public void tick() { pinger.tick(); }

	public void close() { pinger.removeAll(); }
}
