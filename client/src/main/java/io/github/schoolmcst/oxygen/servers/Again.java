package io.github.schoolmcst.oxygen.servers;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.List;

/** The game's page that says why you are off a server gets two more buttons: try again, or keep trying until the server is back. */
public final class Again {
	private static final int EVERY = 10_000;

	private static ServerData last;
	private static boolean keep;
	private static long next;

	private Again() { }

	/** The server that is being joined. */
	static void tried(ServerData s) { last = s; }

	/** It worked. */
	static void joined(ServerData s) {
		if (s != null) last = s;
		keep = false;
	}

	/** Also the one that the launcher went straight to, when that didn't work. */
	private static ServerData last() {
		if (last != null) return last;
		List<String> args = List.of(FabricLoader.getInstance().getLaunchArguments(true));
		int at = args.indexOf("--quickPlayMultiplayer");
		return at < 0 || at + 1 >= args.size() ? null : new ServerData("Server", args.get(at + 1), ServerData.Type.OTHER);
	}

	public static void add(Minecraft mc, Screen screen) {
		if (!(screen instanceof DisconnectedScreen)) {
			if (!(screen instanceof ConnectScreen)) keep = false; // you went somewhere else
			return;
		}
		List<AbstractWidget> all = Screens.getWidgets(screen);
		for (AbstractWidget w : all) {
			String plain = w instanceof Button ? null : plain(w.getMessage().getString());
			if (plain == null) continue;
			w.setMessage(Component.literal(plain));
			w.setX((screen.width - w.getWidth()) / 2);
		}
		if (last() == null) return;
		boolean asked = all.stream().anyMatch(w -> w.getMessage().getString().contains(Together.WAIT)); // a friend has to say yes first
		if (asked) keep = true;
		AbstractWidget low = null;
		for (AbstractWidget w : all) if (w instanceof Button && (low == null || w.getY() > low.getY())) low = w;
		int wide = 200, x = screen.width / 2 - wide / 2, y = low == null ? screen.height * 2 / 3 : low.getY() + low.getHeight() + 4;
		if (y + 20 > screen.height) return;
		next = Util.getMillis() + (asked ? 4_000 : EVERY);
		all.add(Button.builder(Component.literal("Try again"), b -> go(mc)).bounds(x, y, wide / 2 - 2, 20).build());
		Button on = Button.builder(Component.literal(text()), b -> {
			keep = !keep;
			next = Util.getMillis() + EVERY;
			b.setMessage(Component.literal(text()));
		}).bounds(x + wide / 2 + 2, y, wide / 2 - 2, 20).build();
		all.add(on);
		ScreenEvents.afterTick(screen).register(s -> {
			on.setMessage(Component.literal(text()));
			if (keep && Util.getMillis() >= next) go(mc);
		});
	}

	/** The computer's own words for it say nothing to most people. */
	private static String plain(String s) {
		return s.contains("Connection refused") ? "The server is off right now, or it is just starting." : s.contains("onnection timed out") || s.contains("ConnectTimeout") ? "The server doesn't answer. Maybe it is off." : null;
	}

	private static String text() { return keep ? "Trying in " + Math.max(1, (next - Util.getMillis() + 999) / 1000) : "Keep trying"; }

	private static void go(Minecraft mc) { LastPlayed.join(mc, new ServersScreen(new TitleScreen()), last()); }
}
