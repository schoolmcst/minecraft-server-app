package io.github.schoolmcst.oxygen.features;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.world.item.component.ResolvableProfile;

/** Whose face goes in front of a line in the chat: of the player whose name comes first in it. Servers write their lines in all kinds of ways. */
public final class Faces {
	private Faces() { }

	/** The face and a space, or null. */
	public static Component of(Component line) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null) return null;
		String s = line.getString();
		if (s.length() > 90) s = s.substring(0, 90); // further back it is only talked about
		PlayerInfo who = null;
		int first = Integer.MAX_VALUE;
		for (PlayerInfo p : mc.getConnection().getListedOnlinePlayers()) {
			String name = p.getProfile().name();
			int at = find(s, name);
			if (at < 0 || at > first || at == first && who != null && name.length() <= who.getProfile().name().length()) continue;
			first = at;
			who = p;
		}
		return who == null ? null : Component.object(new PlayerSprite(ResolvableProfile.createResolved(who.getProfile()), true)).append(Component.literal(" "));
	}

	/** Where this name stands as a word of its own. */
	private static int find(String s, String name) {
		if (name.length() < 2) return -1;
		for (int at = s.indexOf(name); at >= 0; at = s.indexOf(name, at + 1)) {
			int end = at + name.length();
			if ((at == 0 || !letter(s.charAt(at - 1))) && (end == s.length() || !letter(s.charAt(end)))) return at;
		}
		return -1;
	}

	private static boolean letter(char c) { return Character.isLetterOrDigit(c) || c == '_'; }
}
