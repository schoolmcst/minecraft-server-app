package io.github.schoolmcst.oxygen.ui;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.Tell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;
import java.util.function.Function;

/**
 * A small drawing-and-clicking helper. A screen draws itself every frame through this class; whatever can be clicked
 * registers itself while being drawn, and clicks and keys are then sent to it. Everything is drawn in squares: slabs with
 * stepped corners, lines one square thick, and signs from tools/signs.py.
 */
public final class Ui {
	public enum Kind { PRIMARY, GLASS, GHOST, DANGER }

	private record Zone(String id, int x, int y, int w, int h, Runnable click, Runnable altClick, DoubleConsumer drag) {
		boolean has(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
	}

	public GuiGraphicsExtractor g;
	public final Font font = Minecraft.getInstance().font;
	public int mx, my;
	/** How large one unit of this menu is in the game's scaled pixels. Only the main menu has its own units. */
	public float scale = 1;
	private int clipX0 = Integer.MIN_VALUE, clipY0, clipX1, clipY1;
	private boolean clipped;
	private boolean blocked;

	private List<Zone> zones = new ArrayList<>();
	private List<Zone> building = new ArrayList<>();
	private Zone dragging;
	private String focus;
	private String tip;
	private final Map<String, Float> anims = new HashMap<>();
	private final Map<String, Float> scrolls = new HashMap<>();
	private record Scroller(String id, int x, int y, int w, int h, int max) { }
	private List<Scroller> scrollers = new ArrayList<>();
	private List<Scroller> buildingScrollers = new ArrayList<>();
	private long last = System.nanoTime();
	private float dt;

	// ---------------------------------------------------------------- frame

	public void begin(GuiGraphicsExtractor graphics) {
		g = graphics;
		mx = (int) Math.floor(g.mouseX() / scale);
		my = (int) Math.floor(g.mouseY() / scale);
		long now = System.nanoTime();
		dt = Math.min(0.1f, (now - last) / 1e9f);
		last = now;
		building = new ArrayList<>();
		buildingScrollers = new ArrayList<>();
		tip = null;
		blocked = false;
	}

	public void end(int width, int height) {
		zones = building;
		if (Tell.ON) Tell.shown = this;
		scrollers = buildingScrollers;
		if (tip != null) {
			Component c = Skin.small(tip);
			int w = font.width(c) + 14, h = 15;
			int x = Math.min(mx + 9, width - w - 3), y = my + 14 + h > height ? my - h - 5 : my + 14;
			g.nextStratum();
			slab(x, y, w, h, Skin.night(0.94f));
			frame(x, y, w, h, Skin.white(0.34f));
			g.text(font, c, x + 7, y + 4, Skin.TEXT, false);
		}
	}

	/** Everything drawn so far stops reacting: used under a dialog. */
	public void block() {
		building.clear();
		buildingScrollers.clear();
		tip = null;
	}

	/** Eases toward 1 while on, toward 0 while off. */
	public float anim(String id, boolean on, float speed) {
		float v = anims.getOrDefault(id, on ? 1f : 0f), to = on ? 1f : 0f;
		v += (to - v) * (1 - (float) Math.exp(-speed * dt));
		if (Math.abs(to - v) < 0.004f) v = to;
		anims.put(id, v);
		return v;
	}

	public boolean hover(int x, int y, int w, int h) {
		if (blocked || dragging != null) return false;
		if (clipped && (mx < clipX0 || mx >= clipX1 || my < clipY0 || my >= clipY1)) return false;
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	public boolean focused(String id) { return id.equals(focus); }

	public void tip(String text) { tip = text; }

	public void zone(String id, int x, int y, int w, int h, Runnable click) { zone(id, x, y, w, h, click, null); }

	public void zone(String id, int x, int y, int w, int h, Runnable click, Runnable alt) {
		if (clipped) {
			int x1 = Math.min(x + w, clipX1), y1 = Math.min(y + h, clipY1);
			x = Math.max(x, clipX0);
			y = Math.max(y, clipY0);
			w = x1 - x;
			h = y1 - y;
			if (w <= 0 || h <= 0) return;
		}
		building.add(new Zone(id, x, y, w, h, click, alt, null));
		if (hover(x, y, w, h)) g.requestCursor(CursorTypes.POINTING_HAND);
	}

	// ---------------------------------------------------------------- shapes

	private static final Identifier SIGNS = Oxygen.id("textures/gui/signs.png"), WORDMARK = Oxygen.id("textures/gui/wordmark.png"), GRADIENTS = Oxygen.id("textures/gui/gradients.png");
	private static final int WORDMARK_W = 96, WORDMARK_H = 27;

	/** The shape being drawn, in real pixels, and how large one square of the drawing is. */
	private int x0, y0, x1, y1, d;

	private static float dots() { return Minecraft.getInstance().getWindow().getGuiScale(); }

	/** From here to {@link #close} one unit is one real pixel, so that every line is exactly as thick as every other. */
	private void open(float x, float y, float w, float h) {
		float dots = dots(), k = g.pose().m00() * dots, ox = g.pose().m20() * dots, oy = g.pose().m21() * dots;
		x0 = Math.round(x * k + ox);
		y0 = Math.round(y * k + oy);
		x1 = Math.round((x + w) * k + ox);
		y1 = Math.round((y + h) * k + oy);
		d = Math.max(1, Math.round(k));
		g.pose().pushMatrix();
		g.pose().identity().scale(1 / dots, 1 / dots);
	}

	private void close() { g.pose().popMatrix(); }

	/** How many steps the corners have. */
	private int steps() {
		int small = Math.min(x1 - x0, y1 - y0);
		return small >= 13 * d ? 2 : small >= 6 * d ? 1 : 0;
	}

	private void rect(int ax, int ay, int bx, int by, int color) { if (bx > ax && by > ay && color >>> 24 != 0) g.fill(ax, ay, bx, by, color); }

	/** The same in the colors of the accent, which run from the left end of the shape to its right end. */
	private void glow(int ax, int ay, int bx, int by, float a) {
		if (bx > ax && by > ay && a > 0.004f) g.blit(GuiPipeline.TEXTURED, GRADIENTS, ax, ay, ax - x0, Skin.gradient(), bx - ax, by - ay, bx - ax, 1, x1 - x0, Skin.GRADIENTS.length, Skin.white(a));
	}

	private void body(int n, int color, float glow) {
		for (int i = 0; i <= n; i++) {
			int in = (n - i) * d, a = y0 + i * d, b = y1 - i * d;
			if (i < n) {
				if (glow > 0) {
					glow(x0 + in, a, x1 - in, a + d, glow);
					glow(x0 + in, b - d, x1 - in, b, glow);
				} else {
					rect(x0 + in, a, x1 - in, a + d, color);
					rect(x0 + in, b - d, x1 - in, b, color);
				}
			} else if (glow > 0) glow(x0, a, x1, b, glow);
			else rect(x0, a, x1, b, color);
		}
	}

	private void line(int n, int color, float glow) {
		int l = glow > 0 ? Skin.alpha(Skin.accent(0f), glow) : color, r = glow > 0 ? Skin.alpha(Skin.accent(1f), glow) : color, in = n * d;
		if (glow > 0) {
			glow(x0 + in, y0, x1 - in, y0 + d, glow);
			glow(x0 + in, y1 - d, x1 - in, y1, glow);
		} else {
			rect(x0 + in, y0, x1 - in, y0 + d, color);
			rect(x0 + in, y1 - d, x1 - in, y1, color);
		}
		int side = Math.max(in, d);
		rect(x0, y0 + side, x0 + d, y1 - side, l);
		rect(x1 - d, y0 + side, x1, y1 - side, r);
		if (n < 2) return;
		rect(x0 + d, y0 + d, x0 + 2 * d, y0 + 2 * d, l);
		rect(x0 + d, y1 - 2 * d, x0 + 2 * d, y1 - d, l);
		rect(x1 - 2 * d, y0 + d, x1 - d, y0 + 2 * d, r);
		rect(x1 - 2 * d, y1 - 2 * d, x1 - d, y1 - d, r);
	}

	public void fill(int x, int y, int w, int h, int color) { g.fill(x, y, x + w, y + h, color); }

	/** A flat shape with stepped corners. */
	public void slab(float x, float y, float w, float h, int color) {
		open(x, y, w, h);
		body(steps(), color, 0);
		close();
	}

	/** Only its outline. */
	public void frame(float x, float y, float w, float h, int color) {
		open(x, y, w, h);
		line(steps(), color, 0);
		close();
	}

	/** A shape in the accent colors, see-through, with a solid outline: what is chosen, or under the mouse. */
	public void lit(float x, float y, float w, float h, float fill, float outline) {
		if (fill <= 0.004f && outline <= 0.004f) return;
		open(x, y, w, h);
		int n = steps();
		if (fill > 0.004f) body(n, 0, fill);
		if (outline > 0.004f) line(n, 0, outline);
		close();
	}

	/** What a page is on: like a pane, but darker, so that lists on it are easy to read. */
	public void page(float x, float y, float w, float h) {
		slab(x, y, w, h, Skin.night(0.55f));
		pane(x, y, w, h, 1f, 0f);
	}

	/** A dark slab with a thin light line. {@code a} is how much of it is there while it fades in, {@code lit} how far the mouse has lit it. */
	public void pane(float x, float y, float w, float h, float a, float lit) {
		if (a <= 0.01f) return;
		open(x, y, w, h);
		int n = steps();
		rect(x0 + n * d, y1, x1 - n * d, y1 + 2 * d, Skin.alpha(0x5A04060F, a));
		body(n, Skin.night(0.68f * a), 0);
		if (lit > 0.01f) body(n, 0, 0.30f * lit * a);
		rect(x0 + n * d, y0 + d, x1 - n * d, y0 + 2 * d, Skin.white(0.07f * a));
		line(n, Skin.white(0.22f * a * (1 - lit)), 0);
		if (lit > 0.01f) line(n, 0, lit * a);
		close();
	}

	/** A bright, solid button with a thick lower edge, for the one thing most people want. {@code lit} is how far the mouse has lit it. */
	public void bright(float x, float y, float w, float h, float a, float lit) {
		open(x, y, w, h);
		int n = steps(), edge = y1 - y0 >= 24 * d ? 3 : 2, in = Math.max(0, n - 1);
		int face = Skin.mix(Skin.accent(0f), 0xFFFFFFFF, 0.22f * lit), low = Skin.mix(Skin.accent(0.14f), Skin.rim(), 0.24f);
		rect(x0 + n * d, y1, x1 - n * d, y1 + 2 * d, Skin.alpha(0x7004060F, a));
		body(n, Skin.alpha(Skin.rim(), a), 0);
		x0 += d;
		y0 += d;
		x1 -= d;
		y1 -= d;
		body(in, Skin.alpha(face, a), 0);
		rect(x0 + in * d, y0, x1 - in * d, y0 + d, Skin.alpha(Skin.mix(face, 0xFFFFFFFF, 0.62f), a));
		rect(x0, y1 - edge * d, x1, y1 - in * d, Skin.alpha(low, a));
		if (in > 0) rect(x0 + in * d, y1 - in * d, x1 - in * d, y1, Skin.alpha(low, a));
		close();
	}

	/** A pane that lies on top of another one. */
	public void dialog(int x, int y, int w, int h) {
		g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x96060812);
		slab(x, y, w, h, Skin.night(0.86f));
		pane(x, y, w, h, 1f, 0f);
	}

	/** An area inside a pane; it brightens under the mouse. */
	public void card(String id, float x, float y, float w, float h) {
		float t = anim("k:" + id, hover((int) x, (int) y, (int) w, (int) h), 16);
		open(x, y, w, h);
		int n = steps();
		body(n, Skin.white(0.055f + 0.05f * t), 0);
		line(n, Skin.white(0.13f + 0.20f * t), 0);
		close();
	}

	/** The frame of a text box, and what goes into it while it is empty. */
	public void field(EditBox box, int x, int y, int w, int h) {
		boolean typing = box.isFocused();
		slab(x, y, w, h, Skin.night(0.55f));
		if (typing) lit(x, y, w, h, 0.12f, 1f);
		else frame(x, y, w, h, Skin.white(0.24f));
		if (box.getValue().isEmpty()) // still there while the box waits for the first letter, next to the typing mark
			text(trim(box.getMessage().getString(), box.getWidth() - 7), box.getX() + (typing ? 7 : 0), box.getY(), Skin.white(typing ? 0.42f : 0.60f));
	}

	/** Shows where the Tab key is. */
	public void focus(String id, float x, float y, float w, float h) { if (focused(id)) frame(x - 2, y - 2, w + 4, h + 4, Skin.TEXT); }

	public void bar(int x, int y, int w, int h, double part) {
		slab(x, y, w, h, Skin.night(0.60f));
		frame(x, y, w, h, Skin.white(0.24f));
		int full = (int) Math.round((w - 2) * Math.clamp(part, 0, 1));
		if (full > 0) lit(x + 1, y + 1, full, h - 2, 1f, 0f);
	}

	/** The name. {@code size} is how large one of its pixels should be, x, y is where the O begins. Returns how large it became. */
	public float wordmark(float x, float y, float size, float a) {
		float dots = dots(), k = g.pose().m00() * dots;
		int n = Math.max(1, Math.round(size * k)), px = Math.round(x * k + g.pose().m20() * dots) - 4 * n, py = Math.round(y * k + g.pose().m21() * dots) - 4 * n;
		g.pose().pushMatrix();
		g.pose().identity().scale(1 / dots, 1 / dots);
		image(WORDMARK, px, py, WORDMARK_W * n, WORDMARK_H * n, Skin.white(a));
		g.pose().popMatrix();
		return n / k;
	}

	/** A sign with its middle at cx, cy, about {@code size} large. */
	public void sign(Sign s, float cx, float cy, float size, int color) {
		squares(SIGNS, cx, cy, size, s.ordinal() % Sign.ROW * Sign.FIELD, s.ordinal() / Sign.ROW * Sign.FIELD, s.size, Sign.ROW * Sign.FIELD, Sign.ROWS * Sign.FIELD, color);
	}

	/** A square part of a pixel picture with its middle at cx, cy. It becomes about {@code size} large: its pixels stay whole ones. */
	public void squares(Identifier tex, float cx, float cy, float size, int u, int v, int part, int tw, int th, int color) {
		if (color >>> 24 == 0) return;
		float dots = dots(), k = g.pose().m00() * dots;
		int w = part * Math.max(1, Math.round(size * k / part));
		int px = Math.round(cx * k + g.pose().m20() * dots - w / 2f), py = Math.round(cy * k + g.pose().m21() * dots - w / 2f);
		g.pose().pushMatrix();
		g.pose().identity().scale(1 / dots, 1 / dots);
		image(tex, px, py, w, w, u, v, part, part, tw, th, color);
		g.pose().popMatrix();
	}

	/** The same with a hard shadow below. */
	public void signOnSky(Sign s, float cx, float cy, float size, int color) {
		sign(s, cx, cy + size / s.size, size, Skin.alpha(0x9004060F, (color >>> 24) / 255f));
		sign(s, cx, cy, size, color);
	}

	public void image(Identifier tex, int x, int y, int w, int h, int color) {
		g.blit(GuiPipeline.TEXTURED, tex, x, y, 0f, 0f, w, h, 1, 1, 1, 1, color);
	}

	/** Part of a picture, given in the picture's own pixels. */
	public void image(Identifier tex, int x, int y, int w, int h, float u, float v, int uw, int vh, int tw, int th, int color) {
		g.blit(GuiPipeline.TEXTURED, tex, x, y, u, v, w, h, uw, vh, tw, th, color);
	}

	// ---------------------------------------------------------------- lettering

	/**
	 * Lettering of any size, drawn dot for dot on the screen so that it is always sharp. {@code base} is the line it stands
	 * on; {@code side} is 0 when x is its left end, 0.5 for the middle and 1 for the right end. It gets smaller, and in the end
	 * shorter, until it is not wider than {@code most}. Returns how wide it is.
	 */
	public float large(String s, float x, float base, float size, Skin.Face face, int color, float side, float most) { return large(s, x, base, size, face, color, side, most, true); }

	private float large(String s, float x, float base, float size, Skin.Face face, int color, float side, float most, boolean smaller) {
		float dots = dots(), one = g.pose().m00() * dots; // real pixels in one unit
		if (face == Skin.Face.CHUNKY && !Skin.has(face, s)) face = Skin.Face.PIXEL;
		if (!Skin.has(face, s)) { // other alphabets: the game's own letters, enlarged
			Component c = Skin.heavy(s);
			float k = size / (face == Skin.Face.TEXT ? 8f : 10f), w = font.width(c) * k;
			if (w > most) {
				k *= Math.max(0.7f, most / w);
				c = Skin.heavy(trim(s, (int) (most / k), Skin::heavy));
				w = font.width(c) * k;
			}
			g.pose().pushMatrix();
			g.pose().translate(x - w * side, base - 7 * k);
			g.pose().scale(k, k);
			g.text(font, c, 0, 0, color, false);
			g.pose().popMatrix();
			return w;
		}
		int rung = face.rung(size * one), width = Math.round(most * one);
		Component c = Skin.large(s, face, rung);
		while (smaller && font.width(c) > width && face.below(rung) != rung && rung > size * one * 0.72f) c = Skin.large(s, face, rung = face.below(rung));
		for (int n = s.length() - 1; n > 0 && font.width(c) > width; n--) c = Skin.large(s.substring(0, n).stripTrailing() + "…", face, rung);
		int w = font.width(c);
		int px = Math.round(x * one + g.pose().m20() * dots - w * side), py = Math.round(base * one + g.pose().m21() * dots);
		if (color >>> 24 > 3) {
			g.pose().pushMatrix();
			g.pose().identity().scale(1 / dots, 1 / dots);
			g.pose().translate(px, py - 7); // the game puts the line 7 below the top
			g.text(font, c, 0, 0, color, false);
			g.pose().popMatrix();
		}
		return w / one;
	}

	public float large(String s, float x, float base, float size, Skin.Face face, int color, float side) { return large(s, x, base, size, face, color, side, 9999); }

	/** The largest size, up to this one, at which all of these are narrow enough. For names in a row, which should look alike. */
	public float same(List<String> names, float size, Skin.Face face, float most) {
		float one = g.pose().m00() * dots();
		int rung = face.rung(size * one), least = Math.round(rung * 0.6f);
		for (String s : names) while (rung > least && face.below(rung) != rung && large(s, 0, 0, rung / one, face, 0, 0, 9999, false) > most) rung = face.below(rung);
		return rung / one;
	}

	/** Lettering in a size from {@link #same}: it gets shorter if it is too wide, but not smaller. */
	public void largeSame(String s, float x, float base, float size, Skin.Face face, int color, float most) { large(s, x, base, size, face, color, 0, most, false); }

	/** The same with a hard shadow, for lettering that stands in the landscape. */
	public float largeOnSky(String s, float x, float base, float size, Skin.Face face, int color, float side, float most) {
		large(s, x, base + size * 0.10f, size, face, Skin.alpha(0xA004060F, (color >>> 24) / 255f), side, most);
		return large(s, x, base, size, face, color, side, most);
	}

	public int width(Component c) { return font.width(c); }

	public void text(Component c, int x, int y, int color) { g.text(font, c, x, y, color, false); }

	public void text(String s, int x, int y, int color) { text(Skin.body(s), x, y, color); }

	public void small(String s, int x, int y, int color) { text(Skin.small(s), x, y, color); }

	public void heavy(String s, int x, int y, int color) { text(Skin.heavy(s), x, y, color); }

	public void center(Component c, int cx, int y, int color) { text(c, cx - font.width(c) / 2, y, color); }

	public void right(Component c, int x1, int y, int color) { text(c, x1 - font.width(c), y, color); }

	public String trim(String s, int width) { return trim(s, width, Skin::body); }

	public String trimSmall(String s, int width) { return trim(s, width, Skin::small); }

	public String trimHeavy(String s, int width) { return trim(s, width, Skin::heavy); }

	private String trim(String s, int width, Function<String, Component> as) {
		if (font.width(as.apply(s)) <= width) return s;
		int lo = 0, hi = s.length();
		while (lo < hi) {
			int mid = (lo + hi + 1) / 2;
			if (font.width(as.apply(s.substring(0, mid) + "…")) <= width) lo = mid;
			else hi = mid - 1;
		}
		return s.substring(0, lo).stripTrailing() + "…";
	}

	/** Wrapped text; returns the height it took. */
	public int wrap(String s, int x, int y, int w, int color, int maxLines) {
		List<FormattedCharSequence> lines = font.split(Skin.small(s), Math.max(20, w));
		int n = Math.min(maxLines, lines.size());
		for (int i = 0; i < n; i++) g.text(font, lines.get(i), x, y + i * 11, color, false);
		return n * 11;
	}

	// ---------------------------------------------------------------- controls

	public int button(String id, String label, int x, int y, int w, int h, Kind kind, boolean enabled, Runnable act) { return button(id, null, label, x, y, w, h, kind, enabled, act); }

	/** A button; with w 0 it is as wide as it has to be. {@code sign} and {@code label} can be null. Returns its width. */
	public int button(String id, Sign sign, String label, int x, int y, int w, int h, Kind kind, boolean enabled, Runnable act) {
		Component c = label == null ? null : Skin.heavy(label);
		int tw = c == null ? 0 : font.width(c), sw = sign == null ? 0 : c == null ? 12 : 17, all = tw + sw;
		if (w <= 0) w = all + 20;
		float t = anim("b:" + id, enabled && (hover(x, y, w, h) || focused(id)), 18);
		int ink = enabled ? Skin.TEXT : Skin.white(0.38f);
		if (!enabled) {
			slab(x, y, w, h, Skin.night(0.30f));
			frame(x, y, w, h, Skin.white(0.10f));
		} else switch (kind) {
			case PRIMARY -> {
				bright(x, y, w, h, 1f, t);
				ink = Skin.ink();
			}
			case GHOST -> {
				if (t > 0) slab(x, y, w, h, Skin.white(0.13f * t));
				ink = Skin.white(0.80f + 0.20f * t);
			}
			case DANGER -> {
				slab(x, y, w, h, Skin.mix(0x66501420, 0xF0D23A46, t));
				frame(x, y, w, h, Skin.mix(0xA0FF6A5E, 0xFFFFA79E, t));
				ink = Skin.mix(Skin.WARN, Skin.TEXT, t);
			}
			default -> {
				slab(x, y, w, h, Skin.night(0.50f));
				frame(x, y, w, h, Skin.white(0.26f * (1 - t)));
				lit(x, y, w, h, 0.38f * t, t);
			}
		}
		focus(id, x, y, w, h);
		int cx = x + (w - all) / 2, edge = kind == Kind.PRIMARY && enabled ? 2 : 0; // a bright button has a thick lower edge
		if (sign != null) sign(sign, cx + 6, y + (h - edge) / 2f, 12, ink);
		if (c != null) text(c, cx + sw, y + (h - 7 - edge) / 2, ink);
		if (enabled) zone(id, x, y, w, h, act);
		return w;
	}

	/** The button of a list row: quiet until the mouse is on its row, bright when it is on the button. {@code t} is how far the row is lit. */
	public void rowButton(String id, String label, int x, int y, int w, int h, float t, boolean enabled, Runnable act) {
		Component c = Skin.heavy(label);
		boolean on = enabled && (hover(x, y, w, h) || focused(id));
		int ink = enabled ? Skin.TEXT : Skin.white(0.42f);
		if (on) {
			bright(x, y, w, h, 1f, 0f);
			ink = Skin.ink();
		} else {
			slab(x, y, w, h, Skin.night(0.50f));
			frame(x, y, w, h, Skin.white((enabled ? 0.26f : 0.10f) * (1 - (enabled ? t : 0))));
			if (enabled) lit(x, y, w, h, 0.38f * t, t);
		}
		focus(id, x, y, w, h);
		text(c, x + (w - font.width(c)) / 2, y + (h - 7 - (on ? 2 : 0)) / 2, ink);
		if (enabled) zone(id, x, y, w, h, act);
	}

	/** One choice out of a row of them. */
	public int chip(String id, String label, boolean on, int x, int y, Runnable act) {
		Component c = Skin.body(label);
		int w = chipWidth(label), h = 15;
		float t = anim("c:" + id, hover(x, y, w, h) || focused(id), 18);
		if (on) lit(x, y, w, h, 0.45f, 1f);
		else if (t > 0) slab(x, y, w, h, Skin.white(0.13f * t));
		focus(id, x, y, w, h);
		text(c, x + (w - font.width(c)) / 2, y + 4, Skin.white(on ? 1f : 0.78f + 0.22f * t));
		zone(id, x, y, w, h, act);
		return w;
	}

	public int chipWidth(String label) { return font.width(Skin.body(label)) + 13; }

	/** The on/off switch. */
	public void toggle(String id, boolean on, int x, int y) {
		float t = anim("t:" + id, on, 16);
		slab(x, y, 20, 11, Skin.night(0.60f));
		lit(x, y, 20, 11, t, 0f);
		frame(x, y, 20, 11, Skin.mix(Skin.white(0.38f), Skin.alpha(Skin.rim(), 0.75f), t));
		knob(x + 2 + 9 * t, y + 2, 7, 7);
	}

	private void knob(float x, float y, float w, float h) {
		open(x, y, w, h);
		rect(x0, y1, x1, y1 + d, 0x6004060F);
		rect(x0, y0, x1, y1, 0xFFFFFFFF);
		rect(x0, y1 - d, x1, y1, 0xFFC2CADC);
		rect(x1 - d, y0 + d, x1, y1 - d, 0xFFDDE3EF);
		close();
	}

	public void slider(String id, int x, int y, int w, double value, DoubleConsumer change) {
		int h = 11;
		int kx = x + (int) Math.round((w - 7) * Math.clamp(value, 0, 1));
		slab(x, y + 3, w, 5, Skin.night(0.60f));
		frame(x, y + 3, w, 5, Skin.white(0.28f));
		if (kx > x + 2) lit(x + 1, y + 4, kx - x, 3, 1f, 0f);
		knob(kx, y, 7, 10);
		focus(id, x, y, w, h);
		int fx = x;
		building.add(new Zone(id, x, y, w, h, null, null, m -> change.accept(Math.clamp((m - fx - 3.5) / (w - 7), 0, 1))));
	}

	/** One color to pick; the lower half can show a second one. */
	public void swatch(String id, int color, int below, boolean on, int x, int y, int s, String name, Runnable act) {
		boolean hot = hover(x, y, s, s);
		if (on || focused(id)) frame(x - 2, y - 2, s + 4, s + 4, Skin.TEXT);
		open(x, y, s, s);
		body(1, hot ? Skin.mix(below, 0xFFFFFFFF, 0.25f) : below, 0);
		y1 = (y0 + y1) / 2;
		int c = hot ? Skin.mix(color, 0xFFFFFFFF, 0.25f) : color;
		rect(x0 + d, y0, x1 - d, y0 + d, c);
		rect(x0, y0 + d, x1, y1, c);
		close();
		if (hot && name != null) tip(name);
		zone(id, x, y, s, s, act);
	}

	// ---------------------------------------------------------------- scrolling

	/** Starts a scrolling area and returns how far it is scrolled. Call {@link #endScroll} after drawing the content. */
	public int startScroll(String id, int x, int y, int w, int h) {
		clipped = true;
		clipX0 = x;
		clipY0 = y;
		clipX1 = x + w;
		clipY1 = y + h;
		g.enableScissor(x, y, x + w, y + h);
		return Math.round(scrolls.getOrDefault(id + "~", 0f));
	}

	public void endScroll(String id, int x, int y, int w, int h, int contentHeight) {
		g.disableScissor();
		clipped = false;
		int max = Math.max(0, contentHeight - h);
		float to = Math.clamp(scrolls.getOrDefault(id, 0f), 0, max);
		scrolls.put(id, to);
		float now = scrolls.getOrDefault(id + "~", 0f);
		now += (to - now) * (1 - (float) Math.exp(-22 * dt));
		if (Math.abs(to - now) < 0.5f) now = to;
		scrolls.put(id + "~", now);
		buildingScrollers.add(new Scroller(id, x, y, w, h, max));
		if (max > 0) {
			int bh = Math.max(14, h * h / contentHeight), by = y + Math.round((h - bh) * now / max);
			fill(x + w - 2, y, 2, h, Skin.night(0.45f));
			fill(x + w - 2, by, 2, bh, Skin.white(0.62f));
		}
	}

	public void resetScroll(String id) {
		scrolls.remove(id);
		scrolls.remove(id + "~");
	}

	public boolean scroll(double x, double y, double amount) {
		x /= scale;
		y /= scale;
		for (Scroller s : scrollers.reversed()) {
			if (x >= s.x && x < s.x + s.w && y >= s.y && y < s.y + s.h && s.max > 0) {
				scrolls.put(s.id, (float) Math.clamp(scrolls.getOrDefault(s.id, 0f) - amount * 26, 0, s.max));
				return true;
			}
		}
		return false;
	}

	// ---------------------------------------------------------------- input

	public boolean click(double x, double y, int button) {
		x /= scale;
		y /= scale;
		for (Zone z : zones.reversed()) {
			if (!z.has(x, y)) continue;
			focus = null;
			if (z.drag != null) {
				dragging = z;
				z.drag.accept(x);
				return true;
			}
			Runnable r = button == 0 ? z.click : z.altClick;
			if (r == null) return false;
			sound();
			r.run();
			return true;
		}
		return false;
	}

	public boolean drag(double x) {
		if (dragging == null) return false;
		dragging.drag.accept(x / scale);
		return true;
	}

	public void release() { dragging = null; }

	public void focusNext(boolean back) {
		if (zones.isEmpty()) return;
		int i = -1;
		for (int k = 0; k < zones.size(); k++) if (zones.get(k).id.equals(focus)) i = k;
		i = i < 0 ? (back ? zones.size() - 1 : 0) : Math.floorMod(i + (back ? -1 : 1), zones.size());
		focus = zones.get(i).id;
	}

	public void clearFocus() { focus = null; }

	public boolean pressFocused() {
		for (Zone z : zones) {
			if (z.id.equals(focus) && z.click != null) {
				sound();
				z.click.run();
				return true;
			}
		}
		return false;
	}

	/** The middle of every button, for {@link Tell}. */
	public String places() {
		StringBuilder b = new StringBuilder();
		for (Zone z : zones) if (z.click != null) b.append(" | ").append(z.id).append(" @").append(Math.round((z.x + z.w / 2f) * scale)).append(',').append(Math.round((z.y + z.h / 2f) * scale));
		return b.toString();
	}

	/** Presses something by its name, as if it were clicked. Used by the picture tests. */
	public boolean press(String id) {
		for (Zone z : zones) {
			if (z.id.equals(id) && z.click != null) {
				z.click.run();
				return true;
			}
		}
		return false;
	}

	public static void sound() { AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager()); }
}
