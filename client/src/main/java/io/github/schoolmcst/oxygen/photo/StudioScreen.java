package io.github.schoolmcst.oxygen.photo;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Dance;
import io.github.schoolmcst.oxygen.cosmetics.Person;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.Util;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.List;

/** The photo mode: the world as it is, you in any pose, and one big button. Dragging turns you, the right button looks around, the wheel gets closer. */
public final class StudioScreen extends OxScreen {
	private enum Part {
		POSE("Pose", Sign.USER), YOU("You", Sign.SHIRT), LIGHT("Light", Sign.SUN), LENS("Lens", Sign.SEARCH);

		final String label;
		final Sign sign;

		Part(String label, Sign sign) {
			this.label = label;
			this.sign = sign;
		}
	}

	/** Poses first: most pictures are of those. */
	private static final List<Dance> POSES = new ArrayList<>();

	static {
		for (Dance d : Dance.ALL) if (d.still()) POSES.add(d);
		for (Dance d : Dance.ALL) if (!d.still()) POSES.add(d);
	}

	private static Part part = Part.POSE;

	private final Strip strip = new Strip();
	private final long since = Util.getMillis();
	/** How many frames without any button are still to be drawn, and whether the picture can be taken now. */
	private int bare;
	private boolean ready, waiting;
	private long asked;
	private int held = -1;
	private int top;

	public StudioScreen(Screen back) { super("Photo mode", back); }

	/** With this pose from the beginning. */
	public static StudioScreen with(Dance d) {
		Studio.pose = d;
		return new StudioScreen(null);
	}

	/** Whether there is somebody to take a picture of. */
	public static boolean possible(net.minecraft.client.Minecraft mc) { return mc.player != null && mc.player.isAlive() && !mc.player.isSpectator(); }

	@Override
	public void added() {
		super.added();
		Studio.start(minecraft);
		strip.show(1 + POSES.indexOf(Studio.pose), 46, width == 0 ? 400 : width - 60);
	}

	@Override
	public void removed() {
		Studio.stop(minecraft);
		super.removed();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) { } // nothing between you and the world

	@Override
	public void tick() {
		super.tick();
		if (!possible(minecraft) || minecraft.player.hurtTime > 0) { // something is after you
			minecraft.gui.setScreen(null);
			return;
		}
		if (ready && !waiting) {
			waiting = true;
			asked = Util.getMillis();
			Screenshot.takeScreenshot(minecraft.gameRenderer.mainRenderTarget(), i -> {
				BufferedImage picture = copy(i);
				minecraft.execute(() -> {
					ready = waiting = false;
					if (minecraft.gui.screen() == this) minecraft.gui.setScreen(new PrintScreen(this, picture));
				});
			});
		} else if (waiting && Util.getMillis() - asked > 4000) ready = waiting = false;
	}

	private static BufferedImage copy(NativeImage i) {
		try (i) {
			BufferedImage to = new BufferedImage(i.getWidth(), i.getHeight(), BufferedImage.TYPE_INT_RGB);
			int[] from = i.getPixels();
			System.arraycopy(from, 0, ((DataBufferInt) to.getRaster().getDataBuffer()).getData(), 0, from.length);
			return to;
		}
	}

	private void shoot() {
		if (bare == 0 && !ready) bare = 3;
	}

	@Override
	protected void paint(Ui ui) {
		if (ready) return;
		if (bare > 0) {
			if (--bare == 0) ready = true;
			return;
		}
		int mid = width / 2, bar = Math.min(width - 16, 318), bx = mid - bar / 2, by = height - 42;
		ui.button("back", Sign.BACK, null, 10, 10, 21, 21, Ui.Kind.GLASS, true, this::onClose);
		hint(ui, mid);

		ui.pane(bx, by, bar, 32, 1, 0);
		int each = (bar - 62) / 4;
		for (int i = 0; i < 4; i++) tab(ui, Part.values()[i], bx + 5 + i * each + (i > 1 ? 52 : 0), by + 4, each - 2);
		float t = ui.anim("shoot", ui.hover(mid - 20, by - 4, 40, 40) || ui.focused("shoot"), 18);
		ui.slab(mid - 20, by - 4, 40, 40, 20, 0xFFFFFFFF);
		ui.slab(mid - 17.5f, by - 1.5f, 35, 35, 17.5f, 0xFF12152A);
		float in = 15.5f - t;
		ui.lit(mid - in, by + 16 - in, 2 * in, 2 * in, in, 1f, 0f);
		ui.sign(Sign.PHOTO, mid, by + 16, 14, Skin.ink());
		ui.focus("shoot", mid - 20, by - 4, 40, 40, 20);
		ui.zone("shoot", mid - 20, by - 4, 40, 40, this::shoot);
		if (ui.hover(mid - 20, by - 4, 40, 40)) ui.tip("Take the picture");

		int w = Math.min(width - 16, 460), x = mid - w / 2;
		if (part == null) {
			top = by;
			return;
		}
		int h = switch (part) {
			case POSE -> 74;
			case YOU -> 29;
			case LIGHT -> 46;
			case LENS -> 46;
		};
		if (part != Part.POSE) {
			w = Math.min(w, part == Part.LENS ? 270 : 360);
			x = mid - w / 2;
		}
		int y = top = by - h - 9;
		ui.pane(x, y, w, h, 1, 0);
		switch (part) {
			case POSE -> strip.draw(ui, "pose", POSES.size() + 1, 1 + POSES.indexOf(Studio.pose), x + 6, y + 6, w - 12, 46, h - 12, this::pose, i -> Studio.pose(i == 0 ? Studio.pose : POSES.get(i - 1)));
			case YOU -> you(ui, x, y, w);
			case LIGHT -> light(ui, x, y, w);
			case LENS -> lens(ui, x, y, w);
		}
	}

	private void hint(Ui ui, int mid) {
		float a = Math.clamp((9000 - (Util.getMillis() - since)) / 900f, 0f, 1f);
		if (a <= 0) return;
		String s = width < 420 ? "Drag to turn, wheel to get closer" : "Drag to turn  ·  right button to look around  ·  wheel to get closer";
		int w = ui.width(Skin.body(s)) + 22;
		ui.pane(mid - w / 2f, 11, w, 19, a, 0);
		ui.center(Skin.body(s), mid, 17, Skin.white(a));
	}

	private void tab(Ui ui, Part p, int x, int y, int w) {
		boolean on = part == p;
		String id = "part" + p;
		float t = ui.anim("n:" + id, ui.hover(x, y, w, 24) || ui.focused(id), 18);
		if (on) ui.lit(x, y, w, 24, 0.42f, 1f);
		else if (t > 0) ui.slab(x, y, w, 24, Skin.white(0.12f * t));
		int ink = Skin.white(on ? 1f : 0.80f + 0.20f * t), tw = ui.width(Skin.heavy(p.label));
		boolean named = w >= tw + 20;
		ui.sign(p.sign, named ? x + (w - tw - 15) / 2f + 5.5f : x + w / 2f, y + 12, 12, ink);
		if (named) ui.heavy(p.label, x + (w - tw - 15) / 2 + 15, y + 8, ink);
		else if (ui.hover(x, y, w, 24)) ui.tip(p.label);
		ui.focus(id, x, y, w, 24);
		ui.zone(id, x, y, w, 24, () -> part = part == p ? null : p);
	}

	private void pose(int i, int x, int y) {
		boolean on = i == 1 + POSES.indexOf(Studio.pose);
		if (i == 0) ui.sign(Sign.CROSS, x + 23, y + 26, 15, Skin.white(0.85f));
		else {
			Dance d = POSES.get(i - 1);
			ui.g.enableScissor(x, y, x + 46, y + 49);
			Person.draw(ui.g, x + 23, y + 46, 31, d.view(), 0, 0, d);
			ui.g.disableScissor();
		}
		ui.center(Skin.small(ui.trimSmall(i == 0 ? "No pose" : POSES.get(i - 1).name(), 42)), x + 23, y + 50, on ? Skin.TEXT : Skin.MUTED);
	}

	private int flip(Ui ui, String id, String label, boolean on, int x, int y, Runnable act) { return x + ui.chip(id, label, on, x, y, act) + 4; }

	private void you(Ui ui, int x, int y, int w) {
		String[] all = {"Look here", "Armor", "Things in hand", "Light on you"};
		int wide = -4;
		for (String s : all) wide += ui.chipWidth(s) + 4;
		int at = x + (w - wide) / 2;
		at = flip(ui, "eyes", all[0], Studio.eyes, at, y + 7, () -> Studio.eyes = !Studio.eyes);
		at = flip(ui, "armor", all[1], Studio.armor, at, y + 7, () -> Studio.armor = !Studio.armor);
		at = flip(ui, "hands", all[2], Studio.hands, at, y + 7, () -> Studio.hands = !Studio.hands);
		flip(ui, "lamp", all[3], Studio.lamp, at, y + 7, () -> Studio.lamp = !Studio.lamp);
	}

	private static final String[] TIMES = {"Now", "Sunrise", "Noon", "Sunset", "Night"};
	private static final int[] WHEN = {-1, 23500, 6000, 12500, 18000};

	private void light(Ui ui, int x, int y, int w) {
		int wide = ui.chipWidth("Clear sky") + 6;
		for (String s : TIMES) wide += ui.chipWidth(s) + 2;
		int at = x + (w - wide) / 2;
		for (int i = 0; i < TIMES.length; i++) {
			int when = WHEN[i];
			at += ui.chip("time" + i, TIMES[i], Studio.time == when, at, y + 6, () -> Studio.time = when) + 2;
		}
		ui.chip("clear", "Clear sky", Studio.clear, at + 6, y + 6, () -> Studio.clear = !Studio.clear);
		int real = (int) Math.floorMod(minecraft.level.getOverworldClockTime(), 24000L), now = Studio.time < 0 ? real : Studio.time; // it starts in the morning, at 6 o'clock
		ui.sign(Sign.SUN, x + 16, y + 33, 10, Skin.white(0.8f));
		ui.sign(Sign.MOON, x + w - 16, y + 33, 10, Skin.white(0.8f));
		ui.slider("day", x + 27, y + 28, w - 54, Math.floorMod(now + 1000, 24000) / 24000.0, v -> Studio.time = Math.floorMod((int) Math.round(v * 23990) - 1000, 24000));
	}

	private void lens(Ui ui, int x, int y, int w) {
		double log = Math.log(Studio.NEAR / Studio.WIDE);
		ui.small("Closer", x + 12, y + 9, Skin.TEXT);
		ui.slider("near", x + 56, y + 7, w - 68, Math.log(Studio.near() / Studio.WIDE) / log, v -> Studio.near((float) (Studio.WIDE * Math.exp(v * log))));
		ui.small("Height", x + 12, y + 28, Skin.TEXT);
		ui.slider("high", x + 56, y + 26, w - 68, (Studio.height - Studio.LOW) / (Studio.HIGH - Studio.LOW), v -> Studio.height = (float) (Studio.LOW + v * (Studio.HIGH - Studio.LOW)));
	}

	// ---------------------------------------------------------------- mouse and keys

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
		if (super.mouseClicked(e, doubled)) return true;
		if (e.y() < top) held = e.button() == InputConstants.MOUSE_BUTTON_LEFT ? 0 : 1;
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (super.mouseDragged(e, dx, dy)) return true;
		if (held == 0) {
			Studio.turn -= (float) dx * 0.9f;
			Studio.height = Math.clamp(Studio.height + (float) dy * 0.006f / Studio.near(), Studio.LOW, Studio.HIGH);
		} else if (held == 1) minecraft.player.turn(-dx * 1.9 / Studio.near(), dy * 1.9 / Studio.near());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		held = -1;
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		if (part == Part.POSE && strip.over(x, y) && strip.scroll(v)) return true;
		Studio.near(Studio.near() * (float) Math.pow(1.12, Math.clamp(v, -4, 4)));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if ((e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_SPACE) && !focusedOnButton()) {
			shoot();
			return true;
		}
		if (Oxygen.photoKey.matches(e)) {
			onClose();
			return true;
		}
		return super.keyPressed(e);
	}

	private boolean focusedOnButton() { return ui.focus() != null; }
}
