package io.github.schoolmcst.oxygen.cosmetics;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.schoolmcst.oxygen.Config;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.CRC32;

/**
 * What somebody wears of OXYGEN's things, and how others get to know it: a small code in a corner of the skin that is on no part of the body.
 * Every game gets everybody's skin anyway, so friends see it on every server, and nobody has to run anything for it. It is written only when
 * you press the button for it ({@link Skins#share}). It holds nothing but the names of the things, and only the ones in our own lists count.
 */
public record Look(String cape, String hat, String pet, String extra, String trail, String aura) {
	public static final Look NONE = new Look("", "", "", "", "", "");

	/** Goes along with a character that is about to be drawn. */
	public static final RenderStateDataKey<Look> KEY = RenderStateDataKey.create(() -> "OXYGEN look");

	public static Look mine() { return new Look(Cosmetics.worn("cape"), Cosmetics.worn("hat"), Cosmetics.worn("pet"), Cosmetics.worn("extra"), Cosmetics.worn("trail"), Cosmetics.worn("aura")); }

	/** The same without what lies on the ground, for small pictures of you. */
	Look bare() { return new Look(cape, hat, pet, extra, trail, ""); }

	// ---------------------------------------------------------------- others

	/** By the picture of the skin. */
	private static final Map<Identifier, Look> SEEN = new ConcurrentHashMap<>();

	/** The game got a skin, or a cape. This is on another thread. */
	public static void found(Identifier picture, NativeImage i) {
		Look l = read(i);
		if (l != null) SEEN.put(picture, l);
	}

	/** What the code in this skin says, or nothing at all. */
	public static Look of(PlayerSkin s) { return SEEN.getOrDefault(s.body().texturePath(), NONE); }

	/** What this one wears: you what you picked, others what their skin says. */
	public static Look of(Avatar who, PlayerSkin s) {
		return who == Minecraft.getInstance().player ? mine() : Config.bool("look.others", true) ? of(s) : NONE;
	}

	// ---------------------------------------------------------------- the code

	/** Corners of a skin that are on no part of the body, 8 wide and 16 high. */
	private static final int[][] FREE = {{56, 16}, {56, 32}};
	private static final byte[] SIGN = {'O', 'X', '1'};

	private String code() {
		StringBuilder b = new StringBuilder();
		String[] keys = {"c", "h", "p", "e", "t", "a"}, values = {cape, hat, pet, extra, trail, aura};
		for (int i = 0; i < keys.length; i++) if (!values[i].isEmpty()) b.append(b.isEmpty() ? "" : ";").append(keys[i]).append('=').append(values[i]);
		return b.toString();
	}

	private static Look decode(String s) {
		Map<String, String> m = new HashMap<>();
		for (String e : s.split(";")) if (e.indexOf('=') > 0) m.put(e.substring(0, e.indexOf('=')), e.substring(e.indexOf('=') + 1));
		return new Look(m.getOrDefault("c", ""), m.getOrDefault("h", ""), m.getOrDefault("p", ""), m.getOrDefault("e", ""), m.getOrDefault("t", ""), m.getOrDefault("a", ""));
	}

	/** Puts the code into a skin of 64 by 64, instead of an older one. False if the skin has a picture of its own in all of the corners. */
	static boolean write(NativeImage i, Look l) {
		clear(i);
		if (l.equals(NONE)) return true;
		byte[] text = l.code().getBytes(StandardCharsets.UTF_8);
		for (int[] at : FREE) {
			int was = i.getPixel(at[0], at[1]);
			boolean free = true;
			for (int n = 0; n < 128 && free; n++) free = same(i.getPixel(at[0] + n % 8, at[1] + n / 8), was);
			if (!free) continue;
			ByteBuffer b = ByteBuffer.allocate(3 * 128).put(SIGN).putInt(was).put((byte) text.length).put(text);
			b.putInt(sum(b.array(), b.position()));
			for (int n = 0; n * 3 < b.position(); n++) i.setPixel(at[0] + n % 8, at[1] + n / 8, 0xFF000000 | (b.get(3 * n) & 255) << 16 | (b.get(3 * n + 1) & 255) << 8 | b.get(3 * n + 2) & 255);
			return true;
		}
		return false;
	}

	/** Where nothing is to be seen, it doesn't matter which color it isn't. */
	private static boolean same(int a, int b) { return a == b || a >>> 24 == 0 && b >>> 24 == 0; }

	/** The corner as it was before. */
	private static void clear(NativeImage i) {
		for (int[] at : FREE) {
			ByteBuffer b = whole(i, at);
			if (b == null) continue;
			int was = b.getInt(3);
			for (int n = 0; n < 128; n++) i.setPixel(at[0] + n % 8, at[1] + n / 8, was);
		}
	}

	static Look read(NativeImage i) {
		if (i.getWidth() != 64 || i.getHeight() != 64) return null;
		for (int[] at : FREE) {
			ByteBuffer b = whole(i, at);
			if (b != null) return decode(new String(b.array(), 8, b.get(7), StandardCharsets.UTF_8));
		}
		return null;
	}

	/** Whether this picture has a code in it. */
	static boolean in(byte[] png) throws IOException {
		try (NativeImage i = NativeImage.read(png)) {
			return read(i) != null;
		}
	}

	/** What is written in this corner, if it is one of our codes and all of it is there. */
	private static ByteBuffer whole(NativeImage i, int[] at) {
		int first = i.getPixel(at[0], at[1]);
		if ((first & 0xFFFFFF) != ('O' << 16 | 'X' << 8 | '1')) return null;
		ByteBuffer b = ByteBuffer.allocate(3 * 128);
		for (int n = 0; n < 128; n++) {
			int p = i.getPixel(at[0] + n % 8, at[1] + n / 8);
			b.put((byte) (p >> 16)).put((byte) (p >> 8)).put((byte) p);
		}
		int end = 8 + b.get(7);
		return end < 8 || b.getInt(end) != sum(b.array(), end) ? null : b;
	}

	private static int sum(byte[] b, int n) {
		CRC32 c = new CRC32();
		c.update(Arrays.copyOf(b, n));
		return (int) c.getValue();
	}
}
