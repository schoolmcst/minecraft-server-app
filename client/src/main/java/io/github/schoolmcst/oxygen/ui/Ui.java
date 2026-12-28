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
 * registers itself while being drawn, and clicks and keys are then sent to it.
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
	/** True in the menus outside of a world, where OXYGEN's landscape is the background. */
	private boolean sky;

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
		sky = Minecraft.getInstance().level == null;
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
			round(x, y, w, h, 7, 0xF0102C4C);
			ring(x, y, w, h, 7, Skin.white(0.28f));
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

	private static final Identifier SHEET = Oxygen.id("textures/gui/glass.png");
	private static final Identifier WORDMARK = Oxygen.id("textures/gui/wordmark.png"), WORDMARK_SMALL = Oxygen.id("textures/gui/wordmark_small.png");

	/** A rounded shape on the sheet that tools/art.py draws: where it is, how large, and how much of it is corner. */
	private record Shape(int u, int v, int size, int corner) { }

	private static final Shape ROUND = new Shape(0, 0, 128, 60), ROUND_SMALL = new Shape(408, 0, 64, 28);
	private static final Shape GLASS = new Shape(136, 0, 128, 60), GLASS_SMALL = new Shape(408, 72, 64, 28);
	private static final Shape RING = new Shape(272, 0, 128, 60), RING_SMALL = new Shape(408, 144, 64, 28);
	private static final Shape SHADOW = new Shape(0, 272, 224, 108);

	private void nine(Shape s, int x, int y, int w, int h, int r, int color) {
		if (w <= 0 || h <= 0 || color >>> 24 == 0) return;
		int c = Math.min(r, Math.min(w, h) / 2), mid = s.size - 2 * s.corner;
		for (int row = 0; row < 3; row++) {
			int dy = row == 0 ? y : row == 1 ? y + c : y + h - c, dh = row == 1 ? h - 2 * c : c;
			int sv = row == 0 ? s.v : row == 1 ? s.v + s.corner : s.v + s.size - s.corner, sh = row == 1 ? mid : s.corner;
			for (int col = 0; col < 3; col++) {
				int dx = col == 0 ? x : col == 1 ? x + c : x + w - c, dw = col == 1 ? w - 2 * c : c;
				int su = col == 0 ? s.u : col == 1 ? s.u + s.corner : s.u + s.size - s.corner, sw = col == 1 ? mid : s.corner;
				if (dw > 0 && dh > 0) image(SHEET, dx, dy, dw, dh, su, sv, sw, sh, 512, 512, color);
			}
		}
	}

	public void fill(int x, int y, int w, int h, int color) { g.fill(x, y, x + w, y + h, color); }

	/** A flat shape with round corners. */
	public void round(int x, int y, int w, int h, int r, int color) { nine(Math.min(r, Math.min(w, h) / 2) >= 8 ? ROUND : ROUND_SMALL, x, y, w, h, r, color); }

	/** Only the outline. */
	public void ring(int x, int y, int w, int h, int r, int color) { nine(Math.min(r, Math.min(w, h) / 2) >= 8 ? RING : RING_SMALL, x, y, w, h, r, color); }

	/** The light on glass: brighter toward the top, with a thin bright edge. */
	public void shine(int x, int y, int w, int h, int r, float a) { nine(Math.min(r, Math.min(w, h) / 2) >= 8 ? GLASS : GLASS_SMALL, x, y, w, h, r, Skin.white(a)); }

	public void disc(int x, int y, int s, int color) { image(SHEET, x, y, s, s, 0, 136, 128, 128, 512, 512, color); }

	/** A pane of frosted glass. In the menus it blurs the landscape behind it, over a world the game has already blurred everything. */
	public void pane(int x, int y, int w, int h, int r) { pane(x, y, w, h, r, 1f, 0f); }

	/** {@code a} is how much of it is there while it fades in, {@code lit} turns it into white glass. */
	public void pane(int x, int y, int w, int h, int r, float a, float lit) {
		if (a <= 0.01f) return;
		if (sky) Sky.frost(g, x, y, w, h, r);
		shadow(x, y, w, h, r, a);
		round(x, y, w, h, r, Skin.alpha(sky ? Sky.tint() : Skin.NAVY, (sky ? 0.44f : 0.46f) * a * (1 - 0.8f * lit)));
		if (lit > 0.01f) round(x, y, w, h, r, Skin.white(0.78f * lit * a));
		shine(x, y, w, h, r, a);
		if (lit > 0.01f) shine(x, y, w, h, r, a * lit);
	}

	/** What a pane throws around itself; the place of the pane itself stays free. */
	public void shadow(int x, int y, int w, int h, int r, float a) {
		int out = Math.round(r * 1.8f), s = out - r;
		nine(SHADOW, x - s, y - s, w + 2 * s, h + 2 * s, out, Skin.alpha(0xFF04142C, 0.32f * a));
	}

	/** A pane that lies on top of another one. */
	public void dialog(int x, int y, int w, int h) {
		g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x6E040F20);
		pane(x, y, w, h, 12);
		round(x, y, w, h, 12, Skin.alpha(sky ? Sky.tint() : Skin.NAVY, sky ? 0.30f : 0.75f));
	}

	/** An area inside a pane; it brightens under the mouse. */
	public void card(String id, int x, int y, int w, int h) { round(x, y, w, h, 8, Skin.white(0.095f + 0.085f * anim("k:" + id, hover(x, y, w, h), 16))); }

	/** The frame of a text box, and what goes into it while it is empty. */
	public void field(EditBox box, int x, int y, int w, int h) {
		boolean typing = box.isFocused();
		round(x, y, w, h, h / 2, Skin.white(typing ? 0.19f : 0.11f));
		if (typing) ring(x, y, w, h, h / 2, Skin.white(0.55f));
		if (box.getValue().isEmpty() && !typing) text(trim(box.getMessage().getString(), box.getWidth()), box.getX(), box.getY(), Skin.white(0.62f));
	}

	/** Shows where the Tab key is. */
	public void focus(String id, int x, int y, int w, int h, int r) { if (focused(id)) ring(x - 2, y - 2, w + 4, h + 4, r + 2, Skin.TEXT); }

	public void bar(int x, int y, int w, int h, double part) {
		round(x, y, w, h, h / 2, Skin.white(0.20f));
		round(x, y, Math.max(h, (int) Math.round(w * Math.clamp(part, 0, 1))), h, h / 2, Skin.accent());
	}

	/** The name in large letters. They are 203 wide and 27 high; x, y is where the O begins. */
	public void wordmark(float x, float y, float a) {
		g.pose().pushMatrix();
		g.pose().translate(x - 6.5f, y - 9.5f);
		image(WORDMARK, 0, 0, 216, 46, Skin.white(a));
		g.pose().popMatrix();
	}

	private static final Identifier ICONS = Oxygen.id("textures/gui/icons.png");
	public static final int WORLD = 0, FRIENDS = 1, MODDED = 2, WEAR = 3, SLIDERS = 4, GEAR = 5, PLAY = 6;

	public void icon(int which, float x, float y, float size, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size / 24, size / 24);
		image(ICONS, 0, 0, 24, 24, which % 4 * 128, which / 4 * 128, 128, 128, 512, 256, color);
		g.pose().popMatrix();
	}

	public void wordmarkSmall(int x, int y) { image(WORDMARK_SMALL, x, y, 60, 12, Skin.white(0.95f)); }

	public void image(Identifier tex, int x, int y, int w, int h, int color) {
		g.blit(GuiPipeline.TEXTURED, tex, x, y, 0f, 0f, w, h, 1, 1, 1, 1, color);
	}

	/** Part of a picture, given in the picture's own pixels. */
	public void image(Identifier tex, int x, int y, int w, int h, float u, float v, int uw, int vh, int tw, int th, int color) {
		g.blit(GuiPipeline.TEXTURED, tex, x, y, u, v, w, h, uw, vh, tw, th, color);
	}

	// ---------------------------------------------------------------- lettering

	/**
	 * Lettering of any size, drawn dot for dot on the screen so that it is always crisp. {@code base} is the line it stands
	 * on; {@code side} is 0 when x is its left end, 0.5 for the middle and 1 for the right end. Returns how wide it is.
	 */
	public float large(String s, float x, float base, float size, boolean bold, int color, float side) {
		float dots = Minecraft.getInstance().getWindow().getGuiScale(), one = g.pose().m00() * dots; // real pixels in one unit
		if (!Skin.latin(s)) { // other alphabets: the game's own letters, enlarged
			Component c = bold ? Skin.heavy(s) : Skin.body(s);
			float k = size / 8.6f, w = font.width(c) * k;
			g.pose().pushMatrix();
			g.pose().translate(x - w * side, base - 7 * k);
			g.pose().scale(k, k);
			g.text(font, c, 0, 0, color, false);
			g.pose().popMatrix();
			return w;
		}
		Component c = Skin.large(s, Skin.rung(size * one, bold), bold);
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

	/** The same with a soft shadow, for lettering that stands right in the landscape. */
	public float largeOnSky(String s, float x, float base, float size, boolean bold, int color, float side) {
		float a = (color >>> 24) / 255f;
		large(s, x, base + size * 0.15f, size, bold, Skin.alpha(0xFF04142E, 0.22f * a), side);
		large(s, x, base + size * 0.06f, size, bold, Skin.alpha(0xFF04142E, 0.50f * a), side);
		return large(s, x, base, size, bold, color, side);
	}

	public float largeWidth(String s, float size, boolean bold) { return large(s, 0, 0, size, bold, 0, 0); }

	public String trimLarge(String s, float size, boolean bold, float width) {
		if (largeWidth(s, size, bold) <= width) return s;
		int n = s.length();
		while (n > 1 && largeWidth(s.substring(0, n).stripTrailing() + "…", size, bold) > width) n--;
		return s.substring(0, n).stripTrailing() + "…";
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

	public int button(String id, String label, int x, int y, int w, int h, Kind kind, boolean enabled, Runnable act) {
		Component c = Skin.heavy(label);
		if (w <= 0) w = font.width(c) + 20;
		float t = anim("b:" + id, enabled && (hover(x, y, w, h) || focused(id)), 18);
		int fill, ink = Skin.TEXT;
		if (!enabled) {
			fill = Skin.white(0.07f);
			ink = Skin.white(0.36f);
		} else switch (kind) {
			case PRIMARY -> {
				fill = Skin.white(0.88f + 0.12f * t);
				ink = Skin.INK;
			}
			case GHOST -> {
				fill = Skin.white(0.15f * t);
				ink = Skin.white(0.80f + 0.20f * t);
			}
			case DANGER -> {
				fill = Skin.mix(Skin.white(0.12f), 0xE6E0484C, t);
				ink = Skin.mix(Skin.WARN, Skin.TEXT, t);
			}
			default -> fill = Skin.white(0.16f + 0.14f * t);
		}
		round(x, y, w, h, h / 2, fill);
		focus(id, x, y, w, h, h / 2);
		text(c, x + (w - font.width(c)) / 2, y + (h - 8) / 2, ink);
		if (enabled) zone(id, x, y, w, h, act);
		return w;
	}

	/** The button of a list row: quiet glass until the mouse is on its row. {@code t} is how far that has got. */
	public void rowButton(String id, String label, int x, int y, int w, int h, float t, boolean enabled, Runnable act) {
		Component c = Skin.heavy(label);
		if (focused(id)) t = 1;
		round(x, y, w, h, h / 2, enabled ? Skin.white(0.17f + (hover(x, y, w, h) ? 0.83f : 0.71f) * t) : Skin.white(0.07f));
		focus(id, x, y, w, h, h / 2);
		text(c, x + (w - font.width(c)) / 2, y + (h - 8) / 2, enabled ? Skin.mix(Skin.TEXT, Skin.INK, t) : Skin.white(0.36f));
		if (enabled) zone(id, x, y, w, h, act);
	}

	/** One choice out of a row of them. */
	public int chip(String id, String label, boolean on, int x, int y, Runnable act) {
		Component c = Skin.body(label);
		int w = chipWidth(label), h = 15;
		float t = anim("c:" + id, hover(x, y, w, h) || focused(id), 18);
		round(x, y, w, h, 7, on ? Skin.white(0.92f) : Skin.white(0.14f * t));
		focus(id, x, y, w, h, 7);
		text(c, x + (w - font.width(c)) / 2, y + 4, on ? Skin.INK : Skin.white(0.78f + 0.22f * t));
		zone(id, x, y, w, h, act);
		return w;
	}

	public int chipWidth(String label) { return font.width(Skin.body(label)) + 14; }

	/** The on/off switch. */
	public void toggle(String id, boolean on, int x, int y) {
		float t = anim("t:" + id, on, 16);
		round(x, y, 20, 11, 5, Skin.mix(Skin.white(0.24f), Skin.accent(), t));
		g.pose().pushMatrix();
		g.pose().translate(x + 1 + 9 * t, y + 1);
		knob(0, 0, 9);
		g.pose().popMatrix();
	}

	private void knob(int x, int y, int s) {
		image(SHEET, x - 3, y - 2, s + 6, s + 6, 272, 136, 128, 128, 512, 512, 0x60041C3C);
		disc(x, y, s, 0xFFFFFFFF);
	}

	public void slider(String id, int x, int y, int w, double value, DoubleConsumer change) {
		int h = 11;
		int kx = x + (int) Math.round((w - 9) * Math.clamp(value, 0, 1));
		round(x, y + 4, w, 3, 1, Skin.white(0.24f));
		round(x, y + 4, kx - x + 5, 3, 1, Skin.accent());
		knob(kx, y + 1, 9);
		focus(id, x, y, w, h, 5);
		int fx = x;
		building.add(new Zone(id, x, y, w, h, null, null, m -> change.accept(Math.clamp((m - fx - 4.5) / (w - 9), 0, 1))));
	}

	public void swatch(String id, int color, boolean on, int x, int y, int s, String name, Runnable act) {
		boolean hot = hover(x, y, s, s);
		if (on || focused(id)) image(SHEET, x - 2, y - 2, s + 4, s + 4, 136, 136, 128, 128, 512, 512, Skin.TEXT);
		disc(x, y, s, hot ? Skin.mix(color, 0xFFFFFFFF, 0.25f) : color);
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
			round(x + w - 2, by, 2, bh, 1, Skin.white(0.5f));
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
