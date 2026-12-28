package io.github.schoolmcst.oxygen.ui;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import io.github.schoolmcst.oxygen.Tell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;

/**
 * A small drawing-and-clicking helper. A screen draws itself every frame through this class; whatever can be clicked
 * registers itself while being drawn, and clicks and keys are then sent to it.
 */
public final class Ui {
	public enum Kind { PRIMARY, GLASS, GHOST, DANGER, DARK }

	private record Zone(String id, int x, int y, int w, int h, Runnable click, Runnable altClick, DoubleConsumer drag) {
		boolean has(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
	}

	public GuiGraphicsExtractor g;
	public final Font font = Minecraft.getInstance().font;
	public int mx, my;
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
		mx = g.mouseX();
		my = g.mouseY();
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
			Component c = Skin.body(tip);
			int w = font.width(c) + 10, h = 15;
			int x = Math.min(mx + 9, width - w - 3), y = my + 14 + h > height ? my - h - 5 : my + 14;
			g.nextStratum();
			panel(x, y, w, h, 0xFF06101A, Skin.LINE_UP);
			g.text(font, c, x + 5, y + 4, Skin.TEXT, false);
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

	public void fill(int x, int y, int w, int h, int color) { g.fill(x, y, x + w, y + h, color); }

	/** A flat plate with clipped corners. */
	public void plate(int x, int y, int w, int h, int color) {
		if (w <= 2 || h <= 2) {
			fill(x, y, w, h, color);
			return;
		}
		g.fill(x + 1, y, x + w - 1, y + 1, color);
		g.fill(x, y + 1, x + w, y + h - 1, color);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
	}

	public void edge(int x, int y, int w, int h, int color) {
		g.fill(x + 1, y, x + w - 1, y + 1, color);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	public void panel(int x, int y, int w, int h, int fill, int line) {
		plate(x, y, w, h, fill);
		edge(x, y, w, h, line);
	}

	public void image(Identifier tex, int x, int y, int w, int h, int color) {
		g.blit(GuiPipeline.TEXTURED, tex, x, y, 0f, 0f, w, h, 1, 1, 1, 1, color);
	}

	/** Part of a picture, given in the picture's own pixels. */
	public void image(Identifier tex, int x, int y, int w, int h, float u, float v, int uw, int vh, int tw, int th, int color) {
		g.blit(GuiPipeline.TEXTURED, tex, x, y, u, v, w, h, uw, vh, tw, th, color);
	}

	// ---------------------------------------------------------------- lettering

	public int width(Component c) { return font.width(c); }

	public void text(Component c, int x, int y, int color) { g.text(font, c, x, y, color, false); }

	public void text(String s, int x, int y, int color) { text(Skin.body(s), x, y, color); }

	public void heavy(String s, int x, int y, int color) { text(Skin.heavy(s), x, y, color); }

	public void center(Component c, int cx, int y, int color) { text(c, cx - font.width(c) / 2, y, color); }

	public void right(Component c, int x1, int y, int color) { text(c, x1 - font.width(c), y, color); }

	public String trim(String s, int width) {
		if (font.width(Skin.body(s)) <= width) return s;
		int lo = 0, hi = s.length();
		while (lo < hi) {
			int mid = (lo + hi + 1) / 2;
			if (font.width(Skin.body(s.substring(0, mid) + "…")) <= width) lo = mid;
			else hi = mid - 1;
		}
		return s.substring(0, lo).stripTrailing() + "…";
	}

	/** Wrapped text; returns the height it took. */
	public int wrap(String s, int x, int y, int w, int color, int maxLines) {
		List<FormattedCharSequence> lines = font.split(Skin.body(s), Math.max(20, w));
		int n = Math.min(maxLines, lines.size());
		for (int i = 0; i < n; i++) g.text(font, lines.get(i), x, y + i * 10, color, false);
		return n * 10;
	}

	// ---------------------------------------------------------------- controls

	public int button(String id, String label, int x, int y, int w, int h, Kind kind, boolean enabled, Runnable act) {
		Component c = Skin.heavy(label);
		if (w <= 0) w = font.width(c) + 20;
		boolean hot = enabled && (hover(x, y, w, h) || focused(id));
		float t = anim("b:" + id, hot, 18);
		int line = Skin.mix(Skin.LINE, Skin.LINE_UP, t), ink = Skin.TEXT;
		int fill = Skin.mix(Skin.GLASS, Skin.GLASS_UP, t);
		if (kind == Kind.PRIMARY) {
			fill = Skin.mix(Skin.accent(), 0xFFFFFFFF, t * 0.35f);
			line = 0;
			ink = Skin.INK;
		} else if (kind == Kind.GHOST) {
			fill = Skin.alpha(0xFFFFFFFF, t * 0.10f);
			line = 0;
			ink = Skin.mix(Skin.MUTED, Skin.TEXT, t);
		} else if (kind == Kind.DARK) { // straight on a bright sky
			fill = Skin.alpha(Skin.INK, t * 0.16f);
			line = 0;
			ink = Skin.alpha(Skin.INK, 0.78f + 0.22f * t);
		} else if (kind == Kind.DANGER) {
			ink = Skin.mix(0xFFFFB4AD, 0xFFFFFFFF, t);
			fill = Skin.mix(Skin.GLASS, 0xF0722018, t);
		}
		if (!enabled) {
			fill = Skin.alpha(Skin.GLASS, 0.6f);
			line = Skin.alpha(Skin.LINE, 0.6f);
			ink = Skin.alpha(Skin.MUTED, 0.55f);
		}
		plate(x, y, w, h, fill);
		if (line != 0) edge(x, y, w, h, line);
		if (focused(id)) edge(x - 1, y - 1, w + 2, h + 2, Skin.TEXT);
		text(c, x + (w - font.width(c)) / 2, y + (h - 8) / 2, ink);
		if (enabled) zone(id, x, y, w, h, act);
		return w;
	}

	public int chip(String id, String label, boolean on, int x, int y, Runnable act) {
		Component c = Skin.heavy(label);
		int w = font.width(c) + 12, h = 15;
		float t = anim("c:" + id, hover(x, y, w, h) || focused(id), 18);
		plate(x, y, w, h, on ? Skin.TEXT : Skin.mix(0x24D4E9F4, 0x50D4E9F4, t));
		if (focused(id)) edge(x - 1, y - 1, w + 2, h + 2, Skin.accent());
		text(c, x + 6, y + 4, on ? Skin.INK : Skin.mix(Skin.MUTED, Skin.TEXT, t));
		zone(id, x, y, w, h, act);
		return w;
	}

	/** The on/off switch: an O that slides, filled when on. */
	public void toggle(String id, boolean on, int x, int y) {
		float t = anim("t:" + id, on, 16);
		plate(x, y, 22, 11, Skin.mix(0x3CD4E9F4, Skin.accent(), t));
		int kx = x + 1 + Math.round(11 * t);
		plate(kx, y + 1, 9, 9, Skin.mix(0xFFB9CBD6, 0xFFFFFFFF, t));
	}

	public void slider(String id, int x, int y, int w, double value, DoubleConsumer change) {
		int h = 11;
		boolean hot = hover(x, y, w, h) || (dragging != null && dragging.id.equals(id));
		float t = anim("s:" + id, hot || focused(id), 18);
		int kx = x + (int) Math.round((w - 7) * Math.clamp(value, 0, 1));
		fill(x, y + 4, w, 3, 0x46D4E9F4);
		fill(x, y + 4, kx - x + 3, 3, Skin.accent());
		plate(kx, y + 1, 7, 9, Skin.mix(0xFFD7E4EB, 0xFFFFFFFF, t));
		if (focused(id)) edge(x - 2, y - 2, w + 4, h + 4, Skin.LINE_UP);
		int fx = x;
		building.add(new Zone(id, x, y, w, h, null, null, m -> change.accept(Math.clamp((m - fx - 3.5) / (w - 7), 0, 1))));
	}

	public void swatch(String id, int color, boolean on, int x, int y, int s, String name, Runnable act) {
		boolean hot = hover(x, y, s, s);
		if (on || focused(id)) edge(x - 2, y - 2, s + 4, s + 4, Skin.TEXT);
		plate(x, y, s, s, hot ? Skin.mix(color, 0xFFFFFFFF, 0.25f) : color);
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
			fill(x + w - 2, y, 2, h, 0x18D4E9F4);
			fill(x + w - 2, by, 2, bh, 0x90D4E9F4);
		}
	}

	public void resetScroll(String id) {
		scrolls.remove(id);
		scrolls.remove(id + "~");
	}

	public boolean scroll(double x, double y, double amount) {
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
		dragging.drag.accept(x);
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
		for (Zone z : zones) if (z.click != null) b.append(" | ").append(z.id).append(" @").append(z.x + z.w / 2).append(',').append(z.y + z.h / 2);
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
