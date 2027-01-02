package io.github.schoolmcst.oxygen.ui;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.Tell;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Function;

/**
 * A small drawing-and-clicking helper. A screen draws itself every frame through this class; whatever can be clicked
 * registers itself while being drawn, and clicks and keys are then sent to it. Everything there is to read or to set is smooth:
 * dark glass with round corners, thin lines, icons from tools/icons.py. Only what belongs to the landscape is made of pixels.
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
			slab(x, y, w, h, 5, 0xF5151A30);
			frame(x, y, w, h, 5, Skin.white(0.22f));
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

	/** Which button the Tab key has got to, or null. */
	public String focus() { return focus; }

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

	private static final Identifier CORNERS = Oxygen.id("textures/gui/corners.png"), GRADIENTS = Oxygen.id("textures/gui/gradients.png"), SHADE = Oxygen.id("textures/gui/shade.png");
	private static final Identifier TOOLS = Oxygen.id("textures/gui/tools.png"), WORDMARK = Oxygen.id("textures/gui/wordmark.png");
	private static final int WORDMARK_W = 96, WORDMARK_H = 27;
	/** The sheets of icons, by the size of one icon in real pixels; tools/icons.py has the same list. */
	private static final int[] ICON_SIZES = {12, 16, 20, 24, 30, 36, 42, 48, 60, 72, 96, 144};
	private static final Identifier[] ICONS = Arrays.stream(ICON_SIZES).mapToObj(n -> Oxygen.id("textures/gui/icons" + n + ".png")).toArray(Identifier[]::new);

	/** The pixel pictures, in the order in which tools/signs.py puts them next to each other, and how many squares they are wide. */
	public enum Tool {
		SWORD(20), AXE(20), PICKAXE(20), CAPE(20), PLAY(12);

		final int size;

		Tool(int size) { this.size = size; }
	}

	/** Whether the landscape of the main menu is behind this, so that panes show it softly. */
	public boolean sky;

	/** The shape being drawn, in real pixels: its edges, how round it is, how thick its line is, and how large a square of pixel things is. */
	private int x0, y0, x1, y1, r, line, d;

	private static float dots() { return Minecraft.getInstance().getWindow().getGuiScale(); }

	/** How round the corners of something this large are. */
	private static float bend(float w, float h) {
		float s = Math.min(w, h);
		return s >= 100 ? 10 : s >= 40 ? 8 : s >= 24 ? 7 : s * 0.32f;
	}

	/**
	 * From here to {@link #close} one unit is one real pixel, so that every edge lies exactly between two of them. The game sorts what is
	 * drawn into layers by its place in whole units of the GUI scale, and pieces that are thinner than one of those can end up under
	 * what they should lie on. So nothing here is thinner than that: see {@link #across}, {@link #litCorners}.
	 */
	private void open(float x, float y, float w, float h, float round) {
		float dots = dots(), k = g.pose().m00() * dots, ox = g.pose().m20() * dots, oy = g.pose().m21() * dots;
		x0 = Math.round(x * k + ox);
		y0 = Math.round(y * k + oy);
		x1 = Math.round((x + w) * k + ox);
		y1 = Math.round((y + h) * k + oy);
		int half = Math.min(x1 - x0, y1 - y0) / 2;
		r = Math.min(Math.round(round * k), half);
		if (r > 0 && 2 * (half - r) < dots) r = half; // almost a half circle: make it one
		if (r > 32) r = Math.min(64, r / 2 * 2); // larger ones exist in every second size
		if (r > 0 && y1 - y0 - 2 * r < dots) y1 = y0 + 2 * r;
		if (r > 0 && x1 - x0 - 2 * r < dots) x1 = x0 + 2 * r;
		line = Math.clamp(Math.round(k / 2.6f), 1, 3);
		d = Math.max((int) Math.ceil(dots), Math.round(k));
		g.pose().pushMatrix();
		g.pose().identity().scale(1 / dots, 1 / dots);
	}

	private void close() { g.pose().popMatrix(); }

	private void rect(int ax, int ay, int bx, int by, int color) { if (bx > ax && by > ay && color >>> 24 != 0) g.fill(ax, ay, bx, by, color); }

	/** The same in the colors of the accent, which run from the left end of the shape to its right end. */
	private void glow(int ax, int ay, int bx, int by, float a) {
		if (bx > ax && by > ay) g.blit(GuiPipeline.TEXTURED, GRADIENTS, ax, ay, ax - x0, Skin.gradient(), bx - ax, by - ay, bx - ax, 1, x1 - x0, Skin.GRADIENTS.length, Skin.white(a));
	}

	/** Part of a smooth corner: {@code n} columns of it, the first one {@code i} away from the side. {@code kind} 0 is filled, others are lines that thick. */
	private void corner(int kind, int i, int n, boolean right, boolean low, int color) {
		int at = r <= 32 ? r - 1 : 32 + (r - 34) / 2, u = at % 16 * 64 + i, v = (at / 16 * 4 + kind) * 64;
		g.blit(GuiPipeline.TEXTURED, CORNERS, right ? x1 - i - n : x0 + i, low ? y1 - r : y0, right ? u + n : u, low ? v + r : v, n, r, right ? -n : n, low ? -r : r, 1024, 768, color);
	}

	private void corners(int kind, int color) {
		if (r > 0 && color >>> 24 != 0) for (int c = 0; c < 4; c++) corner(kind, 0, r, c % 2 == 1, c > 1, color);
	}

	/** The straight line from one corner to the next. It is cut out of the picture of a corner, which is clear below the line. */
	private void across(int ax, int bx, boolean low, int color) {
		if (bx <= ax || color >>> 24 == 0) return;
		int at = r <= 32 ? r - 1 : 32 + (r - 34) / 2, u = at % 16 * 64 + r - 1, v = (at / 16 * 4 + line) * 64;
		g.blit(GuiPipeline.TEXTURED, CORNERS, ax, low ? y1 - r : y0, u, low ? v + r : v, bx - ax, r, 1, low ? -r : r, 1024, 768, color);
	}

	/** The same from an upper corner to a lower one. */
	private void down(boolean right, int color) {
		if (y1 - y0 <= 2 * r || color >>> 24 == 0) return;
		int at = r <= 32 ? r - 1 : 32 + (r - 34) / 2, u = at % 16 * 64, v = (at / 16 * 4 + line) * 64 + r - 1;
		g.blit(GuiPipeline.TEXTURED, CORNERS, right ? x1 - r : x0, y0 + r, right ? u + r : u, v, r, y1 - y0 - 2 * r, right ? -r : r, 1, 1024, 768, color);
	}

	/** How many pixels of a row belong together from i on, when it is cut into pieces of about this size. */
	private static int piece(int i, int all, int size) { return all - i < 2 * size ? all - i : size; }

	/** Corners in the accent colors, in columns that each have their own. */
	private void litCorners(int kind, float a) {
		int step = Math.max((int) Math.ceil(dots()), r / 7), all = Math.max(1, x1 - x0);
		for (int i = 0, n; i < r; i += n) {
			n = piece(i, r, step);
			float t = (i + n / 2f) / all;
			for (int c = 0; c < 4; c++) corner(kind, i, n, c % 2 == 1, c > 1, Skin.alpha(Skin.accent(c % 2 == 1 ? 1 - t : t), a));
		}
	}

	private void body(int color) {
		corners(0, color);
		rect(x0 + r, y0, x1 - r, y0 + r, color);
		rect(x0, y0 + r, x1, y1 - r, color);
		rect(x0 + r, y1 - r, x1 - r, y1, color);
	}

	private void edge(int color) {
		corners(line, color);
		if (r > 4) {
			across(x0 + r, x1 - r, false, color);
			across(x0 + r, x1 - r, true, color);
			down(false, color);
			down(true, color);
			return;
		}
		int in = Math.max(r, line);
		rect(x0 + r, y0, x1 - r, y0 + line, color);
		rect(x0 + r, y1 - line, x1 - r, y1, color);
		rect(x0, y0 + in, x0 + line, y1 - in, color);
		rect(x1 - line, y0 + in, x1, y1 - in, color);
	}

	private void litBody(float a) {
		if (a <= 0.004f) return;
		litCorners(0, a);
		glow(x0 + r, y0, x1 - r, y0 + r, a);
		glow(x0, y0 + r, x1, y1 - r, a);
		glow(x0 + r, y1 - r, x1 - r, y1, a);
	}

	private void litEdge(float a) {
		if (a <= 0.004f) return;
		litCorners(line, a);
		if (r > 4) {
			int from = x0 + r, all = x1 - x0 - 2 * r, step = Math.max(8, all / 24);
			for (int i = 0, n; i < all; i += n) {
				n = piece(i, all, step);
				int c = Skin.alpha(Skin.accent((r + i + n / 2f) / (x1 - x0)), a);
				across(from + i, from + i + n, false, c);
				across(from + i, from + i + n, true, c);
			}
			down(false, Skin.alpha(Skin.accent(0f), a));
			down(true, Skin.alpha(Skin.accent(1f), a));
			return;
		}
		int in = Math.max(r, line);
		glow(x0 + r, y0, x1 - r, y0 + line, a);
		glow(x0 + r, y1 - line, x1 - r, y1, a);
		rect(x0, y0 + in, x0 + line, y1 - in, Skin.alpha(Skin.accent(0f), a));
		rect(x1 - line, y0 + in, x1, y1 - in, Skin.alpha(Skin.accent(1f), a));
	}

	/** A soft shadow around the shape; the place of the shape itself stays free. */
	private void shade(float a) {
		if (a <= 0.01f) return;
		int out = Math.round(r * 30f / 28), m = 58; // the picture is 120 wide: a shape with corners of 28 and 30 around it for the shadow
		int[] px = {x0 - out, x0 + r, x1 - r, x1 + out}, py = {y0 - out, y0 + r, y1 - r, y1 + out}, uv = {0, m, 120 - m, 120};
		for (int i = 0; i < 9; i++) {
			int q = i % 3, w = i / 3;
			if (i == 4 || px[q + 1] <= px[q] || py[w + 1] <= py[w]) continue;
			g.blit(GuiPipeline.TEXTURED, SHADE, px[q], py[w], uv[q], uv[w], px[q + 1] - px[q], py[w + 1] - py[w], uv[q + 1] - uv[q], uv[w + 1] - uv[w], 120, 120, Skin.alpha(0xFF02040C, a));
		}
	}

	public void fill(int x, int y, int w, int h, int color) { g.fill(x, y, x + w, y + h, color); }

	/** A flat shape with round corners. */
	public void slab(float x, float y, float w, float h, int color) { slab(x, y, w, h, bend(w, h), color); }

	public void slab(float x, float y, float w, float h, float round, int color) {
		open(x, y, w, h, round);
		body(color);
		close();
	}

	/** Only its outline. */
	public void frame(float x, float y, float w, float h, int color) { frame(x, y, w, h, bend(w, h), color); }

	public void frame(float x, float y, float w, float h, float round, int color) {
		open(x, y, w, h, round);
		edge(color);
		close();
	}

	/** A shape in the accent colors, see-through, with a solid outline: what is chosen, or under the mouse. */
	public void lit(float x, float y, float w, float h, float fill, float outline) { lit(x, y, w, h, bend(w, h), fill, outline); }

	public void lit(float x, float y, float w, float h, float round, float fill, float outline) {
		if (fill <= 0.004f && outline <= 0.004f) return;
		open(x, y, w, h, round);
		litBody(fill);
		litEdge(outline);
		close();
	}

	/** A thin line from side to side. */
	public void rule(float x, float y, float w, int color) {
		open(x, y, w, 1, 0);
		r = 8; // the upper line of something with corners of that size
		across(x0, x1, false, color);
		close();
	}

	/** What a page is on: dark glass, dense enough for lists. What is behind it has been blurred by the game. */
	public void page(float x, float y, float w, float h) {
		open(x, y, w, h, 12);
		shade(0.50f);
		body(Skin.night(0.76f));
		edge(Skin.white(0.15f));
		close();
	}

	/** A pane of dark glass. {@code a} is how much of it is there while it fades in, {@code lit} how far the mouse has lit it. */
	public void pane(float x, float y, float w, float h, float a, float lit) {
		if (a <= 0.01f) return;
		open(x, y, w, h, bend(w, h));
		shade(0.42f * a);
		if (sky) Sky.frost(g, x0, y0, x1, y1, r, a);
		body(Skin.night((sky ? 0.58f : 0.66f) * a));
		litBody(0.40f * lit * a);
		edge(Skin.white(0.17f * a * (1 - lit)));
		litEdge(lit * a);
		close();
	}

	/** The bright button for the one thing most people want. {@code lit} is how far the mouse has lit it. */
	public void bright(float x, float y, float w, float h, float a, float lit) {
		open(x, y, w, h, bend(w, h));
		int face = Skin.mix(Skin.accent(0f), 0xFFFFFFFF, 0.28f * lit);
		body(Skin.alpha(face, a));
		edge(Skin.alpha(Skin.mix(face, 0xFFFFFFFF, 0.35f), a));
		close();
	}

	/** The same as part of the pixel landscape: made of squares, with stepped corners and a thick lower edge. */
	public void gold(float x, float y, float w, float h, float a, float lit) {
		open(x, y, w, h, 0);
		int face = Skin.mix(Skin.accent(0f), 0xFFFFFFFF, 0.22f * lit), low = Skin.mix(Skin.accent(0.14f), Skin.rim(), 0.24f);
		rect(x0 + 2 * d, y1, x1 - 2 * d, y1 + 2 * d, Skin.alpha(0x7004060F, a));
		steps(2, Skin.alpha(Skin.rim(), a));
		x0 += d;
		y0 += d;
		x1 -= d;
		y1 -= d;
		steps(1, Skin.alpha(face, a));
		rect(x0 + d, y0, x1 - d, y0 + d, Skin.alpha(Skin.mix(face, 0xFFFFFFFF, 0.62f), a));
		rect(x0, y1 - 3 * d, x1, y1 - d, Skin.alpha(low, a));
		rect(x0 + d, y1 - d, x1 - d, y1, Skin.alpha(low, a));
		close();
	}

	private void steps(int n, int color) {
		for (int i = 0; i < n; i++) {
			int in = (n - i) * d;
			rect(x0 + in, y0 + i * d, x1 - in, y0 + (i + 1) * d, color);
			rect(x0 + in, y1 - (i + 1) * d, x1 - in, y1 - i * d, color);
		}
		rect(x0, y0 + n * d, x1, y1 - n * d, color);
	}

	/** A page that lies on top of another one. */
	public void dialog(int x, int y, int w, int h) {
		g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x8C060812);
		open(x, y, w, h, 12);
		shade(0.55f);
		body(0xF5151A30);
		edge(Skin.white(0.18f));
		close();
	}

	/** An area inside a pane; it brightens under the mouse. */
	public void card(String id, float x, float y, float w, float h) {
		float t = anim("k:" + id, hover((int) x, (int) y, (int) w, (int) h), 16);
		open(x, y, w, h, bend(w, h));
		body(Skin.white(0.055f + 0.045f * t));
		edge(Skin.white(0.07f + 0.13f * t));
		close();
	}

	/** The frame of a text box, and what goes into it while it is empty. */
	public void field(EditBox box, int x, int y, int w, int h) {
		boolean typing = box.isFocused();
		slab(x, y, w, h, h / 2f, Skin.white(typing ? 0.11f : 0.08f));
		if (typing) lit(x, y, w, h, h / 2f, 0.10f, 1f);
		else frame(x, y, w, h, h / 2f, Skin.white(0.10f));
		if (box.getValue().isEmpty()) // still there while the box waits for the first letter, next to the typing mark
			text(trim(box.getMessage().getString(), box.getWidth() - 7), box.getX() + (typing ? 7 : 0), box.getY(), Skin.white(typing ? 0.42f : 0.60f));
	}

	/** Shows where the Tab key is. */
	public void focus(String id, float x, float y, float w, float h) { focus(id, x, y, w, h, bend(w, h)); }

	public void focus(String id, float x, float y, float w, float h, float round) { if (focused(id)) frame(x - 2, y - 2, w + 4, h + 4, round + 2, Skin.TEXT); }

	public void bar(int x, int y, int w, int h, double part) {
		slab(x, y, w, h, h / 2f, Skin.white(0.16f));
		float full = (float) (w * Math.clamp(part, 0, 1));
		if (full >= h) lit(x, y, full, h, h / 2f, 1f, 0f);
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

	/** An icon with its middle at cx, cy, as large as {@code size}. */
	public void sign(Sign s, float cx, float cy, float size, int color) {
		if (color >>> 24 == 0) return;
		float dots = dots(), k = g.pose().m00() * dots;
		int n = Math.max(1, Math.round(size * k)), i = 0;
		while (i < ICON_SIZES.length - 1 && ICON_SIZES[i] < n * 0.96f) i++;
		int sheet = ICON_SIZES[i], u = s.ordinal() % Sign.ROW * sheet, v = s.ordinal() / Sign.ROW * sheet;
		if (Math.abs(sheet - n) < n * 0.05f) n = sheet; // then it is shown exactly as it was drawn
		int px = Math.round(cx * k + g.pose().m20() * dots - n / 2f), py = Math.round(cy * k + g.pose().m21() * dots - n / 2f);
		g.pose().pushMatrix();
		g.pose().identity().scale(1 / dots, 1 / dots);
		image(ICONS[i], px, py, n, n, u, v, sheet, sheet, Sign.ROW * sheet, Sign.ROWS * sheet, color);
		g.pose().popMatrix();
	}

	/** One of the pixel pictures, about {@code size} large; its pixels stay whole ones. With {@code deep} it has a hard shadow. */
	public void tool(Tool t, float cx, float cy, float size, int color, boolean deep) {
		if (deep) squares(TOOLS, cx, cy + size / t.size, size, t.ordinal() * 24, 0, t.size, Tool.values().length * 24, 24, Skin.alpha(0x9004060F, (color >>> 24) / 255f));
		squares(TOOLS, cx, cy, size, t.ordinal() * 24, 0, t.size, Tool.values().length * 24, 24, color);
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

	/** A square picture with round corners. The part of it is given in the picture's own pixels. */
	public void picture(Identifier tex, float x, float y, float size, float round, int u, int v, int part, int tw, int th) {
		open(x, y, size, size, round);
		if (part <= 16) { // the pixels of a skin stay whole ones
			int n = part * Math.max(1, Math.round((x1 - x0) / (float) part));
			x0 = (x0 + x1 - n) / 2;
			y0 = (y0 + y1 - n) / 2;
			x1 = x0 + n;
			y1 = y0 + n;
		}
		float one = part / (float) (x1 - x0);
		int left = x0, right = x1, top = y0;
		rows(y0, y1, r, (in, a, b) -> g.blit(GuiPipeline.TEXTURED, tex, left + in, a, (u + in * one) / one, (v + (a - top) * one) / one, right - left - 2 * in, b - a, right - left - 2 * in, b - a, Math.round(tw / one), Math.round(th / one), 0xFFFFFFFF));
		close();
	}

	interface Rows { void row(int in, int top, int bottom); }

	/** Goes through a shape with round corners in rows of real pixels; {@code in} is how much shorter a row is at both ends. */
	static void rows(int top, int bottom, int r, Rows out) {
		int from = 0, was = -1;
		for (int i = 0; i <= r; i++) {
			double h = r - i - 0.5;
			int in = i == r ? 0 : (int) Math.round(r - Math.sqrt(Math.max(0, r * (double) r - h * h)));
			if (in == was) continue;
			if (was >= 0 && i > from) {
				out.row(was, top + from, top + i);
				out.row(was, bottom - i, bottom - from);
			}
			from = i;
			was = in;
		}
		if (bottom - top > 2 * from) out.row(0, top + from, bottom - from);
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
		if (face == Skin.Face.CHUNKY && !Skin.has(face, s)) face = Skin.Face.MEDIUM;
		if (!Skin.has(face, s)) { // other alphabets: the game's own letters, enlarged
			Component c = Skin.heavy(s);
			float k = size / 8.4f, w = font.width(c) * k;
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

	/** The same with a shadow, for lettering that stands in the landscape. */
	public float largeOnSky(String s, float x, float base, float size, Skin.Face face, int color, float side, float most) {
		large(s, x, base + size * 0.09f, size, face, Skin.alpha(0xA004060F, (color >>> 24) / 255f), side, most);
		return large(s, x, base, size, face, color, side, most);
	}

	/** Pixel letters at twice the size that there is a font for, with a shadow, in the middle of x. For what can't be missed. */
	public void huge(String s, float x, float base, float size, int color) {
		float dots = dots(), one = g.pose().m00() * dots / 2;
		Component c = Skin.large(s, Skin.Face.CHUNKY, Skin.Face.CHUNKY.rung(size * one));
		int px = Math.round(x * one + g.pose().m20() * dots / 2 - font.width(c) / 2f), py = Math.round(base * one + g.pose().m21() * dots / 2) - 7, deep = Math.max(1, Math.round(size * one / 20));
		g.pose().pushMatrix();
		g.pose().identity().scale(2 / dots, 2 / dots);
		g.text(font, c, px + deep, py + deep, Skin.alpha(0xB004060F, (color >>> 24) / 255f), false);
		g.text(font, c, px, py, color, false);
		g.pose().popMatrix();
	}

	public int width(Component c) { return font.width(c); }

	public void text(Component c, int x, int y, int color) { g.text(font, c, x, y, color, false); }

	public void text(String s, int x, int y, int color) { text(Skin.body(s), x, y, color); }

	public void small(String s, int x, int y, int color) { text(Skin.small(s), x, y, color); }

	public void heavy(String s, int x, int y, int color) { text(Skin.heavy(s), x, y, color); }

	private static final int ASK = 24; // where a question at the top stands when nothing is in its way
	private int[][] taken = {}; // what the game itself draws there: left, top, right, bottom each, or null
	private int lowest = ASK;
	private float askY;
	private long asked;

	/** Where a question at the top can't stand, and how far down it may go. */
	public void taken(int lowest, int[]... places) {
		this.lowest = lowest;
		taken = places;
	}

	/** A question at the top of the game: who or what it is about, and the key that says yes. It goes down for what the game draws there itself. */
	public void ask(Sign sign, String who, String text, KeyMapping yes, String act, int screen) {
		Component key = Skin.heavy(yes.getTranslatedKeyMessage().getString()), name = Skin.heavy(trimHeavy(who, 90)), rest = Skin.body(text), does = Skin.body(act);
		int kw = Math.max(14, width(key) + 8), w = 26 + width(name) + width(rest) + 14 + kw + 5 + width(does) + 10, x = (screen - w) / 2, tx = x + 26, to = ASK;
		for (int[] r : taken) if (r != null && r[0] < x + w + 4 && r[2] > x - 4) to = Math.max(to, r[3] + 4);
		to = Math.max(ASK, Math.min(to, lowest));
		long now = Util.getMillis();
		askY = now - asked > 500 ? to : askY + (to - askY) * (1 - (float) Math.exp(-9 * dt));
		asked = now;
		int y = Math.round(askY);
		pane(x, y, w, 22, 1, 0);
		sign(sign, x + 14, y + 11, 12, Skin.TEXT);
		text(name, tx, y + 7, Skin.TEXT);
		tx += width(name);
		text(rest, tx, y + 7, Skin.TEXT);
		tx += width(rest) + 14;
		slab(tx, y + 4, kw, 14, 3, Skin.white(0.16f));
		frame(tx, y + 4, kw, 14, 3, Skin.white(0.3f));
		text(key, tx + (kw - width(key)) / 2, y + 7, Skin.TEXT);
		text(does, tx + kw + 5, y + 7, Skin.SUN);
	}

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
		int tw = c == null ? 0 : font.width(c), sw = sign == null ? 0 : c == null ? 11 : 15, all = tw + sw;
		if (w <= 0) w = all + 20;
		float t = anim("b:" + id, enabled && (hover(x, y, w, h) || focused(id)), 18);
		int ink = enabled ? Skin.TEXT : Skin.white(0.38f);
		if (!enabled) {
			slab(x, y, w, h, Skin.white(0.05f));
			frame(x, y, w, h, Skin.white(0.07f));
		} else switch (kind) {
			case PRIMARY -> {
				bright(x, y, w, h, 1f, t);
				ink = Skin.ink();
			}
			case GHOST -> {
				if (t > 0) slab(x, y, w, h, Skin.white(0.12f * t));
				ink = Skin.white(0.80f + 0.20f * t);
			}
			case DANGER -> {
				slab(x, y, w, h, Skin.mix(0x40FF5A50, 0xF0D8404A, t));
				frame(x, y, w, h, Skin.mix(0x70FF8A80, 0xFFFFA79E, t));
				ink = Skin.mix(Skin.WARN, Skin.TEXT, t);
			}
			default -> {
				slab(x, y, w, h, Skin.white(0.09f));
				frame(x, y, w, h, Skin.white(0.13f * (1 - t)));
				lit(x, y, w, h, 0.40f * t, t);
			}
		}
		focus(id, x, y, w, h);
		int cx = x + (w - all) / 2;
		if (sign != null) sign(sign, cx + 5.5f, y + h / 2f, 11, ink);
		if (c != null) text(c, cx + sw, y + (h - 8) / 2, ink);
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
			slab(x, y, w, h, Skin.white(enabled ? 0.09f : 0.05f));
			frame(x, y, w, h, Skin.white((enabled ? 0.13f : 0.07f) * (1 - (enabled ? t : 0))));
			if (enabled) lit(x, y, w, h, 0.40f * t, t);
		}
		focus(id, x, y, w, h);
		text(c, x + (w - font.width(c)) / 2, y + (h - 8) / 2, ink);
		if (enabled) zone(id, x, y, w, h, act);
	}

	/** One choice out of a row of them. */
	public int chip(String id, String label, boolean on, int x, int y, Runnable act) {
		Component c = Skin.body(label);
		int w = chipWidth(label), h = 15;
		float t = anim("c:" + id, hover(x, y, w, h) || focused(id), 18);
		if (on) lit(x, y, w, h, h / 2f, 0.45f, 1f);
		else if (t > 0) slab(x, y, w, h, h / 2f, Skin.white(0.12f * t));
		focus(id, x, y, w, h, h / 2f);
		text(c, x + (w - font.width(c)) / 2, y + 3, Skin.white(on ? 1f : 0.76f + 0.24f * t));
		zone(id, x, y, w, h, act);
		return w;
	}

	public int chipWidth(String label) { return font.width(Skin.body(label)) + 13; }

	/** The on/off switch. */
	public void toggle(String id, boolean on, int x, int y) {
		float t = anim("t:" + id, on, 16);
		open(x, y, 20, 11, 5.5f);
		body(Skin.white(0.20f));
		litBody(t);
		int high = y1 - y0, gap = Math.max(1, Math.round(high * 0.136f)), n = high - 2 * gap; // the same room above and below the knob
		x0 += gap + Math.round((x1 - x0 - high) * t);
		x1 = x0 + n;
		y0 += gap;
		y1 = y0 + n;
		r = n / 2;
		body(0xFFFFFFFF);
		close();
	}

	public void slider(String id, int x, int y, int w, double value, DoubleConsumer change) {
		int h = 11;
		float kx = x + (float) ((w - 9) * Math.clamp(value, 0, 1));
		slab(x, y + 4, w, 3, 1.5f, Skin.white(0.20f));
		if (kx > x + 1) lit(x, y + 4, kx - x + 4.5f, 3, 1.5f, 1f, 0f);
		slab(kx, y + 1, 9, 9, 4.5f, 0xFFFFFFFF);
		drag(id, x, y, w, h, change);
	}

	private void drag(String id, int x, int y, int w, int h, DoubleConsumer change) {
		focus(id, x, y, w, h, h / 2f);
		building.add(new Zone(id, x, y, w, h, null, null, m -> change.accept(Math.clamp((m - x - 4.5) / (w - 9), 0, 1))));
	}

	public static final Identifier HUES = Oxygen.id("textures/gui/hues.png"), TONES = Oxygen.id("textures/gui/tones.png"), WHEEL = Oxygen.id("textures/gui/wheel.png");

	/** A strip of colors to pick one from. {@code under} lies below the picture, unless it is 0; {@code now} is the color that has been picked. */
	public void strip(String id, Identifier colors, int under, int x, int y, int w, double value, int now, DoubleConsumer change) {
		float kx = x + (float) ((w - 9) * Math.clamp(value, 0, 1));
		if (under != 0) slab(x, y + 2, w, 7, 3.5f, under);
		image(colors, x, y + 2, w, 7, 0xFFFFFFFF);
		slab(kx, y + 1, 9, 9, 4.5f, 0xFFFFFFFF);
		slab(kx + 1.5f, y + 2.5f, 6, 6, 3, now);
		drag(id, x, y, w, 11, change);
	}

	/** One color to pick, running into a second one from left to right. */
	public void swatch(String id, int color, int to, boolean on, int x, int y, int s, String name, Runnable act) {
		boolean hot = hover(x, y, s, s);
		float more = hot ? 0.25f : 0;
		if (on || focused(id)) frame(x - 2, y - 2, s + 4, s + 4, s / 2f + 2, Skin.TEXT);
		open(x, y, s, s, s / 2f);
		r = (x1 - x0) / 2;
		x1 = x0 + 2 * r;
		y1 = y0 + 2 * r;
		int step = Math.max((int) Math.ceil(dots()), r / 6);
		for (int i = 0, n; i < r; i += n) {
			n = piece(i, r, step);
			float t = (i + n / 2f) / (x1 - x0);
			for (int c = 0; c < 4; c++) corner(0, i, n, c % 2 == 1, c > 1, Skin.mix(Skin.mix(color, to, c % 2 == 1 ? 1 - t : t), 0xFFFFFFFF, more));
		}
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

	public void endScroll(String id, int x, int y, int w, int h, int contentHeight) { endScroll(id, x, y, w, h, contentHeight, 0); }

	/** The same for a list that goes on to the edge of its page. {@code foot} is the room that stays free there when it is scrolled to its end. */
	public void endScroll(String id, int x, int y, int w, int h, int contentHeight, int foot) {
		g.disableScissor();
		clipped = false;
		int max = Math.max(0, contentHeight + foot - h);
		float to = Math.clamp(scrolls.getOrDefault(id, 0f), 0, max);
		scrolls.put(id, to);
		float now = scrolls.getOrDefault(id + "~", 0f);
		now += (to - now) * (1 - (float) Math.exp(-22 * dt));
		if (Math.abs(to - now) < 0.5f) now = to;
		scrolls.put(id + "~", now);
		buildingScrollers.add(new Scroller(id, x, y, w, h, max));
		if (max > 0) {
			int track = h - foot, bh = Math.max(14, track * h / (contentHeight + foot)), by = y + Math.round((track - bh) * now / max);
			slab(x + w - 2.5f, by, 2.5f, bh, 1.25f, Skin.white(0.34f));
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

	/** For the picture tests: clicks only say here which button they would have pressed. */
	public static Consumer<String> probe;

	public boolean click(double x, double y, int button) {
		x /= scale;
		y /= scale;
		for (Zone z : zones.reversed()) {
			if (!z.has(x, y)) continue;
			if (probe != null) {
				probe.accept(z.id);
				return true;
			}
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
		for (Zone z : zones) if (z.click != null || z.drag != null) b.append(" | ").append(z.id).append(" @").append(Math.round((z.x + z.w / 2f) * scale)).append(',').append(Math.round((z.y + z.h / 2f) * scale));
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
