package io.github.schoolmcst.oxygen.ui;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.mixin.FontAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

/** OXYGEN's colors and lettering. The idea behind the look: panes of clear glass in front of islands in the sky, in the light of your own time of day. */
public final class Skin {
	private Skin() { }

	/** Lettering on white. */
	public static final int INK = 0xFF0B2743;
	public static final int TEXT = 0xFFFFFFFF;
	public static final int MUTED = 0xB8FFFFFF;
	/** What darkens glass over a world, where anything could be behind it. */
	public static final int NAVY = 0xFF081C34;
	public static final int WARN = 0xFFFFC2BC;

	public static final int CORAL = 0xFFFF6A5E;
	public static final int SKY = 0xFF7CC8FF;
	public static final int MINT = 0xFF7FE8B8;
	public static final int SUN = 0xFFFFD166;
	public static final int LILAC = 0xFFBBA8FF;
	public static final int SAND = 0xFFE9D6B6;

	public static final int[] ACCENTS = {CORAL, SUN, MINT, SKY, LILAC, 0xFFFF9BD0, SAND, 0xFFE6EEF2};
	public static final String[] ACCENT_NAMES = {"Coral", "Sun", "Mint", "Sky", "Lilac", "Pink", "Sand", "White"};

	private static final FontDescription[] BODY = font("body"), SMALL = font("small"), HEAVY = font("heavy"), TITLE = font("title");
	/** Lettering of the main menu, named after its height in real pixels; tools/art.py has the same list. */
	private static final int[] LADDER = {11, 12, 13, 14, 15, 16, 18, 20, 22, 24, 26, 29, 32, 35, 38, 42, 46, 50, 55, 60, 66, 72, 80, 88, 96, 106, 116, 128, 140};
	private static final int PLAIN_MOST = 80;
	private static Font typing;
	private static float zoom = 1;

	/** Every kind of lettering exists once per GUI scale: letters are only smooth when they were drawn for exactly that size. */
	private static FontDescription[] font(String name) {
		FontDescription[] f = new FontDescription[8];
		for (int i = 0; i < f.length; i++) f[i] = new FontDescription.Resource(Oxygen.id(name + (i + 1)));
		return f;
	}

	private static FontDescription sharp(FontDescription[] f) { return f[Math.clamp(Math.round(Minecraft.getInstance().getWindow().getGuiScale() * zoom), 1, f.length) - 1]; }

	/** Lettering from here on is drawn this much larger, so take a finer one. Set it back to 1 afterwards. */
	public static void zoom(float z) { zoom = z; }

	public static int accent() {
		int i = Config.integer("look.accent", 0);
		return ACCENTS[Math.floorMod(i, ACCENTS.length)];
	}

	private static Component in(String s, FontDescription[] f) {
		FontDescription d = sharp(f);
		return Component.literal(s).withStyle(st -> st.withFont(d));
	}

	public static Component body(String s) { return in(s, BODY); }

	public static Component small(String s) { return in(s, SMALL); }

	/** Names and buttons. */
	public static Component heavy(String s) { return in(s, HEAVY); }

	public static Component title(String s) { return in(s, TITLE); }

	/** The size on the ladder that comes closest to this many pixels. */
	static int rung(float px, boolean bold) {
		int best = LADDER[0];
		for (int s : LADDER) if ((bold || s <= PLAIN_MOST) && Math.abs(s - px) < Math.abs(best - px)) best = s;
		return best;
	}

	/** Lettering that is exactly this many real pixels high; the size has to come from {@link #rung}. */
	static Component large(String s, int rung, boolean bold) {
		FontDescription d = new FontDescription.Resource(Oxygen.id((bold ? "m" : "r") + rung));
		return Component.literal(s).withStyle(st -> st.withFont(d));
	}

	/** Whether the large lettering has all of these letters. */
	static boolean latin(String s) { return s.chars().allMatch(c -> c >= 0x20 && c < 0x180 || c == 0x2013 || c == 0x2014 || c == 0x2018 || c == 0x2019 || c == 0x201C || c == 0x201D || c == 0x2022 || c == 0x2026); }

	/** The game's own lettering tool, but writing like the rest of OXYGEN. For text boxes, which measure and draw by themselves. */
	public static Font typing() {
		if (typing == null) {
			Font.Provider real = ((FontAccessor) Minecraft.getInstance().font).oxygen$provider();
			typing = new Font(new Font.Provider() {
				@Override
				public GlyphSource glyphs(FontDescription d) { return real.glyphs(d.equals(FontDescription.DEFAULT) ? sharp(BODY) : d); }

				@Override
				public EffectGlyph effect() { return real.effect(); }
			});
		}
		return typing;
	}

	public static int white(float a) { return alpha(0xFFFFFFFF, a); }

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
