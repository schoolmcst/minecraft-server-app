package io.github.schoolmcst.oxygen.ui;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

/** OXYGEN's colors and lettering. The idea behind the look: a periodic table floating in a sky that follows your clock. */
public final class Skin {
	private Skin() { }

	public static final int INK = 0xFF0A1620;
	public static final int GLASS = 0xE80E1C28;
	public static final int GLASS_UP = 0xF4193042;
	public static final int WELL = 0x99050D14;
	public static final int LINE = 0x30D4E9F4;
	public static final int LINE_UP = 0x70D4E9F4;
	public static final int TEXT = 0xFFF3F8FB;
	public static final int MUTED = 0xFFA3B9C6;

	public static final int CORAL = 0xFFFF6257;
	public static final int SKY = 0xFF7CC8FF;
	public static final int MINT = 0xFF7FE0B0;
	public static final int SUN = 0xFFFFD166;
	public static final int LILAC = 0xFFBBA8FF;
	public static final int SAND = 0xFFE9D6B6;

	public static final int[] ACCENTS = {CORAL, SUN, MINT, SKY, LILAC, 0xFFFF9BD0, SAND, 0xFFE6EEF2};
	public static final String[] ACCENT_NAMES = {"Coral", "Sun", "Mint", "Sky", "Lilac", "Pink", "Sand", "White"};

	private static final FontDescription BODY = new FontDescription.Resource(Oxygen.id("body"));
	private static final FontDescription HEAVY = new FontDescription.Resource(Oxygen.id("heavy"));
	private static final FontDescription SYMBOL = new FontDescription.Resource(Oxygen.id("symbol"));
	private static final FontDescription LOGO = new FontDescription.Resource(Oxygen.id("logo"));

	public static int accent() {
		int i = Config.integer("look.accent", 0);
		return ACCENTS[Math.floorMod(i, ACCENTS.length)];
	}

	private static Component in(String s, FontDescription f) { return Component.literal(s).withStyle(st -> st.withFont(f)); }

	public static Component body(String s) { return in(s, BODY); }

	public static Component heavy(String s) { return in(s, HEAVY); }

	public static Component symbol(String s) { return in(s, SYMBOL); }

	public static Component logo(String s) { return in(s, LOGO); }

	public static int alpha(int color, float a) {
		int base = color >>> 24;
		return (Math.round(base * Math.clamp(a, 0f, 1f)) << 24) | (color & 0xFFFFFF);
	}

	public static int mix(int a, int b, float t) {
		t = Math.clamp(t, 0f, 1f);
		int r = 0;
		for (int s = 0; s <= 24; s += 8) {
			int x = (a >>> s) & 255, y = (b >>> s) & 255;
			r |= (Math.round(x + (y - x) * t) & 255) << s;
		}
		return r;
	}
}
