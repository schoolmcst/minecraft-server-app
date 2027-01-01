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

	private final long since = Util.getMillis();
	/** How many frames without any button are still to be drawn, and whether the picture can be taken now. */
	private int bare;
	private boolean ready, waiting;
	private long asked;
	private int held = -1;
	/** Where the pane at the side is, or null. */
	private int[] side;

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
		int mid = width / 2, bar = Math.min(width - 16, 272), bx = mid - bar / 2, by = height - 42;
		ui.button("back", Sign.BACK, null, 10, 10, 21, 21, Ui.Kind.GLASS, true, this::onClose);
		hint(ui, mid);

		ui.pane(bx, by, bar, 32, 1, 0);
		int each = (bar - 58) / 4;
		for (int i = 0; i < 4; i++) tab(ui, Part.values()[i], bx + 4 + i * each + (i > 1 ? 50 : 0), by + 4, each - 2);
		float t = ui.anim("shoot", ui.hover(mid - 20, by - 4, 40, 40) || ui.focused("shoot"), 18);
		ui.slab(mid - 20, by - 4, 40, 40, 20, 0xFFFFFFFF);
		ui.slab(mid - 17.5f, by - 1.5f, 35, 35, 17.5f, 0xFF12152A);
		float in = 15.5f - t;
		ui.lit(mid - in, by + 16 - in, 2 * in, 2 * in, in, 1f, 0f);
		ui.sign(Sign.PHOTO, mid, by + 16, 14, Skin.ink());
		ui.focus("shoot", mid - 20, by - 4, 40, 40, 20);
		ui.zone("shoot", mid - 20, by - 4, 40, 40, this::shoot);
		if (ui.hover(mid - 20, by - 4, 40, 40)) ui.tip("Take the picture");

		side = null;
		if (part == null) return;
		int w = 120, x = width - 10 - w, room = by - 20, h = switch (part) { // at the side, so that nothing is in front of you
			case POSE -> room;
			case YOU -> 4 * 21 + 9;
			case LIGHT -> 5 * 19 + 21 + 26 + 9;
			case LENS -> 70;
		};
		h = Math.min(h, room);
		int y = part == Part.POSE ? 10 : 10 + (room - h) / 2;
		side = new int[]{x, y, w, h};
		ui.pane(x, y, w, h, 1, 0);
		switch (part) {
			case POSE -> poses(ui, x + 6, y + 6, w - 8, h - 7);
			case YOU -> you(ui, x, y, w);
			case LIGHT -> light(ui, x, y, w);
			case LENS -> lens(ui, x, y, w);
		}
	}

	private void hint(Ui ui, int mid) {
		float a = Math.clamp((9000 - (Util.getMillis() - since)) / 900f, 0f, 1f);
		if (a <= 0) return;
		String s = "Drag to turn. Right button: look around. Wheel: closer.";
		int w = ui.width(Skin.body(s)) + 22;
		int x = part == null ? mid - w / 2 : Math.min(mid - w / 2, width - 138 - w);
		ui.pane(x, 11, w, 19, a, 0);
		ui.center(Skin.body(s), x + w / 2, 17, Skin.white(a));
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

	/** Two next to each other, the first one is to stand as you are. */
	private void poses(Ui ui, int x, int y, int w, int h) {
		int gap = 4, tw = (w - 5 - gap) / 2, th = 62, n = POSES.size() + 1, now = 1 + POSES.indexOf(Studio.pose);
		int off = ui.startScroll("poses", x, y, w, h);
		for (int i = 0; i < n; i++) {
			int tx = x + i % 2 * (tw + gap), ty = y - off + i / 2 * (th + gap), k = i;
			if (ty + th < y || ty > y + h) continue;
			String id = "pose" + i;
			ui.card(id, tx, ty, tw, th);
			if (i == now) ui.lit(tx, ty, tw, th, 0.30f, 1f);
			if (i == 0) ui.sign(Sign.CROSS, tx + tw / 2f, ty + 26, 15, Skin.white(0.85f));
			else {
				Dance d = POSES.get(i - 1);
				Person.draw(ui.g, tx + tw / 2f, ty + 46, 32, d.view(), 0, 0, d);
			}
			ui.center(Skin.small(ui.trimSmall(i == 0 ? "As you are" : POSES.get(i - 1).name(), tw - 2)), tx + tw / 2, ty + 50, i == now ? Skin.TEXT : Skin.MUTED);
			ui.focus(id, tx, ty, tw, th);
			ui.zone(id, tx, ty, tw, th, () -> Studio.pose(k == 0 ? Studio.pose : POSES.get(k - 1)));
		}
		ui.endScroll("poses", x, y, w, h, (n + 1) / 2 * (th + gap) - gap, 5);
	}

	private int flip(Ui ui, String id, String label, boolean on, int x, int y, int w, Runnable act) {
		float t = ui.anim("n:" + id, ui.hover(x + 4, y, w - 8, 20) || ui.focused(id), 18);
		if (t > 0) ui.slab(x + 4, y, w - 8, 20, Skin.white(0.10f * t));
		ui.text(ui.trim(label, w - 46), x + 11, y + 6, Skin.TEXT);
		ui.toggle(id + "!", on, x + w - 31, y + 5);
		ui.focus(id, x + 4, y, w - 8, 20);
		ui.zone(id, x + 4, y, w - 8, 20, act);
		return y + 21;
	}

	private void you(Ui ui, int x, int y, int w) {
		int at = y + 5;
		at = flip(ui, "eyes", "Look here", Studio.eyes, x, at, w, () -> Studio.eyes = !Studio.eyes);
		at = flip(ui, "armor", "Armor", Studio.armor, x, at, w, () -> Studio.armor = !Studio.armor);
		at = flip(ui, "hands", "In your hand", Studio.hands, x, at, w, () -> Studio.hands = !Studio.hands);
		flip(ui, "lamp", "Light on you", Studio.lamp, x, at, w, () -> Studio.lamp = !Studio.lamp);
	}

	private static final String[] TIMES = {"As it is", "Sunrise", "Noon", "Sunset", "Night"};
	private static final int[] WHEN = {-1, 23300, 6000, 12600, 18000};

	private void light(Ui ui, int x, int y, int w) {
		int at = y + 5;
		for (int i = 0; i < TIMES.length; i++) {
			int when = WHEN[i];
			boolean on = Studio.time == when;
			String id = "time" + i;
			float t = ui.anim("n:" + id, ui.hover(x + 5, at, w - 10, 18) || ui.focused(id), 18);
			if (on) ui.lit(x + 5, at, w - 10, 18, 0.42f, 1f);
			else if (t > 0) ui.slab(x + 5, at, w - 10, 18, Skin.white(0.12f * t));
			ui.center(Skin.body(TIMES[i]), x + w / 2, at + 5, Skin.white(on ? 1f : 0.80f + 0.20f * t));
			ui.focus(id, x + 5, at, w - 10, 18);
			ui.zone(id, x + 5, at, w - 10, 18, () -> Studio.time = when);
			at += 19;
		}
		int real = (int) Math.floorMod(minecraft.level.getOverworldClockTime(), 24000L), now = Studio.time < 0 ? real : Studio.time; // a day starts at 6 o'clock in the morning
		ui.sign(Sign.SUN, x + 15, at + 11, 10, Skin.white(0.8f));
		ui.sign(Sign.MOON, x + w - 15, at + 11, 10, Skin.white(0.8f));
		ui.slider("day", x + 25, at + 6, w - 50, Math.floorMod(now + 1000, 24000) / 24000.0, v -> Studio.time = Math.floorMod((int) Math.round(v * 23990) - 1000, 24000));
		flip(ui, "clear", "Clear sky", Studio.clear, x, at + 24, w, () -> Studio.clear = !Studio.clear);
	}

	private void lens(Ui ui, int x, int y, int w) {
		double log = Math.log(Studio.NEAR / Studio.WIDE);
		ui.text("Closer", x + 11, y + 8, Skin.TEXT);
		ui.slider("near", x + 10, y + 19, w - 20, Math.log(Studio.near() / Studio.WIDE) / log, v -> Studio.near((float) (Studio.WIDE * Math.exp(v * log))));
		ui.text("Height", x + 11, y + 38, Skin.TEXT);
		ui.slider("high", x + 10, y + 49, w - 20, (Studio.height - Studio.LOW) / (Studio.HIGH - Studio.LOW), v -> Studio.height = (float) (Studio.LOW + v * (Studio.HIGH - Studio.LOW)));
	}

	// ---------------------------------------------------------------- mouse and keys

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
		if (super.mouseClicked(e, doubled)) return true;
		if (!over(e.x(), e.y())) held = e.button() == InputConstants.MOUSE_BUTTON_LEFT ? 0 : 1;
		return true;
	}

	/** Whether this is on one of the panes. */
	private boolean over(double x, double y) { return y > height - 46 && Math.abs(x - width / 2.0) < 140 || side != null && x >= side[0] && x < side[0] + side[2] && y >= side[1] && y < side[1] + side[3]; }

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
		if (ui.scroll(x, y, v) || over(x, y)) return true;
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
