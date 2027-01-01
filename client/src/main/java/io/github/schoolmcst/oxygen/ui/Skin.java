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

/** OXYGEN's colors and lettering. The idea behind the look: smooth dark glass in front of a pixel landscape, and the colors of a sunrise for what matters. */
public final class Skin {
	private Skin() { }

	public static final int TEXT = 0xFFFFFFFF;
	public static final int MUTED = 0xBEFFFFFF;
	/** What the glass is tinted with. */
	public static final int NIGHT = 0xFF0A0D1C;
	/** The wood tone of outlines and lettering on bright buttons. */
	private static final int WOOD = 0xFF1C0C12;
	public static final int WARN = 0xFFFFB3A8;

	public static final int CORAL = 0xFFFF6A5E;
	public static final int SKY = 0xFF7CC8FF;
	public static final int MINT = 0xFF5CE08A;
	public static final int SUN = 0xFFFFD166;
	public static final int LILAC = 0xFFBBA8FF;
	public static final int SAND = 0xFFE9D6B6;

	/** Plain colors, for crosshairs, waypoints and the HUD. */
	public static final int[] ACCENTS = {CORAL, SUN, 0xFF7FE8B8, SKY, LILAC, 0xFFFF9BD0, SAND, 0xFFE6EEF2};
	public static final String[] ACCENT_NAMES = {"Coral", "Sun", "Mint", "Sky", "Lilac", "Pink", "Sand", "White"};
	/** The accents of the menus, each from its light to its deep end; textures/gui/gradients.png has them as pictures, in the same order. */
	static final int[][] GRADIENTS = {{0xFFFFC533, 0xFFFF6F5E, 0xFFF0529C}, {0xFFFFF09A, 0xFFFFD23E, 0xFFFF9A3C}, {0xFF9CF7C4, 0xFF3FD6A4, 0xFF2AA0C0}, {0xFF8CE4FF, 0xFF4FB0FF, 0xFF6A7CFF},
			{0xFFE6BEFF, 0xFFAE82FF, 0xFF7C6CFF}, {0xFFFFC6DE, 0xFFFF7FB8, 0xFFD8509E}, {0xFFFFECC8, 0xFFE8C48A, 0xFFC08E5C}, {0xFFFFFFFF, 0xFFDCE6F5, 0xFFA6B6D6}};
	public static final String[] GRADIENT_NAMES = {"Sunrise", "Sun", "Mint", "Sky", "Lilac", "Pink", "Sand", "White"};

	private static final FontDescription[] BODY = font("body"), SMALL = font("small"), HEAVY = font("heavy"), STRONG = font("strong"), TITLE = font("title"), HUD = font("hud");

	/** The lettering of the main menu: r is for texts, m for names, c for the pixel letters on the gold button. The numbers are heights in real pixels; tools/art.py has the same lists. */
	public enum Face {
		TEXT('r', 11, 12, 13, 14, 15, 16, 18, 20, 22, 24, 26, 29, 32, 35, 38, 42, 46, 50, 55, 60, 66, 72, 80),
		MEDIUM('m', 11, 12, 13, 14, 15, 16, 18, 20, 22, 24, 26, 29, 32, 35, 38, 42, 46, 50, 55, 60, 66, 72, 80),
		CHUNKY('c', 10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120);

		final char letter;
		final int[] sizes;

		Face(char letter, int... sizes) {
			this.letter = letter;
			this.sizes = sizes;
		}

		/** The size that comes closest to this many pixels. */
		int rung(float px) {
			int best = sizes[0];
			for (int s : sizes) if (Math.abs(s - px) < Math.abs(best - px)) best = s;
			return best;
		}

		/** The next smaller one, or the same if there is none. */
		int below(int rung) {
			int best = sizes[0];
			for (int s : sizes) if (s < rung) best = s;
			return best;
		}
	}

	private static Font typing, menus;
	private static float zoom = 1;

	/** Every kind of lettering exists once per GUI scale: letters are only sharp when they were drawn for exactly that size. */
	private static FontDescription[] font(String name) {
		FontDescription[] f = new FontDescription[8];
		for (int i = 0; i < f.length; i++) f[i] = new FontDescription.Resource(Oxygen.id(name + (i + 1)));
		return f;
	}

	private static FontDescription sharp(FontDescription[] f) { return f[Math.clamp(Math.round(Minecraft.getInstance().getWindow().getGuiScale() * zoom), 1, f.length) - 1]; }

	/** Lettering from here on is drawn this much larger, so take a finer one. Set it back to 1 afterwards. */
	public static void zoom(float z) { zoom = z; }

	// ---------------------------------------------------------------- colors

	/** What was picked for something: one of the plain colors, or after them one of your own. */
	public static int picked(String key, int def) {
		int i = Config.integer(key, def);
		return i == ACCENTS.length ? own(Config.num(key + ".hue", 0.52), Config.num(key + ".tone", 0.5)) : ACCENTS[Math.floorMod(i, ACCENTS.length)];
	}

	/** Any color: {@code hue} goes once around the circle, {@code tone} from white over the full color to black. tools/outline.py has the same. */
	public static int own(double hue, double tone) {
		int c = 0xFF000000 | java.awt.Color.HSBtoRGB((float) hue, 0.78f, 1f);
		return tone < 0.5 ? mix(0xFFFFFFFF, c, (float) (tone * 2)) : mix(c, 0xFF000000, (float) (tone * 2 - 1));
	}

	/** What the accent of the menus is called. */
	public static String accentName() { return GRADIENT_NAMES[gradient()]; }

	static int gradient() { return Math.floorMod(Config.integer("look.accent", 0), GRADIENTS.length); }

	/** The accent color somewhere between its light end (0) and its deep end (1). */
	public static int accent(float t) {
		int[] g = GRADIENTS[gradient()];
		return t < 0.5f ? mix(g[0], g[1], t * 2) : mix(g[1], g[2], t * 2 - 1);
	}

	/** One end of another accent: 0 is the light one, 1 the deep one. */
	public static int end(int gradient, int which) { return GRADIENTS[gradient][which * 2]; }

	/** One color where there is no room for all of them. */
	public static int accent() { return accent(0.38f); }

	/** Lettering and signs on a bright button. */
	public static int ink() { return mix(accent(0), WOOD, 0.80f); }

	static int rim() { return mix(accent(0), WOOD, 0.86f); }

	// ---------------------------------------------------------------- lettering

	private static Component in(String s, FontDescription[] f) {
		FontDescription d = sharp(f);
		return Component.literal(s).withStyle(st -> st.withFont(d));
	}

	public static Component body(String s) { return in(s, BODY); }

	public static Component small(String s) { return in(s, SMALL); }

	/** Names and buttons. */
	public static Component heavy(String s) { return in(s, HEAVY); }

	/** Headings. */
	public static Component title(String s) { return in(s, TITLE); }

	/** What stands on the game's own screen: pixel letters, like the rest of what the game shows there. */
	public static Component hud(String s) { return in(s, HUD); }

	/** Whether the pixel letters for the gold button have all of these. */
	private static boolean chunky(String s) { return s.chars().allMatch(c -> c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || " .,!?-+':/()&%\u2019".indexOf(c) >= 0); }

	static Component large(String s, Face face, int rung) {
		FontDescription d = new FontDescription.Resource(Oxygen.id("" + face.letter + rung));
		return Component.literal(s).withStyle(st -> st.withFont(d));
	}

	/** Whether this lettering has all of these letters. */
	static boolean has(Face face, String s) {
		return switch (face) {
			case CHUNKY -> chunky(s);
			case TEXT, MEDIUM -> s.chars().allMatch(c -> c >= 0x20 && c < 0x7F || c >= 0xA0 && c < 0x17F && c != 0x138 || "\u2013\u2014\u2018\u2019\u201C\u201D\u2022\u2026".indexOf(c) >= 0);
		};
	}

	/** The game's own lettering tool, but writing like the rest of OXYGEN. For text boxes, which measure and draw by themselves. */
	public static Font typing() { return typing == null ? typing = like(BODY) : typing; }

	/** Bold letters for the game's own menus. */
	static FontDescription strong() { return sharp(STRONG); }

	/** The same for the game's own menus, see {@link Letters}. */
	public static Font menus() { return menus == null ? menus = like(HEAVY) : menus; }

	private static Font like(FontDescription[] f) {
		Font.Provider real = ((FontAccessor) Minecraft.getInstance().font).oxygen$provider();
		return new Font(new Font.Provider() {
			@Override
			public GlyphSource glyphs(FontDescription d) { return real.glyphs(d.equals(FontDescription.DEFAULT) ? sharp(f) : d); }

			@Override
			public EffectGlyph effect() { return real.effect(); }
		});
	}

	public static int white(float a) { return alpha(0xFFFFFFFF, a); }

	public static int night(float a) { return alpha(NIGHT, a); }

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
