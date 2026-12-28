package io.github.schoolmcst.oxygen.menu;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Cosmetics;
import io.github.schoolmcst.oxygen.features.Crosshair;
import io.github.schoolmcst.oxygen.features.Feature;
import io.github.schoolmcst.oxygen.features.Features;
import io.github.schoolmcst.oxygen.features.HudEditor;
import io.github.schoolmcst.oxygen.features.HudFeature;
import io.github.schoolmcst.oxygen.features.Option;
import io.github.schoolmcst.oxygen.servers.ServersScreen;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import io.github.schoolmcst.oxygen.worlds.PacksScreen;
import io.github.schoolmcst.oxygen.worlds.ShaderScreen;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The menu behind the right Shift key: features, cosmetics, crosshair and looks. */
public final class ClientMenu extends OxScreen {
	public enum Page {
		FEATURES("Features"), COSMETICS("Cosmetics"), CROSSHAIR("Crosshair"), LOOK("Look");

		final String label;

		Page(String label) { this.label = label; }
	}

	private static Page lastPage = Page.FEATURES;
	private static Feature.Group group;
	private static int wardrobe;

	private Page page;
	private Feature open;
	private EditBox search;
	private float turn = 25;
	private boolean turning;
	private int px, py, pw, ph, cx, cy, cw, ch;

	public ClientMenu(Screen back, Page page) {
		super("OXYGEN", back);
		this.page = page == null ? lastPage : page;
	}

	private void layout() {
		pw = Math.min(width - 20, 470);
		ph = Math.min(height - 20, 290);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		cx = px + 98;
		cy = py + 11;
		cw = pw - 110;
		ch = ph - 22;
	}

	@Override
	protected void init() {
		layout();
		String was = search == null ? "" : search.getValue();
		search = box(cx + 11, cy + 5, cw - 96, "Search", 40);
		search.setValue(was);
		search.setResponder(s -> ui.resetScroll("features"));
		addRenderableWidget(search);
	}

	private void show(Page p) {
		page = lastPage = p;
		open = null;
		setFocused(null);
	}

	@Override
	protected void paint(Ui ui) {
		layout();
		search.setVisible(page == Page.FEATURES && open == null);
		ui.pane(px, py, pw, ph, 13);

		// ---- left side
		ui.wordmarkSmall(px + 16, py + 14);
		int y = py + 38;
		for (Page p : Page.values()) y = nav("nav" + p.name(), p.label, page == p, y, () -> show(p));
		y += 8;
		y = nav("navservers", "Servers", false, y, () -> minecraft.gui.setScreen(new ServersScreen(this)));
		nav("navworlds", "Modded worlds", false, y, () -> minecraft.gui.setScreen(new PacksScreen(this)));
		nav("close", "Close", false, py + ph - 27, this::onClose);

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

	private int nav(String id, String label, boolean on, int y, Runnable act) {
		int x = px + 8, w = 80, h = 18;
		float t = ui.anim("n:" + id, ui.hover(x, y, w, h) || ui.focused(id), 18);
		ui.round(x, y, w, h, 9, Skin.white(on ? 0.19f : 0.11f * t));
		ui.text(on ? Skin.heavy(label) : Skin.body(label), x + 10, y + 5, Skin.white(on ? 1f : 0.78f + 0.22f * t));
		ui.focus(id, x, y, w, h, 9);
		ui.zone(id, x, y, w, h, act);
		return y + h + 2;
	}

	// ---------------------------------------------------------------- features

	private void features(Ui ui) {
		ui.field(cx, cy, cw - 74, 19, search.isFocused());
		ui.button("move", "Move HUD", cx + cw - 68, cy, 68, 19, Ui.Kind.GLASS, true, () -> minecraft.gui.setScreen(new HudEditor(this)));
		int x = cx, y = cy + 26;
		x += ui.chip("g:all", "All", group == null, x, y, () -> pick(null)) + 2;
		for (Feature.Group g : Feature.Group.values()) x += ui.chip("g:" + g, g.label, group == g, x, y, () -> pick(g)) + 2;
		long count = Features.ALL.stream().filter(Feature::on).count();
		ui.right(Skin.small(count == 0 ? "Everything is off" : count + " on"), cx + cw - 3, y + 4, Skin.MUTED);

		String q = search.getValue().trim().toLowerCase(Locale.ROOT);
		List<Feature> list = new ArrayList<>();
		for (Feature f : Features.ALL) {
			if (group != null && f.group != group && q.isEmpty()) continue;
			if (q.isEmpty() || (f.name + " " + f.blurb).toLowerCase(Locale.ROOT).contains(q)) list.add(f);
		}
		int ly = cy + 48, lh = ch - 48, cols = cw >= 260 ? 2 : 1, colW = (cw - 7 - (cols - 1) * 5) / cols, rowH = 31;
		int off = ui.startScroll("features", cx, ly, cw, lh);
		for (int i = 0; i < list.size(); i++) card(ui, list.get(i), cx + (i % cols) * (colW + 5), ly - off + (i / cols) * (rowH + 4), colW, rowH);
		if (list.isEmpty()) ui.center(Skin.body("Nothing called that. Try zoom, ping or armor."), cx + cw / 2, ly + 30, Skin.MUTED);
		ui.endScroll("features", cx, ly, cw, lh, (list.size() + cols - 1) / cols * (rowH + 4));
	}

	private void pick(Feature.Group g) {
		group = g;
		ui.resetScroll("features");
	}

	private void card(Ui ui, Feature f, int x, int y, int w, int h) {
		if (y > cy + ch || y + h < cy + 40) return;
		String id = "f:" + f.id;
		boolean hot = ui.hover(x, y, w, h) || ui.focused(id), more = !f.options().isEmpty() || f instanceof HudFeature;
		ui.card(f.id, x, y, w, h);
		ui.heavy(f.name, x + 10, y + 5, Skin.TEXT);
		ui.small(ui.trimSmall(f.blurb, w - 62), x + 10, y + 17, Skin.MUTED);
		ui.toggle("sw:" + f.id, f.on(), x + w - 29, y + 10);
		ui.zone(id, x, y, w, h, () -> f.set(!f.on()), more ? () -> open = f : null);
		if (more && hot) {
			int gx = x + w - 49, gy = y + 8;
			boolean gh = ui.hover(gx, gy, 15, 15);
			if (gh) {
				ui.round(gx, gy, 15, 15, 7, Skin.white(0.22f));
				ui.tip("Settings");
			}
			for (int i = 0; i < 3; i++) ui.disc(gx + 3 + i * 4, gy + 7, 2, Skin.white(gh ? 1f : 0.7f));
			ui.zone("o:" + f.id, gx, gy, 15, 15, () -> open = f);
		}
		ui.focus(id, x, y, w, h, 8);
	}

	/** Settings of one feature. */
	private void sheet(Ui ui) {
		ui.button("sheetback", "‹", cx, cy, 18, 18, Ui.Kind.GLASS, true, () -> open = null);
		ui.text(Skin.title(open.name), cx + 27, cy + 1, Skin.TEXT);
		ui.small(ui.trimSmall(open.blurb, cw - 70), cx + 27, cy + 12, Skin.MUTED);
		ui.toggle("sheetsw", open.on(), cx + cw - 28, cy + 4);
		ui.zone("sheetswitch", cx + cw - 30, cy + 1, 26, 17, () -> open.set(!open.on()));
		int y = cy + 30;
		for (Option o : open.options()) y = option(ui, o, y);
		if (open instanceof HudFeature h) {
			y = row(ui, "Size", y);
			ui.slider("size", cx + cw - 152, y - 20, 110, (h.scale() - 0.5) / 2.5, v -> h.resize((float) (0.5 + v * 2.5)));
			ui.right(Skin.body(Math.round(h.scale() * 100) + "%"), cx + cw - 10, y - 19, Skin.TEXT);
			ui.button("mv", "Move it", cx, y + 6, 72, 18, Ui.Kind.PRIMARY, true, () -> {
				h.set(true);
				minecraft.gui.setScreen(new HudEditor(this));
			});
			ui.button("rs", "Put it back", cx + 78, y + 6, 82, 18, Ui.Kind.GLASS, true, h::resetPlace);
		}
	}

	private int row(Ui ui, String label, int y) {
		ui.round(cx, y, cw, 22, 8, Skin.white(0.095f));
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
			case Option.Color c -> colors(ui, c.key(), c.def(), rx - Skin.ACCENTS.length * 16 + 5, y + 5);
			case Option.Act a -> ui.button("act" + a.label(), a.button(), rx - 56, y + 3, 60, 16, Ui.Kind.GLASS, true, a.run());
		}
		return next;
	}

	private void colors(Ui ui, String key, int def, int x, int y) {
		int now = Math.floorMod(Config.integer(key, def), Skin.ACCENTS.length);
		for (int i = 0; i < Skin.ACCENTS.length; i++) {
			int k = i;
			ui.swatch("col" + key + i, Skin.ACCENTS[i], i == now, x + i * 16, y, 11, Skin.ACCENT_NAMES[i], () -> Config.set(key, k));
		}
	}

	// ---------------------------------------------------------------- cosmetics

	private void cosmetics(Ui ui) {
		String[] tabs = {"Capes", "Trails", "Halo and wings"};
		int x = cx;
		for (int i = 0; i < tabs.length; i++) {
			int k = i;
			x += ui.chip("w:" + i, tabs[i], wardrobe == i, x, cy + 2, () -> {
				wardrobe = k;
				ui.resetScroll("wear");
			}) + 2;
		}
		boolean person = minecraft.player != null;
		int pv = Math.min(118, cw / 3), gw = cw - pv - 8, ly = cy + 25, lh = ch - 25;
		int off = ui.startScroll("wear", cx, ly, gw, lh), y = ly - off, total;
		if (wardrobe == 0) {
			int cols = Math.max(3, gw / 56), w = (gw - 6 - (cols - 1) * 5) / cols, h = 78;
			for (int i = 0; i < Cosmetics.CAPES.size(); i++) {
				Cosmetics.Cape c = Cosmetics.CAPES.get(i);
				int bx = cx + (i % cols) * (w + 5), by = y + (i / cols) * (h + 5);
				item(ui, "cape", c.id(), c.name(), bx, by, w, h);
				int iw = 32, ih = 51;
				cape(ui, c, bx + (w - iw) / 2, by + 7, iw, ih);
			}
			total = (Cosmetics.CAPES.size() + cols - 1) / cols * (h + 5);
		} else {
			int cols = gw >= 200 ? 2 : 1, w = (gw - 5 - (cols - 1) * 4) / cols, h = 26, n = 0;
			if (wardrobe == 1) for (Cosmetics.Trail t : Cosmetics.TRAILS) line(ui, "trail", t.id(), t.name(), t.color(), cx + (n % cols) * (w + 4), y + (n++ / cols) * (h + 4), w, h);
			else for (Cosmetics.Extra e : Cosmetics.EXTRAS) line(ui, "extra", e.id(), e.name(), e.color(), cx + (n % cols) * (w + 4), y + (n++ / cols) * (h + 4), w, h);
			total = (n + cols - 1) / cols * (h + 4);
		}
		ui.endScroll("wear", cx, ly, gw, lh, total);

		int vx = cx + gw + 8;
		ui.round(vx, ly, pv, lh, 10, Skin.white(0.095f));
		if (person) {
			if (!turning) turn += 0.35f;
			person(ui, vx + 1, ly + 1, pv - 2, lh - 26);
			ui.center(Skin.small("Drag to turn"), vx + pv / 2, ly + lh - 26, Skin.MUTED);
		} else {
			Cosmetics.Cape c = Cosmetics.cape();
			if (c != null) {
				int ih = Math.min(lh - 60, 112), iw = ih * 10 / 16;
				cape(ui, c, vx + (pv - iw) / 2, ly + 12, iw, ih);
				ui.center(Skin.heavy(c.name()), vx + pv / 2, ly + 18 + ih, Skin.TEXT);
			} else ui.wrap("Pick a cape. Join a world to see it on you.", vx + 10, ly + 14, pv - 18, Skin.MUTED, 6);
		}
		ui.center(Skin.small("Only you see these"), vx + pv / 2, ly + lh - 15, Skin.MUTED);
	}

	private static void cape(Ui ui, Cosmetics.Cape c, int x, int y, int w, int h) {
		int k = Cosmetics.CAPE_W / 64;
		ui.round(x - 1, y + 1, w + 2, h + 2, 3, 0x3A04142C);
		ui.image(c.texture(), x, y, w, h, k, k, 10 * k, 16 * k, Cosmetics.CAPE_W, Cosmetics.CAPE_H, 0xFFFFFFFF);
	}

	private void item(Ui ui, String slot, String id, String name, int x, int y, int w, int h) {
		boolean on = Cosmetics.worn(slot).equals(id);
		ui.card(slot + id, x, y, w, h);
		if (on) ui.ring(x, y, w, h, 8, Skin.TEXT);
		ui.center(Skin.small(ui.trimSmall(name, w - 6)), x + w / 2, y + h - 14, on ? Skin.TEXT : Skin.MUTED);
		ui.focus(slot + id, x, y, w, h, 8);
		ui.zone(slot + id, x, y, w, h, () -> Cosmetics.wear(slot, id));
	}

	private void line(Ui ui, String slot, String id, String name, int color, int x, int y, int w, int h) {
		boolean on = Cosmetics.worn(slot).equals(id);
		ui.card(slot + id, x, y, w, h);
		if (on) ui.ring(x, y, w, h, 8, Skin.TEXT);
		ui.disc(x + 9, y + 8, 10, color);
		ui.heavy(ui.trim(name, w - 50), x + 26, y + 9, Skin.TEXT);
		if (on) ui.right(Skin.small("On"), x + w - 9, y + 9, Skin.MUTED);
		ui.focus(slot + id, x, y, w, h, 8);
		ui.zone(slot + id, x, y, w, h, () -> Cosmetics.wear(slot, id));
	}

	/** Your own character, turning slowly. */
	private void person(Ui ui, int x, int y, int w, int h) {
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
			float scale = h / 2.35f;
			ui.g.entity(st, scale, new Vector3f(0, st.boundingBoxHeight / 2f, 0), new Quaternionf().rotateZ((float) Math.PI).rotateX(-0.12f), null, x, y, x + w, y + h);
		});
	}

	// ---------------------------------------------------------------- crosshair

	private void crosshair(Ui ui) {
		boolean on = Crosshair.on();
		int pv = Math.clamp(ch - 7 - 4 * 26 + 4, 70, 104); // four rows have to fit below
		ui.round(cx, cy, pv, pv, 10, on ? 0xFF7FB2DD : 0x40FFFFFF);
		ui.g.enableScissor(cx, cy + pv / 2 + 12, cx + pv, cy + pv);
		ui.round(cx, cy, pv, pv, 10, on ? 0xFF64904F : 0x26FFFFFF);
		ui.g.disableScissor();
		if (on) Crosshair.draw(ui.g, cx + pv / 2, cy + pv / 2, 3);
		else ui.center(Skin.body("Off"), cx + pv / 2, cy + pv / 2 - 4, Skin.TEXT);
		int x = cx + pv + 12, w = cw - pv - 12;
		ui.heavy("Custom crosshair", x, cy + 3, Skin.TEXT);
		ui.wrap("In place of the game's plus sign.", x, cy + 16, w - 32, Skin.MUTED, 2);
		ui.toggle("cross", on, x + w - 22, cy + 2);
		ui.zone("crossz", x, cy, w, 34, () -> Config.set("cross.on", !on));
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
		int y = cy + pv + 7;
		y = option(ui, new Option.Slide("cross.size", "Size", 1, 12, 1, 4, v -> String.valueOf(Math.round(v))), y);
		y = option(ui, new Option.Slide("cross.gap", "Gap", 0, 8, 1, 2, v -> String.valueOf(Math.round(v))), y);
		y = option(ui, new Option.Slide("cross.thick", "Thickness", 1, 4, 1, 1, v -> String.valueOf(Math.round(v))), y);
		y = option(ui, new Option.Color("cross.color", "Color", 7), y);
		if (y + 22 <= cy + ch) option(ui, new Option.Flip("cross.outline", "Dark outline", true), y);
	}

	// ---------------------------------------------------------------- look

	private void look(Ui ui) {
		int y = cy;
		y = option(ui, new Option.Color("look.accent", "Accent color", 0), y);
		y = option(ui, new Option.Flip("look.title", "OXYGEN main menu", true), y);
		y = option(ui, new Option.Flip("look.clockSky", "Menu sky follows my clock", true), y);
		y = option(ui, new Option.Flip("look.skyAll", "Same sky behind the game's own menus", true), y);
		y = option(ui, new Option.Slide("hud.back", "Dark glass behind the HUD", 0, 100, 5, 45, v -> Math.round(v) + "%"), y);
		y = option(ui, new Option.Act("Shaders", "Open", () -> ShaderScreen.open(this)), y);
		ui.wrap("The glass buttons in the game's own menus are a resource pack. Turn them off in Options, Resource Packs.", cx + 2, y + 5, cw - 6, Skin.MUTED, 3);
	}

	// ---------------------------------------------------------------- turning the character

	private boolean overPerson(double x, double y) {
		int pv = Math.min(118, cw / 3), vx = cx + cw - pv;
		return page == Page.COSMETICS && minecraft.player != null && x >= vx && x < vx + pv && y >= cy + 25 && y < cy + ch;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
		if (overPerson(e.x(), e.y())) {
			turning = true;
			return true;
		}
		return super.mouseClicked(e, doubled);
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
		return super.mouseReleased(e);
	}
}
