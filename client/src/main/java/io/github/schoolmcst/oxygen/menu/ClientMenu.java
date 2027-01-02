package io.github.schoolmcst.oxygen.menu;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Aura;
import io.github.schoolmcst.oxygen.cosmetics.Cosmetics;
import io.github.schoolmcst.oxygen.cosmetics.Dance;
import io.github.schoolmcst.oxygen.cosmetics.Look;
import io.github.schoolmcst.oxygen.cosmetics.Person;
import io.github.schoolmcst.oxygen.cosmetics.Skins;
import io.github.schoolmcst.oxygen.cosmetics.Wear;
import io.github.schoolmcst.oxygen.features.Crosshair;
import io.github.schoolmcst.oxygen.features.Feature;
import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.features.Lens;
import io.github.schoolmcst.oxygen.features.HudEditor;
import io.github.schoolmcst.oxygen.features.HudFeature;
import io.github.schoolmcst.oxygen.features.Option;
import io.github.schoolmcst.oxygen.features.NewYear;
import io.github.schoolmcst.oxygen.features.Outline;
import io.github.schoolmcst.oxygen.features.OutlineView;
import io.github.schoolmcst.oxygen.features.Quality;
import io.github.schoolmcst.oxygen.features.Sets;
import io.github.schoolmcst.oxygen.photo.StudioScreen;
import io.github.schoolmcst.oxygen.servers.Relay;
import io.github.schoolmcst.oxygen.servers.ServersScreen;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Sky;
import io.github.schoolmcst.oxygen.ui.Ui;
import io.github.schoolmcst.oxygen.worlds.PacksScreen;
import io.github.schoolmcst.oxygen.worlds.ShaderScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The menu behind the right Shift key: features as tiles, cosmetics, crosshair and looks, with a bar on top to get around. */
public final class ClientMenu extends OxScreen {
	public enum Page {
		FEATURES("Features", Sign.SLIDERS), COSMETICS("Cosmetics", Sign.SHIRT), CROSSHAIR("Crosshair", Sign.AIM), LOOK("Look", Sign.BRUSH);

		final String label;
		final Sign sign;

		Page(String label, Sign sign) {
			this.label = label;
			this.sign = sign;
		}
	}

	/** What hangs in the wardrobe. */
	private enum Rail { SKINS, CAPES, HATS, PETS, WINGS, AURAS, TRAILS, DANCES }

	private static Page lastPage = Page.FEATURES;
	private static Feature.Group group;
	private static boolean sets, fresh;
	private static Rail rail = Rail.CAPES;

	private Page page;
	private Feature open;
	private EditBox search, player;
	private boolean adding, asking;
	private Skins.Skin leaving;
	private float turn = 25;
	private boolean turning;
	private int px, py, pw, ph, cx, cy, cw, ch;

	public ClientMenu(Screen back, Page page) {
		super("OXYGEN", back);
		this.page = page == null ? lastPage : page;
	}

	private static final int BAR = 27, FOOT = 10;

	private void layout() {
		pw = Math.min(width - 16, 470);
		ph = Math.min(height - 16, 300);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		cx = px + 12;
		cy = py + BAR + 10;
		cw = pw - 24;
		ch = ph - BAR - 21;
	}

	@Override
	protected void init() {
		layout();
		String was = search == null ? "" : search.getValue();
		search = box(cx + cw - 180, cy + 5, 90, "Search", 40);
		search.setValue(was);
		search.setResponder(s -> ui.resetScroll("features"));
		addRenderableWidget(search);
		String who = player == null ? "" : player.getValue();
		player = box(width / 2 - 92, height / 2 - 23, 176, "Name of a player", 16);
		player.setValue(who);
		addRenderableWidget(player);
	}

	private void show(Page p) {
		page = lastPage = p;
		open = null;
		adding = false;
		Person.trying = null;
		setFocused(null);
	}

	@Override
	public void removed() {
		Person.trying = null;
		super.removed();
	}

	@Override
	protected void paint(Ui ui) {
		layout();
		search.setVisible(page == Page.FEATURES && open == null);
		player.setVisible(adding);
		ui.page(px, py, pw, ph);

		// ---- the bar
		ui.rule(px + 1, py + BAR, pw - 2, Skin.white(0.12f));
		boolean wide = pw >= 360;
		int x = px + 11;
		if (pw >= 462) x += Math.round(88 * ui.wordmark(x, py + 6.5f, 0.7f, 1f)) + 9;
		for (Page p : Page.values()) x = tab("nav" + p.name(), p.sign, p.label, page == p, wide || page == p, x, () -> show(p));
		x = px + pw - 8 - 18;
		square("close", Sign.CROSS, "Close", x, this::onClose);
		square("navworlds", Sign.PICKAXE, "Modded worlds", x - 21, () -> minecraft.gui.setScreen(new PacksScreen(this)));
		square("navservers", Sign.RACK, "Servers", x - 42, () -> minecraft.gui.setScreen(new ServersScreen(this)));
		if (StudioScreen.possible(minecraft)) square("navphoto", Sign.PHOTO, "Photo mode", x - 63, () -> minecraft.gui.setScreen(new StudioScreen(null)));

		switch (page) {
			case FEATURES -> {
				if (open != null) sheet(ui);
				else features(ui);
			}
			case COSMETICS -> cosmetics(ui);
			case CROSSHAIR -> crosshair(ui);
			case LOOK -> look(ui);
		}
	}

	private int tab(String id, Sign sign, String label, boolean on, boolean named, int x, Runnable act) {
		int y = py + 5, h = 18, w = named ? ui.width(Skin.heavy(label)) + 30 : 22;
		float t = ui.anim("n:" + id, ui.hover(x, y, w, h) || ui.focused(id), 18);
		if (on) ui.lit(x, y, w, h, 0.42f, 1f);
		else if (t > 0) ui.slab(x, y, w, h, Skin.white(0.12f * t));
		int ink = Skin.white(on ? 1f : 0.76f + 0.24f * t);
		ui.sign(sign, x + 11.5f, y + h / 2f, 11, ink);
		if (named) ui.heavy(label, x + 21, y + 5, ink);
		else if (ui.hover(x, y, w, h)) ui.tip(label);
		ui.focus(id, x, y, w, h);
		ui.zone(id, x, y, w, h, act);
		return x + w + 2;
	}

	private void square(String id, Sign sign, String name, int x, Runnable act) {
		int y = py + 5, s = 18;
		float t = ui.anim("n:" + id, ui.hover(x, y, s, s) || ui.focused(id), 18);
		if (t > 0) ui.slab(x, y, s, s, Skin.white(0.12f * t));
		ui.sign(sign, x + s / 2f, y + s / 2f, 11, Skin.white(0.76f + 0.24f * t));
		if (ui.hover(x, y, s, s)) ui.tip(name);
		ui.focus(id, x, y, s, s);
		ui.zone(id, x, y, s, s, act);
	}

	// ---------------------------------------------------------------- features

	private void features(Ui ui) {
		int x = cx, sw = Math.min(108, cw / 3);
		x += ui.chip("g:all", "All", group == null && !sets && !fresh, x, cy + 2, () -> pick(null)) + 2;
		x += ui.chip("g:new", "New", fresh, x, cy + 2, () -> {
			pick(null);
			fresh = true;
		}) + 2;
		for (Feature.Group g : Feature.Group.values()) x += ui.chip("g:" + g, g.label, group == g && !sets, x, cy + 2, () -> pick(g)) + 2;
		x += ui.chip("g:sets", "Sets", sets, x, cy + 2, () -> {
			pick(null);
			sets = true;
		}) + 2;
		boolean narrow = cw < 360;
		int mw = narrow ? 19 : 78, mx = cx + cw - mw, sx = mx - 5 - sw;
		if (sx < x + 4) sw = Math.max(40, mx - 5 - (sx = x + 4));
		search.setX(sx + 20);
		search.setY(cy + 6);
		search.setWidth(sw - 28);
		ui.field(search, sx, cy, sw, 19);
		ui.sign(Sign.SEARCH, sx + 11, cy + 9.5f, 9, Skin.white(0.7f));
		ui.button("move", narrow ? Sign.SCREEN : null, narrow ? null : "Move HUD", mx, cy, mw, 19, Ui.Kind.GLASS, true, () -> minecraft.gui.setScreen(new HudEditor(this)));
		if (narrow && ui.hover(mx, cy, mw, 19)) ui.tip("Move HUD");

		String q = search.getValue().trim().toLowerCase(Locale.ROOT);
		if (sets && q.isEmpty()) {
			sets(ui);
			return;
		}
		List<Feature> list = new ArrayList<>();
		for (Feature f : Features.ALL) {
			if (q.isEmpty() && (group != null && f.group != group || fresh && !Features.NEW.contains(f.id))) continue;
			if (q.isEmpty() || (f.name + " " + f.blurb).toLowerCase(Locale.ROOT).contains(q)) list.add(f);
		}
		int ly = cy + 26, lh = ch - 26 + FOOT, cols = Math.max(2, (cw - 3) / 86), colW = (cw - 7 - (cols - 1) * 5) / cols, rowH = 62;
		int off = ui.startScroll("features", cx, ly, cw, lh);
		for (int i = 0; i < list.size(); i++) tile(ui, list.get(i), cx + (i % cols) * (colW + 5), ly - off + (i / cols) * (rowH + 5), colW, rowH, ly);
		if (list.isEmpty()) ui.center(Skin.body("Nothing called that. Try zoom, ping or armor."), cx + cw / 2, ly + 30, Skin.MUTED);
		ui.endScroll("features", cx, ly, cw, lh, (list.size() + cols - 1) / cols * (rowH + 5) - 5, FOOT);
	}

	/** Several features with one click. */
	private void sets(Ui ui) {
		List<Sets.Kit> all = Sets.all();
		int ly = cy + 26, lh = ch - 26 + FOOT, cols = Math.max(2, (cw - 3) / 116), w = (cw - 7 - (cols - 1) * 5) / cols, h = 72;
		int off = ui.startScroll("sets", cx, ly, cw, lh);
		for (int i = 0; i < all.size(); i++) {
			Sets.Kit k = all.get(i);
			int x = cx + i % cols * (w + 5), y = ly - off + i / cols * (h + 5);
			String id = "set:" + k.id();
			boolean on = Sets.on(k);
			ui.card(id, x, y, w, h);
			if (on) ui.lit(x, y, w, h, 0.30f, 1f);
			ui.sign(k.sign(), x + w / 2f, y + 20, 20, Skin.TEXT);
			ui.center(Skin.heavy(k.name()), x + w / 2, y + 37, Skin.TEXT);
			ui.center(Skin.small(ui.trimSmall(k.blurb(), w - 8)), x + w / 2, y + h - 19, Skin.MUTED);
			ui.focus(id, x, y, w, h);
			ui.zone(id, x, y, w, h, () -> Sets.use(k));
		}
		ui.endScroll("sets", cx, ly, cw, lh, (all.size() + cols - 1) / cols * (h + 5) - 5, FOOT);
	}

	private void pick(Feature.Group g) {
		sets = fresh = false;
		group = g;
		ui.resetScroll("features");
	}

	/** A click switches it on or off, a click on the wheel or the right button opens its settings. */
	private void tile(Ui ui, Feature f, int x, int y, int w, int h, int top) {
		if (y > cy + ch + FOOT || y + h < top) return;
		String id = "f:" + f.id;
		boolean on = f.on(), hot = ui.hover(x, y, w, h) || ui.focused(id), more = !f.options().isEmpty() || f instanceof HudFeature;
		float t = ui.anim("k:" + id, hot, 16), o = ui.anim("o:" + id, on, 14);
		ui.slab(x, y, w, h, Skin.white(0.055f + 0.045f * t));
		ui.lit(x, y, w, h, 0.30f * o, 0);
		ui.frame(x, y, w, h, Skin.white((0.07f + 0.16f * t) * (1 - o)));
		ui.lit(x, y, w, h, 0, o);
		ui.sign(f.sign, x + w / 2f, y + 19, 20, Skin.white(on ? 1f : 0.78f + 0.22f * t));
		ui.center(Skin.heavy(ui.trimHeavy(f.name, w - 6)), x + w / 2, y + 35, Skin.white(on ? 1f : 0.90f + 0.10f * t));
		ui.center(Skin.small(on ? "On" : "Off"), x + w / 2, y + h - 15, Skin.white(on ? 0.92f : 0.55f));
		ui.zone(id, x, y, w, h, () -> f.set(!f.on()), more ? () -> open = f : null);
		if (hot) ui.tip(f.blurb);
		if (more) {
			int gx = x + w - 17, gy = y + 3;
			boolean gh = ui.hover(gx, gy, 14, 14);
			if (gh) {
				ui.slab(gx, gy, 14, 14, Skin.white(0.18f));
				ui.tip("Settings");
			}
			ui.sign(Sign.GEAR, gx + 7, gy + 7, 9, Skin.white(gh ? 1f : 0.45f + 0.30f * t));
			ui.zone("o:" + f.id, gx, gy, 14, 14, () -> open = f);
		}
		ui.focus(id, x, y, w, h);
	}

	/** Settings of one feature. */
	private void sheet(Ui ui) {
		ui.button("sheetback", Sign.BACK, null, cx, cy, 19, 19, Ui.Kind.GLASS, true, () -> open = null);
		ui.sign(open.sign, cx + 34, cy + 9.5f, 14, Skin.TEXT);
		ui.text(Skin.title(open.name), cx + 47, cy + 1, Skin.TEXT);
		ui.small(ui.trimSmall(open.blurb, cw - 90), cx + 47, cy + 13, Skin.MUTED);
		ui.toggle("sheetsw", open.on(), cx + cw - 30, cy + 4);
		ui.zone("sheetswitch", cx + cw - 33, cy + 1, 26, 17, () -> open.set(!open.on()));
		if (open.group == Feature.Group.VIEW && minecraft.level != null) {
			ui.button("peek", Sign.EYE, null, cx + cw - 58, cy, 19, 19, Ui.Kind.GLASS, true, () -> peeking = true);
			if (ui.hover(cx + cw - 58, cy, 19, 19)) ui.tip("Hold to see the game");
		}
		if (open == Features.OUTLINE) {
			outline(ui);
			return;
		}
		int top = cy + 30, high = ch - 30, all = cw;
		if (open == Features.DEPTH && cw >= 300) { // you, to see what it does
			int side = Math.min(130, cw / 3);
			ui.pane(cx + cw - side, top, side, high, 1, 0);
			turn += 0.35f;
			float tall = Math.min(high * 0.84f, side * 1.5f);
			Person.draw(ui.g, cx + cw - side / 2f, top + high / 2f + tall * 0.52f, tall, turn, 0, 0);
			cw -= side + 8;
		}
		int y = top - ui.startScroll("sheet" + open.id, cx, top, cw, high + FOOT), start = y, inner = cw;
		cw -= 7; // room for the bar at the side
		if (open == Features.COLORS) y = looks(ui, y);
		for (Option o : open.options()) if (!(open == Features.COLORS && o instanceof Option.Pick)) y = option(ui, o, y);
		if (open instanceof HudFeature h) {
			y = row(ui, "Size", y);
			ui.slider("size", cx + cw - 152, y - 20, 110, (h.scale() - 0.5) / 2.5, v -> h.resize((float) (0.5 + v * 2.5)));
			ui.right(Skin.body(Math.round(h.scale() * 100) + "%"), cx + cw - 10, y - 19, Skin.TEXT);
			ui.button("mv", "Move it", cx, y + 6, 72, 19, Ui.Kind.PRIMARY, true, () -> {
				h.set(true);
				minecraft.gui.setScreen(new HudEditor(this));
			});
			ui.button("rs", "Put it back", cx + 78, y + 6, 82, 19, Ui.Kind.GLASS, true, h::resetPlace);
			y += 31;
		}
		cw = inner;
		ui.endScroll("sheet" + open.id, cx, top, cw, high + FOOT, y - 4 - start, FOOT);
		cw = all;
	}

	private static final Identifier LOOKS = Oxygen.id("textures/gui/looks.png");

	/** One small scene in every look. tools/looks.py mixes them with the same numbers as the game. */
	private int looks(Ui ui, int y) {
		int row = cw >= 300 ? 5 : 4, gap = 6, wide = (cw - (row - 1) * gap) / row, high = wide * 11 / 18, n = Lens.LOOKS.size(), now = Math.floorMod(Config.integer("f.colors.look", 1), n);
		for (int i = 0; i < n; i++) {
			int look = i, x = cx + i % row * (wide + gap), ty = y + i / row * (high + 19);
			boolean on = i == now && open.on();
			float t = ui.anim("look" + i, ui.hover(x, ty, wide, high + 13), 16);
			ui.image(LOOKS, x, ty, wide, high, i % 5 * 216, i / 5 * 132, 216, 132, 1080, (n + 4) / 5 * 132, Skin.white(0.86f + 0.14f * Math.max(t, on ? 1 : 0)));
			if (on) ui.lit(x - 1, ty - 1, wide + 2, high + 2, wide / 14f, 0, 1);
			ui.center(Skin.small(Lens.LOOKS.get(i).name()), x + wide / 2, ty + high + 4, on ? Skin.TEXT : Skin.MUTED);
			ui.zone("look" + i, x, ty, wide, high + 13, () -> {
				Config.set("f.colors.look", look);
				open.set(true);
			});
		}
		return y + (n + row - 1) / row * (high + 19) + 4;
	}

	/** While the eye is held down, there is only the game. */
	private boolean peeking;

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		if (!peeking) super.extractBackground(g);
	}

	private OutlineView island;

	/** The block outline has more to set than others, and a small island next to it that shows what comes of it. */
	private void outline(Ui ui) {
		if (island == null) island = new OutlineView();
		int top = cy + 30, high = ch - 30, x = cx, all = cw, side = Math.min(160, cw * 9 / 25);
		if (cw >= 360) {
			island.draw(ui, cx, top, side, high);
			cx += side + 8;
			cw -= side + 8;
		} else {
			side = Math.clamp(high * 2 / 5, 44, 84);
			island.draw(ui, cx, top, cw, side);
			top += side + 5;
			high -= side + 5;
		}
		int y = top - ui.startScroll("outline", cx, top, cw, high + FOOT), start = y, style = Outline.style(), paint = Outline.paint();
		cw -= 7; // room for the bar at the side
		y = choice(ui, "Style", "f.outline.style", Outline.STYLES, style, null, y);
		y = choice(ui, "Colors", "f.outline.paint", List.of("One", Skin.accentName(), "Rainbow", "Block"), paint, List.of("Always the same", "Like your menu", "Goes through all of them", "What the block looks like"), y);
		for (Option o : open.options()) if (!(o instanceof Option.Color && paint != Outline.ONE) && !(style == Outline.FILL && o.label().equals("Thickness"))) y = option(ui, o, y);
		cw += 7;
		ui.endScroll("outline", cx, top, cw, high + FOOT, y - 4 - start, FOOT);
		cx = x;
		cw = all;
	}

	/** A row with everything there is to choose from, for what is changed more often than once. */
	private int choice(Ui ui, String label, String key, List<String> names, int now, List<String> tips, int y) {
		int next = row(ui, label, y), x = cx + cw - 5;
		for (int i = names.size() - 1; i >= 0; i--) {
			int k = i, w = ui.chipWidth(names.get(i));
			x -= w;
			ui.chip("op" + key + i, names.get(i), i == now, x, y + 4, () -> Config.set(key, k));
			if (tips != null && ui.hover(x, y + 4, w, 15)) ui.tip(tips.get(i));
			x -= 1;
		}
		return next;
	}

	private int row(Ui ui, String label, int y) {
		ui.slab(cx, y, cw, 22, Skin.white(0.055f));
		ui.frame(cx, y, cw, 22, Skin.white(0.07f));
		ui.text(label, cx + 11, y + 7, Skin.TEXT);
		return y + 26;
	}

	private int option(Ui ui, Option o, int y) {
		int next = row(ui, o.label(), y), rx = cx + cw - 10;
		switch (o) {
			case Option.Flip f -> {
				boolean v = Config.bool(f.key(), f.def());
				ui.toggle("op" + f.key(), v, rx - 20, y + 5);
				ui.zone("opz" + f.key(), cx, y, cw, 22, () -> Config.set(f.key(), !v));
			}
			case Option.Slide s -> {
				double v = Config.num(s.key(), s.def());
				ui.slider("op" + s.key(), rx - 142, y + 6, 110, (v - s.min()) / (s.max() - s.min()),
						t -> Config.set(s.key(), Math.round((s.min() + t * (s.max() - s.min())) / s.step()) * s.step()));
				ui.right(Skin.body(s.show().apply(v)), rx, y + 7, Skin.TEXT);
			}
			case Option.Pick p -> {
				int i = Math.floorMod(Config.integer(p.key(), p.def()), p.names().size());
				ui.button("op" + p.key(), p.names().get(i), rx - 84, y + 3, 88, 16, Ui.Kind.GLASS, true, () -> Config.set(p.key(), (i + 1) % p.names().size()));
			}
			case Option.Color c -> {
				boolean menus = c.key().equals("look.accent"); // those are pictures, there can't be others
				int n = Skin.ACCENTS.length + (menus ? 0 : 1);
				colors(ui, c.key(), c.def(), menus, rx - n * 16 + 5, y + 5);
				if (!menus && Config.integer(c.key(), c.def()) == Skin.ACCENTS.length) return own(ui, c.key(), next);
			}
			case Option.Act a -> ui.button("act" + a.label(), a.button(), rx - 56, y + 3, 60, 16, Ui.Kind.GLASS, true, a.run());
		}
		return next;
	}

	private void colors(Ui ui, String key, int def, boolean menus, int x, int y) {
		int n = Skin.ACCENTS.length, now = Config.integer(key, def);
		if (menus || now != n) now = Math.floorMod(now, n);
		for (int i = 0; i < n; i++) {
			int k = i, c = menus ? Skin.end(i, 0) : Skin.ACCENTS[i], c2 = menus ? Skin.end(i, 1) : Skin.mix(c, Skin.NIGHT, 0.16f); // the menus run from one color into another
			ui.swatch("col" + key + i, c, c2, i == now, x + i * 16, y, 11, menus ? Skin.GRADIENT_NAMES[i] : Skin.ACCENT_NAMES[i], () -> Config.set(key, k));
		}
		if (menus) return;
		String id = "col" + key + n;
		int wx = x + n * 16;
		ui.swatch(id, 0xFF808080, 0xFF808080, now == n, wx, y, 11, "Any color", () -> Config.set(key, n));
		ui.image(Ui.WHEEL, wx, y, 11, 11, 0xFFFFFFFF);
	}

	/** Two strips for a color of your own: which one, and how light or dark. */
	private int own(Ui ui, String key, int y) {
		int next = row(ui, "Your color", y), w = Math.min(110, (cw - 88) / 2), x = cx + cw - 9 - w;
		double hue = Config.num(key + ".hue", 0.52), tone = Config.num(key + ".tone", 0.5);
		ui.strip("hue" + key, Ui.HUES, 0, x - w - 7, y + 6, w, hue, Skin.own(hue, 0.5), v -> Config.set(key + ".hue", Math.round(v * 200) / 200.0));
		ui.strip("tone" + key, Ui.TONES, Skin.own(hue, 0.5), x, y + 6, w, tone, Skin.own(hue, tone), v -> Config.set(key + ".tone", Math.round(v * 100) / 100.0));
		return next;
	}

	// ---------------------------------------------------------------- cosmetics

	private void cosmetics(Ui ui) {
		int x = cx;
		for (Rail r : Rail.values()) x += ui.chip("w:" + r, r.name().charAt(0) + r.name().substring(1).toLowerCase(Locale.ROOT), rail == r, x, cy + 2, () -> {
			rail = r;
			leaving = null;
			Person.trying = null;
			ui.resetScroll("wear");
		}) + 2;
		int pv = Math.min(118, cw / 3), gw = cw - pv - 8, ly = cy + 25, lh = ch - 25;
		int off = ui.startScroll("wear", cx, ly, gw, lh + FOOT), y = ly - off, total;
		if (rail == Rail.SKINS) total = skins(ui, y, gw);
		else if (rail == Rail.DANCES) total = dances(ui, y, gw, ly, lh);
		else if (rail == Rail.CAPES) {
			int cols = Math.max(3, gw / 56), w = (gw - 6 - (cols - 1) * 5) / cols, h = 78;
			for (int i = 0; i < Cosmetics.CAPES.size(); i++) {
				Cosmetics.Cape c = Cosmetics.CAPES.get(i);
				int bx = cx + (i % cols) * (w + 5), by = y + (i / cols) * (h + 5);
				item(ui, "cape", c.id(), c.name(), bx, by, w, h);
				int iw = 32, ih = 51;
				cape(ui, c, bx + (w - iw) / 2, by + 7, iw, ih);
			}
			total = (Cosmetics.CAPES.size() + cols - 1) / cols * (h + 5) - 5;
		} else if (rail == Rail.HATS || rail == Rail.PETS) {
			List<Wear.Thing> all = rail == Rail.HATS ? Wear.HATS : Wear.PETS;
			for (int i = 0; i < all.size(); i++) {
				Wear.Thing t = all.get(i);
				thing(ui, rail == Rail.HATS ? "hat" : "pet", t.id(), t.name(), Wear.SHEET, t.place(), Wear.pictures(), i, y, gw);
			}
			total = rows(all.size(), gw);
		} else {
			String slot = rail == Rail.TRAILS ? "trail" : rail == Rail.AURAS ? "aura" : "extra";
			int first = switch (rail) { // on the sheet
				case TRAILS -> Cosmetics.EXTRAS.size();
				case AURAS -> Cosmetics.EXTRAS.size() + Cosmetics.TRAILS.size();
				default -> 0;
			}, of = Cosmetics.EXTRAS.size() + Cosmetics.TRAILS.size() + Aura.ALL.size(), n = 0;
			List<String[]> all = switch (rail) {
				case TRAILS -> Cosmetics.TRAILS.stream().map(t -> new String[]{t.id(), t.name()}).toList();
				case AURAS -> Aura.ALL.stream().map(t -> new String[]{t.id(), t.name()}).toList();
				default -> Cosmetics.EXTRAS.stream().map(t -> new String[]{t.id(), t.name()}).toList();
			};
			for (String[] a : all) thing(ui, slot, a[0], a[1], Cosmetics.MARKS, first + n, of, n++, y, gw);
			total = rows(all.size(), gw);
		}
		ui.endScroll("wear", cx, ly, gw, lh + FOOT, total, FOOT);

		int vx = cx + gw + 8;
		ui.slab(vx, ly, pv, lh, Skin.white(0.055f));
		ui.frame(vx, ly, pv, lh, Skin.white(0.07f));
		if (!turning) turn += 0.35f;
		boolean trying = rail == Rail.SKINS && Person.trying != null;
		person(ui, vx + 1, ly + 1, pv - 2, lh - (trying ? 48 : rail == Rail.SKINS ? 26 : 42));
		if (trying) {
			Skins.Skin s = Person.trying;
			boolean slim = s.slim();
			ui.small("Thin arms", vx + 9, ly + lh - 42, Skin.MUTED);
			ui.toggle("thin", slim, vx + pv - 28, ly + lh - 44);
			ui.zone("thinz", vx + 4, ly + lh - 47, pv - 8, 17, () -> s.slim(!slim));
			ui.button("wearit", Skins.busy ? "One moment…" : "Wear it", vx + 6, ly + lh - 26, pv - 12, 20, Ui.Kind.PRIMARY, !Skins.busy, () -> Skins.wear(s));
		} else {
			String hint = rail != Rail.DANCES || minecraft.player == null ? "Drag to turn" : Relay.works() ? "OXYGEN friends see it" : "Only you see it here";
			ui.center(Skin.small(hint), vx + pv / 2, ly + lh - (rail == Rail.SKINS ? 26 : 40), Skin.MUTED);
			if (rail == Rail.SKINS) ui.center(Skin.small("Everybody sees this"), vx + pv / 2, ly + lh - 15, Skin.MUTED);
			else if (rail == Rail.DANCES) {
				if (dancing == null || minecraft.player == null) ui.center(Skin.small("Hold " + Oxygen.danceKey.getTranslatedKeyMessage().getString() + " in the game"), vx + pv / 2, ly + lh - 19, Skin.MUTED);
				else {
					ui.button("posephoto", Sign.PHOTO, null, vx + pv - 22, ly + 5, 17, 17, Ui.Kind.GLASS, true, () -> minecraft.gui.setScreen(StudioScreen.with(dancing)));
					if (ui.hover(vx + pv - 22, ly + 5, 17, 17)) ui.tip("Take a picture of it");
				}
				if (dancing != null && minecraft.player != null) ui.button("dodance", Sign.PLAY, dancing.still() ? "Pose" : "Dance", vx + 6, ly + lh - 26, pv - 12, 20, Ui.Kind.PRIMARY, true, () -> {
					Dance d = dancing;
					onClose();
					if (minecraft.gui.screen() == null) Dance.play(minecraft, d);
				});
			} else {
				friends(ui, vx + 6, ly + lh - 26, pv - 12);
				ui.button("surprise", Sign.SPARKLE, null, vx + pv - 22, ly + 5, 17, 17, Ui.Kind.GLASS, true, Cosmetics::surprise);
				if (ui.hover(vx + pv - 22, ly + 5, 17, 17)) ui.tip("Surprise me");
				if (Cosmetics.earlier()) {
					ui.button("earlier", Sign.BACK, null, vx + 5, ly + 5, 17, 17, Ui.Kind.GLASS, true, Cosmetics::back);
					if (ui.hover(vx + 5, ly + 5, 17, 17)) ui.tip("What you wore before");
				}
			}
		}
		String said = Skins.said();
		if (said != null) {
			int nw = Math.min(gw - 4, ui.width(Skin.body(said)) + 24), mid = cx + gw / 2;
			ui.slab(mid - nw / 2f, py + ph - 27, nw, 19, 0xF5151A30);
			ui.lit(mid - nw / 2f, py + ph - 27, nw, 19, 0.25f, 1f);
			ui.center(Skin.body(ui.trim(said, nw - 16)), mid, py + ph - 21, Skin.TEXT);
		}
	}

	private Dance dancing;

	/** Every dance as a tile in which you do it, and below them the poses. */
	private int dances(Ui ui, int y, int gw, int top, int high) {
		List<Dance> dances = Dance.ALL.stream().filter(d -> !d.still()).toList(), poses = Dance.ALL.stream().filter(Dance::still).toList();
		int start = y;
		y += moves(ui, dances, y, gw, top, high) + 9;
		ui.heavy("Poses for pictures", cx + 2, y, Skin.TEXT);
		y += 14;
		return y + moves(ui, poses, y, gw, top, high) - start;
	}

	private int moves(Ui ui, List<Dance> all, int y, int gw, int top, int high) {
		int cols = Math.max(3, gw / 62), w = (gw - 6 - (cols - 1) * 5) / cols, h = 72;
		for (int i = 0; i < all.size(); i++) {
			Dance d = all.get(i);
			int x = cx + i % cols * (w + 5), ty = y + i / cols * (h + 5);
			if (ty + h < top || ty > top + high + FOOT) continue;
			ui.card("dance" + d.id(), x, ty, w, h);
			if (dancing == d) ui.lit(x, ty, w, h, 0.30f, 1f);
			Person.draw(ui.g, x + w / 2f, ty + h - 18, 42, d.view(), 0, 0, d);
			ui.center(Skin.small(ui.trimSmall(d.name(), w - 6)), x + w / 2, ty + h - 13, dancing == d ? Skin.TEXT : Skin.MUTED);
			ui.focus("dance" + d.id(), x, ty, w, h);
			ui.zone("dance" + d.id(), x, ty, w, h, () -> dancing = dancing == d ? null : d);
		}
		return (all.size() + cols - 1) / cols * (h + 5) - 5;
	}

	/** Shows your look to friends, or says that they see it already. */
	private void friends(Ui ui, int x, int y, int w) {
		Look mine = Look.mine(), shown = Skins.shown();
		if (Skins.busy) ui.button("share", "One moment…", x, y, w, 20, Ui.Kind.PRIMARY, false, () -> { });
		else if (!mine.equals(shown)) ui.button("share", Sign.FRIENDS, mine.equals(Look.NONE) ? "Hide it" : "Show friends", x, y, w, 20, Ui.Kind.PRIMARY, true, () -> {
			if (Config.bool("look.share", false)) Skins.share(mine); // they know what it does by now
			else asking = true;
		});
		else if (!mine.equals(Look.NONE)) ui.button("share", Sign.CHECK, "Friends see it", x, y, w, 20, Ui.Kind.GLASS, true, () -> asking = true);
		else ui.center(Skin.small("Pick what you like"), x + w / 2, y + 7, Skin.MUTED);
	}

	/** Your skins as tiles: a click tries one on. The first tile gets new ones, the second is what you wear. */
	private int skins(Ui ui, int y, int gw) {
		Skins.look();
		int cols = Math.max(3, gw / 56), w = (gw - 6 - (cols - 1) * 5) / cols, h = 86, n = 0;
		ui.card("skinadd", cx, y, w, h);
		ui.sign(Sign.PLUS, cx + w / 2f, y + 36, 18, Skin.TEXT);
		ui.center(Skin.small("Get one"), cx + w / 2, y + h - 14, Skin.MUTED);
		ui.focus("skinadd", cx, y, w, h);
		ui.zone("skinadd", cx, y, w, h, () -> {
			adding = true;
			setFocused(player);
		});
		n++;
		int bx = cx + w + 5;
		skin(ui, "now", "Now", Person.picture(), Person.slim(), Person.trying == null, bx, y, w, h, () -> Person.trying = null);
		for (Skins.Skin s : Skins.all) {
			n++;
			int sx = cx + n % cols * (w + 5), sy = y + n / cols * (h + 5);
			boolean hot = ui.hover(sx, sy, w, h);
			skin(ui, s.name, s.name, s.picture, s.slim(), Person.trying == s, sx, sy, w, h, () -> Person.trying = s);
			if (!hot && !ui.focused("del" + s.name)) continue;
			ui.button("del" + s.name, Sign.TRASH, null, sx + w - 18, sy + 3, 15, 15, Ui.Kind.DANGER, true, () -> leaving = s);
		}
		return (n + cols) / cols * (h + 5) - 5;
	}

	private void skin(Ui ui, String id, String name, Identifier picture, boolean slim, boolean on, int x, int y, int w, int h, Runnable act) {
		ui.card("skin" + id, x, y, w, h);
		if (on) ui.lit(x, y, w, h, 0.30f, 1f);
		doll(ui, picture, slim, x + w / 2 - 16, y + 6);
		ui.center(Skin.small(ui.trimSmall(name, w - 6)), x + w / 2, y + h - 14, on ? Skin.TEXT : Skin.MUTED);
		ui.focus("skin" + id, x, y, w, h);
		ui.zone("skin" + id, x, y, w, h, act);
	}

	/** Where the parts of a body are, seen from the front: on the doll, on the picture, how large, and where the picture has what lies over them. */
	private static final int[][] PARTS = {{4, 0, 8, 8, 8, 8, 40, 8}, {4, 8, 20, 20, 8, 12, 20, 36}, {0, 8, 44, 20, 4, 12, 44, 36}, {12, 8, 36, 52, 4, 12, 52, 52}, {4, 20, 4, 20, 4, 12, 4, 36}, {8, 20, 20, 52, 4, 12, 4, 52}};

	/** A skin as a flat doll, 32 by 64. */
	private static void doll(Ui ui, Identifier picture, boolean slim, int x, int y) {
		for (int layer = 0; layer < 2; layer++) for (int[] p : PARTS) {
			boolean arm = p[4] == 4 && p[1] == 8;
			int w = arm && slim ? 3 : p[4], dx = arm && slim && p[0] == 0 ? 1 : p[0];
			ui.image(picture, x + dx * 2, y + p[1] * 2, w * 2, p[5] * 2, layer == 0 ? p[2] : p[6], layer == 0 ? p[3] : p[7], w, p[5], 64, 64, 0xFFFFFFFF);
		}
	}

	/** Lies over the page: where a new skin comes from, or whether one may go. */
	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		if (peeking) {
			ui.begin(g);
			ui.pane(width / 2f - 58, height - 34, 116, 18, 1, 0);
			ui.center(Skin.small("Let go to come back"), width / 2, height - 29, Skin.TEXT);
			ui.end(width, height);
			return;
		}
		if (!adding && !asking && leaving == null) {
			super.extractRenderState(g);
			return;
		}
		ui.begin(g);
		paint(ui);
		ui.block();
		g.nextStratum();
		boolean on = asking && Look.mine().equals(Skins.shown());
		int w = asking ? 250 : 236, h = adding ? 122 : asking ? on ? 104 : 126 : 92, x = (width - w) / 2, y = height / 2 - h / 2 - 4;
		ui.dialog(x, y, w, h);
		if (asking) {
			ui.text(Skin.title(on ? "Friends see it" : "Show friends?"), x + 15, y + 14, Skin.TEXT);
			ui.wrap(on ? "Everybody who plays with OXYGEN sees your look, on every server." : "Everybody who plays with OXYGEN then sees your cape, hat, pet, wings, aura and trail, on every server. For that OXYGEN puts a small code "
					+ "into a corner of your skin that isn't on your body.", x + 16, y + 35, w - 32, Skin.MUTED, 5);
			ui.button("notnow", on ? "Good" : "Not now", x + 14, y + h - 33, 70, 19, on ? Ui.Kind.PRIMARY : Ui.Kind.GLASS, true, () -> asking = false);
			ui.button("showthem", on ? "Hide it again" : "Show them", x + w - 104, y + h - 33, 90, 19, on ? Ui.Kind.GLASS : Ui.Kind.PRIMARY, true, () -> {
				asking = false;
				Skins.share(on ? Look.NONE : Look.mine());
			});
		} else
		if (adding) {
			ui.text(Skin.title("Get a skin"), x + 15, y + 14, Skin.TEXT);
			ui.field(player, x + 14, y + 34, w - 28, 19);
			ui.wrap("Gets what this player wears. You can also drop a skin file onto the game.", x + 16, y + 60, w - 32, Skin.MUTED, 2);
			ui.button("cancel", "Close", x + 14, y + h - 33, 50, 19, Ui.Kind.GLASS, true, this::done);
			ui.button("folder", Sign.FOLDER, "Folder", x + 69, y + h - 33, 66, 19, Ui.Kind.GLASS, true, () -> Blaze3D.openPath(Skins.folder()));
			ui.button("get", Skins.busy ? "One moment…" : "Get it", x + w - 94, y + h - 33, 80, 19, Ui.Kind.PRIMARY, !Skins.busy && !player.getValue().isBlank(), this::fetch);
			player.extractRenderState(g);
		} else {
			Skins.Skin s = leaving;
			ui.text(Skin.title("Remove this skin?"), x + 15, y + 14, Skin.TEXT);
			ui.text(ui.trim(s.name + " leaves your list.", w - 30), x + 15, y + 33, Skin.MUTED);
			ui.button("keep", "Keep it", x + 14, y + h - 33, 66, 19, Ui.Kind.GLASS, true, () -> leaving = null);
			ui.button("remove", Sign.TRASH, "Remove", x + w - 88, y + h - 33, 74, 19, Ui.Kind.DANGER, true, () -> {
				if (Person.trying == s) Person.trying = null;
				Skins.remove(s);
				leaving = null;
			});
		}
		ui.end(width, height);
	}

	private void fetch() {
		Skins.get(player.getValue());
		player.setValue("");
		done();
	}

	private void done() {
		adding = false;
		setFocused(null);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (adding && getFocused() == player && (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) && !player.getValue().isBlank()) {
			fetch();
			return true;
		}
		return super.keyPressed(e);
	}

	@Override
	public void onClose() {
		if (adding) done();
		else if (asking) asking = false;
		else if (leaving != null) leaving = null;
		else super.onClose();
	}

	@Override
	public void onFilesDrop(List<Path> files) {
		show(Page.COSMETICS);
		rail = Rail.SKINS;
		Skins.add(files);
	}

	private static void cape(Ui ui, Cosmetics.Cape c, int x, int y, int w, int h) {
		int k = Cosmetics.CAPE_W / 64;
		ui.fill(x + 1, y + 1, w, h, 0x5004060F);
		ui.image(c.texture(), x, y, w, h, k, k, 10 * k, 16 * k, Cosmetics.CAPE_W, Cosmetics.CAPE_H, 0xFFFFFFFF);
	}

	private void item(Ui ui, String slot, String id, String name, int x, int y, int w, int h) {
		boolean on = Cosmetics.worn(slot).equals(id);
		ui.card(slot + id, x, y, w, h);
		if (on) ui.lit(x, y, w, h, 0.30f, 1f);
		ui.center(Skin.small(ui.trimSmall(name, w - 6)), x + w / 2, y + h - 14, on ? Skin.TEXT : Skin.MUTED);
		ui.focus(slot + id, x, y, w, h);
		ui.zone(slot + id, x, y, w, h, () -> Cosmetics.wear(slot, id));
	}

	/** A tile with a picture from a sheet: which one there, of how many, and which tile it is. */
	private void thing(Ui ui, String slot, String id, String name, Identifier sheet, int place, int of, int i, int y, int gw) {
		int cols = Math.max(3, gw / 72), w = (gw - 6 - (cols - 1) * 5) / cols, h = 68, side = 42, x = cx + i % cols * (w + 5), ty = y + i / cols * (h + 5);
		item(ui, slot, id, name, x, ty, w, h);
		ui.image(sheet, x + (w - side) / 2, ty + 6, side, side, place * Wear.PICTURE, 0, Wear.PICTURE, Wear.PICTURE, Wear.PICTURE * of, Wear.PICTURE, 0xFFFFFFFF);
	}

	private static int rows(int n, int gw) {
		int cols = Math.max(3, gw / 72);
		return (n + cols - 1) / cols * 73 - 5;
	}

	/** Your own character, turning slowly. */
	private void person(Ui ui, int x, int y, int w, int h) {
		boolean hat = !Cosmetics.worn("hat").isEmpty(), ground = rail == Rail.AURAS; // some are as high as the head
		float tilt = ground ? 0.45f : 0.12f;
		if (minecraft.player == null || rail == Rail.SKINS || rail == Rail.DANCES) {
			float tall = Math.min(h * (rail == Rail.DANCES ? 0.62f : hat ? 0.66f : 0.74f), w * (ground ? 0.76f : 1.25f));
			ui.g.enableScissor(x, y, x + w, y + h);
			Person.draw(ui.g, x + w / 2f, y + h / 2f + tall * 0.54f + (hat ? h * 0.035f : 0) - (ground ? h * 0.06f : 0), tall, turn, 0, 0, rail == Rail.DANCES ? dancing : null, ground ? tilt : 0.07f);
			ui.g.disableScissor();
			return;
		}
		Oxygen.guard("Character preview", () -> {
			EntityRenderState st = minecraft.getEntityRenderDispatcher().extractEntity(minecraft.player, 1f);
			st.lightCoords = 0xF000F0;
			st.nameTag = null;
			st.shadowPieces.clear();
			st.outlineColor = 0;
			if (st instanceof LivingEntityRenderState l) {
				l.bodyRot = turn;
				l.yRot = 0;
				l.xRot = 0;
			}
			if (st instanceof AvatarRenderState a) Aura.flat(a);
			float scale = Math.min(h / (hat ? 2.75f : 2.35f), ground ? w / 2.36f : h);
			ui.g.entity(st, scale, new Vector3f(0, st.boundingBoxHeight / 2f + (hat ? 0.26f : 0) - (ground ? 0.22f : 0), 0), new Quaternionf().rotateZ((float) Math.PI).rotateX(-tilt), null, x, y, x + w, y + h);
		});
	}

	// ---------------------------------------------------------------- crosshair

	private void crosshair(Ui ui) {
		boolean on = Crosshair.on();
		int pv = Math.clamp(ch - 7 - 4 * 26 + 4, 70, 104); // four rows fit below, the others can be scrolled to
		ui.slab(cx, cy, pv, pv, on ? 0xFF6FA6DC : Skin.white(0.055f));
		if (on) {
			ui.g.enableScissor(cx, cy + pv / 2 + 12, cx + pv, cy + pv);
			ui.slab(cx, cy, pv, pv, 0xFF4E8A46);
			ui.g.disableScissor();
			ui.fill(cx, cy + pv / 2 + 12, pv, 2, 0xFF7CC058);
		}
		ui.frame(cx, cy, pv, pv, Skin.white(on ? 0.34f : 0.10f));
		if (on) Crosshair.draw(ui.g, cx + pv / 2, cy + pv / 2, 3);
		else ui.center(Skin.body("Off"), cx + pv / 2, cy + pv / 2 - 4, Skin.TEXT);
		int x = cx + pv + 12, w = cw - pv - 12;
		ui.heavy("Custom crosshair", x, cy + 3, Skin.TEXT);
		ui.wrap("In place of the game's plus sign.", x, cy + 16, w - 32, Skin.MUTED, 2);
		ui.toggle("cross", on, x + w - 22, cy + 2);
		ui.zone("crossz", x, cy, w, 34, () -> Config.set("cross.on", !on));
		int bw = w >= 250 ? 94 : 19, bx = x + w - 34 - bw;
		ui.button("tooutline", Sign.OUTLINE, bw > 19 ? "Block outline" : null, bx, cy, bw, 17, Ui.Kind.GLASS, true, () -> { // what else you aim with
			show(Page.FEATURES);
			open = Features.OUTLINE;
		});
		if (bw == 19 && ui.hover(bx, cy, bw, 17)) ui.tip("Block outline");
		int shape = Math.floorMod(Config.integer("cross.shape", 0), Crosshair.SHAPES.length), sx = x, sy = cy + 42;
		for (int i = 0; i < Crosshair.SHAPES.length; i++) {
			int k = i, need = ui.chipWidth(Crosshair.SHAPES[i]);
			if (sx + need > cx + cw) {
				sx = x;
				sy += 18;
			}
			sx += ui.chip("shape" + i, Crosshair.SHAPES[i], shape == i, sx, sy, () -> {
				Config.set("cross.shape", k);
				Config.set("cross.on", true);
			}) + 2;
		}
		int top = cy + pv + 7, high = ch - pv - 7 + FOOT, all = cw, y = top - ui.startScroll("crosshair", cx, top, cw, high), start = y;
		if (high - FOOT < 5 * 26 - 4 || Config.integer("cross.color", 7) == Skin.ACCENTS.length && high - FOOT < 6 * 26 - 4) cw -= 7; // room for the bar at the side
		y = option(ui, new Option.Slide("cross.size", "Size", 1, 12, 1, 4, v -> String.valueOf(Math.round(v))), y);
		y = option(ui, new Option.Slide("cross.gap", "Gap", 0, 8, 1, 2, v -> String.valueOf(Math.round(v))), y);
		y = option(ui, new Option.Slide("cross.thick", "Thickness", 1, 4, 1, 1, v -> String.valueOf(Math.round(v))), y);
		y = option(ui, new Option.Color("cross.color", "Color", 7), y);
		y = option(ui, new Option.Flip("cross.outline", "Dark outline", true), y);
		cw = all;
		ui.endScroll("crosshair", cx, top, cw, high, y - 4 - start, FOOT);
	}

	// ---------------------------------------------------------------- look

	private void look(Ui ui) {
		int y = cy - ui.startScroll("look", cx, cy, cw, ch + FOOT), start = y, all = cw;
		cw -= 7; // room for the bar at the side
		y = graphics(ui, y);
		y = option(ui, new Option.Pick("look.sky", "Time of day in the menus", Sky.TIMES, 0), y);
		y = option(ui, new Option.Color("look.accent", "Accent color", 0), y);
		if (NewYear.near()) y = option(ui, new Option.Flip("look.newyear", "New Year at midnight", true), y);
		y = option(ui, new Option.Flip("look.glass", "Inventories and hotbar in dark glass", false), y);
		y = option(ui, new Option.Flip("look.others", "What other players wear and dance", true), y);
		y = option(ui, new Option.Flip("look.title", "OXYGEN main menu", true), y);
		y = option(ui, new Option.Flip("look.pause", "OXYGEN pause menu", true), y);
		y = option(ui, new Option.Flip("look.worlds", "OXYGEN world list", true), y);
		y = option(ui, new Option.Flip("look.letters", "Smooth letters in every menu", true), y);
		y = option(ui, new Option.Flip("look.skyAll", "The lake behind the game's own menus", true), y);
		y = option(ui, new Option.Slide("hud.back", "Dark plates behind the HUD", 0, 100, 5, 45, v -> Math.round(v) + "%"), y);
		y += 5 + ui.wrap("The buttons in the game's own menus are a resource pack. Turn it off in Options, Resource Packs.", cx + 2, y + 5, cw - 12, Skin.MUTED, 3);
		cw = all;
		ui.endScroll("look", cx, cy, cw, ch + FOOT, y - start, FOOT);
	}

	/** The game's video settings in three steps, and shaders as the one after them. */
	private int graphics(Ui ui, int y) {
		List<Quality.Step> all = Quality.all();
		int n = all.size() + 1, cols = cw < 330 ? (n + 1) / 2 : n, w = (cw - (cols - 1) * 5) / cols, h = 56;
		ui.text(Skin.heavy("Graphics"), cx + 2, y + 2, Skin.TEXT);
		if (minecraft.level != null) ui.right(Skin.small(minecraft.getFps() + " FPS"), cx + cw - 2, y + 2, Skin.MUTED);
		y += 16;
		for (int i = 0; i < n; i++) {
			int x = cx + i % cols * (w + 5), ty = y + i / cols * (h + 5);
			if (i == n - 1) step(ui, "q:shaders", Sign.SUN, "Shaders", "Real shadows", false, x, ty, w, h, () -> ShaderScreen.open(this));
			else {
				Quality.Step q = all.get(i);
				step(ui, "q:" + q.id(), q.sign(), q.name(), q.blurb(), Quality.on(q), x, ty, w, h, () -> Quality.use(q));
			}
		}
		return y + (n + cols - 1) / cols * (h + 5) + 5;
	}

	private void step(Ui ui, String id, Sign sign, String name, String blurb, boolean on, int x, int y, int w, int h, Runnable act) {
		ui.card(id, x, y, w, h);
		if (on) ui.lit(x, y, w, h, 0.30f, 1f);
		ui.sign(sign, x + w / 2f, y + 15, 16, Skin.TEXT);
		ui.center(Skin.heavy(ui.trimHeavy(name, w - 6)), x + w / 2, y + 27, Skin.TEXT);
		ui.center(Skin.small(ui.trimSmall(blurb, w - 6)), x + w / 2, y + h - 15, Skin.MUTED);
		ui.focus(id, x, y, w, h);
		ui.zone(id, x, y, w, h, act);
	}

	// ---------------------------------------------------------------- turning the character

	private boolean overPerson(double x, double y) {
		int pv = Math.min(118, cw / 3), vx = cx + cw - pv;
		return page == Page.COSMETICS && !adding && !asking && leaving == null && y < cy + ch - (Person.trying != null ? 48 : rail == Rail.SKINS ? 0 : 28) && x >= vx && x < vx + pv && y >= cy + 25 && y < cy + ch;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
		if (super.mouseClicked(e, doubled)) return true; // first the small buttons in its corners
		turning = overPerson(e.x(), e.y());
		return turning;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (turning) {
			turn += (float) dx * 1.6f;
			return true;
		}
		return super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		turning = false;
		peeking = false;
		return super.mouseReleased(e);
	}
}
