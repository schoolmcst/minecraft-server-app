package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.function.Function;

/** Something drawn on the game screen that can be dragged around. Its place is kept as a share of the free space, so it stays in its corner at any window size. */
public class HudFeature extends Feature {
	private final float defX, defY;
	private final Function<Minecraft, List<String>> lines;

	public HudFeature(String id, String name, String blurb, float defX, float defY, Function<Minecraft, List<String>> lines) {
		super(id, Group.SCREEN, name, blurb);
		this.defX = defX;
		this.defY = defY;
		this.lines = lines;
	}

	public float fx() { return (float) Config.num(key("x"), defX); }

	public float fy() { return (float) Config.num(key("y"), defY); }

	public float scale() { return (float) Config.num(key("size"), 1); }

	public void move(float x, float y) {
		Config.set(key("x"), Math.round(Math.clamp(x, 0f, 1f) * 10000) / 10000.0);
		Config.set(key("y"), Math.round(Math.clamp(y, 0f, 1f) * 10000) / 10000.0);
	}

	public void resize(float s) { Config.set(key("size"), Math.round(Math.clamp(s, 0.5f, 3f) * 20) / 20.0); }

	public void resetPlace() {
		Config.set(key("x"), null);
		Config.set(key("y"), null);
		Config.set(key("size"), null);
	}

	/** Width and height before scaling. {@code sample} is true in the editor, where there may be nothing real to show. */
	public int[] measure(Ui ui, Minecraft mc, boolean sample) {
		List<String> l = lines.apply(mc);
		if (l == null || l.isEmpty()) {
			if (!sample) return null;
			l = List.of(name);
		}
		int w = 0;
		for (String s : l) w = Math.max(w, ui.font.width(Skin.heavy(s)));
		return new int[]{w + 10, l.size() * 10 + 5};
	}

	public void paint(Ui ui, Minecraft mc, int w, int h, boolean sample) {
		List<String> l = lines.apply(mc);
		if (l == null || l.isEmpty()) l = List.of(name);
		back(ui, w, h);
		for (int i = 0; i < l.size(); i++) ui.heavy(l.get(i), 5, 4 + i * 10, ink());
	}

	protected static void back(Ui ui, int w, int h) {
		int a = Config.integer("hud.back", 55);
		if (a > 0) ui.plate(0, 0, w, h, Skin.alpha(0xFF06111A, a / 100f));
	}

	protected static int ink() {
		return Config.integer("hud.ink", 0) == 0 ? Skin.TEXT : Skin.ACCENTS[Math.floorMod(Config.integer("hud.ink", 0) - 1, Skin.ACCENTS.length)];
	}
}
