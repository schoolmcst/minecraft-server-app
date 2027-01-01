package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import net.minecraft.client.Minecraft;

/** Eight messages that you send with the wheel instead of typing them. */
public final class Quick {
	private Quick() { }

	public static final int COUNT = 8;
	private static final String[] FIRST = {"gg", "Hello!", "Thanks!", "Wait for me", "Come here", "Help!", "Nice!", "On my way"};

	public static String get(int i) { return Config.str("f.quick." + i, FIRST[i]); }

	public static void set(int i, String s) { Config.set("f.quick." + i, s); }

	/** As if you had typed it into the chat. */
	public static void send(Minecraft mc, int i) {
		String s = get(i).strip();
		if (s.isEmpty() || mc.getConnection() == null) return;
		if (s.length() > 256) s = s.substring(0, 256);
		if (s.startsWith("/")) mc.getConnection().sendCommand(s.substring(1));
		else mc.getConnection().sendChat(s);
	}
}
