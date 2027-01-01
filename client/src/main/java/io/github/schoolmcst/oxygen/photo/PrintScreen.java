package io.github.schoolmcst.oxygen.photo;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.features.NewYear;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Util;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** What became of a picture: it gets a look, a frame and a shape here, and then goes to the screenshots, where the launcher shows it too. */
public final class PrintScreen extends OxScreen {
	private enum Part {
		LOOK("Look", Sign.BRUSH), FRAME("Frame", Sign.PHOTO), SHAPE("Shape", Sign.SCREEN);

		final String label;
		final Sign sign;

		Part(String label, Sign sign) {
			this.label = label;
			this.sign = sign;
		}
	}

	private static final int THUMB_W = 132, THUMB_H = 84;
	private static Part part = Part.LOOK;
	private static String said = "";

	private final BufferedImage raw;
	private final Strip strip = new Strip();
	private final List<Darkroom.Frame> frames = Arrays.stream(Darkroom.Frame.values()).filter(f -> f != Darkroom.Frame.YEAR || NewYear.near()).toList();
	private final long since = Util.getMillis();
	private Darkroom.Tone tone = pick(Darkroom.Tone.values(), "photo.tone");
	private Darkroom.Frame frame = pick(Darkroom.Frame.values(), "photo.frame");
	private Darkroom.Cut cut = pick(Darkroom.Cut.values(), "photo.cut");
	private float shift = 0.5f;
	private EditBox words;
	private Print shown, looks, framed;
	/** Counts what was asked for: only the newest answer is shown. */
	private int asked;
	private boolean working;
	private Path saved;
	private boolean saving, failed;

	PrintScreen(Screen back, BufferedImage raw) {
		super("Your picture", back);
		this.raw = raw;
		if (!frames.contains(frame)) frame = Darkroom.Frame.NONE;
	}

	private static <T extends Enum<T>> T pick(T[] all, String key) {
		String s = Config.str(key, "");
		for (T t : all) if (t.name().equalsIgnoreCase(s)) return t;
		return all[0];
	}

	private static void keep(String key, Enum<?> v) { Config.set(key, v.name().toLowerCase(Locale.ROOT)); }

	@Override
	protected void init() {
		words = box(0, 0, 120, "Write something", 40);
		words.setValue(said);
		words.setResponder(s -> {
			if (s.equals(said)) return;
			said = s;
			again();
		});
		addRenderableWidget(words);
		if (shown == null) {
			thumbs();
			again();
		}
	}

	@Override
	public void removed() {
		super.removed();
		for (Print p : new Print[]{shown, looks, framed}) if (p != null) p.drop();
		shown = looks = framed = null;
		asked++;
	}

	private Darkroom.Order order() {
		LocalDate d = LocalDate.now();
		return new Darkroom.Order(tone, cut, shift, frame, said.strip(), d.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)), String.valueOf(d.plusDays(10).getYear()));
	}

	/** Makes the picture anew, as large as it is shown. */
	private void again() {
		saved = null;
		failed = false;
		int id = ++asked;
		Darkroom.Order o = order();
		int most = (int) Math.clamp(Math.max(width, height) * minecraft.getWindow().getGuiScale() * 0.75, 200, 1700);
		working = true;
		CompletableFuture.supplyAsync(() -> Darkroom.make(raw, o, most), Util.backgroundExecutor()).whenCompleteAsync((i, t) -> {
			if (id != asked) return;
			working = false;
			if (t != null) {
				Oxygen.LOG.error("The picture can't be made", t);
				return;
			}
			if (shown != null) shown.drop();
			shown = new Print(i);
		}, minecraft);
	}

	/** The small ones: every look and every frame on your own picture. */
	private void thumbs() {
		int id = asked + 1; // the answer is for the page that is open now
		CompletableFuture.supplyAsync(() -> {
			double k = Math.min(raw.getWidth() / (double) THUMB_W, raw.getHeight() / (double) THUMB_H);
			int w = (int) (THUMB_W * k), h = (int) (THUMB_H * k);
			BufferedImage small = Darkroom.scaled(raw, (raw.getWidth() - w) / 2, (raw.getHeight() - h) / 2, w, h, THUMB_W, THUMB_H);
			BufferedImage a = new BufferedImage(THUMB_W * Darkroom.Tone.values().length, THUMB_H, BufferedImage.TYPE_INT_ARGB), b = new BufferedImage(THUMB_W * frames.size(), THUMB_H, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = a.createGraphics(), f = b.createGraphics();
			f.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			for (Darkroom.Tone t : Darkroom.Tone.values()) g.drawImage(Darkroom.tone(Darkroom.scaled(small, 0, 0, THUMB_W, THUMB_H, THUMB_W, THUMB_H), t), t.ordinal() * THUMB_W, 0, null);
			for (int i = 0; i < frames.size(); i++) {
				BufferedImage one = Darkroom.frame(Darkroom.scaled(raw, (raw.getWidth() - w) / 2, (raw.getHeight() - h) / 2, w, h, THUMB_W * 2, THUMB_H * 2), new Darkroom.Order(Darkroom.Tone.PLAIN, Darkroom.Cut.WHOLE, 0, frames.get(i), "Hello", "", order().year()));
				double s = Math.min(THUMB_W / (double) one.getWidth(), THUMB_H / (double) one.getHeight());
				int ow = (int) Math.round(one.getWidth() * s), oh = (int) Math.round(one.getHeight() * s);
				BufferedImage fit = Darkroom.scaled(one, 0, 0, one.getWidth(), one.getHeight(), ow, oh);
				f.drawImage(fit, i * THUMB_W + (THUMB_W - ow) / 2, (THUMB_H - oh) / 2, null);
			}
			return new BufferedImage[]{a, b};
		}, Util.backgroundExecutor()).whenCompleteAsync((i, t) -> {
			if (t != null) Oxygen.LOG.error("The small pictures can't be made", t);
			else if (minecraft.gui.screen() == this && asked >= id) {
				looks = new Print(i[0]);
				framed = new Print(i[1]);
			}
		}, minecraft);
	}

	private void save() {
		if (saving || saved != null) return;
		saving = true;
		Darkroom.Order o = order();
		Path folder = folder();
		CompletableFuture.supplyAsync(() -> {
			try {
				Files.createDirectories(folder);
				String name = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss"));
				Path p = folder.resolve(name + ".png"); // the same kind of name that the game gives them
				for (int n = 1; Files.exists(p); n++) p = folder.resolve(name + "_" + n + ".png");
				ImageIO.write(Darkroom.make(raw, o, 0), "png", p.toFile());
				return p;
			} catch (Exception e) {
				Oxygen.LOG.error("The picture can't be saved", e);
				return null;
			}
		}, Util.ioPool()).thenAcceptAsync(p -> {
			saving = false;
			saved = p;
			failed = p == null;
		}, minecraft);
	}

	private Path folder() { return minecraft.gameDirectory.toPath().resolve("screenshots"); }

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		super.extractBackground(g);
		g.fill(0, 0, width, height, 0xC00B0E1C);
	}

	@Override
	protected void paint(Ui ui) {
		header(ui, "Your picture", null, 12, 10);
		ui.button("folder", Sign.FOLDER, null, width - 12 - 82 - 24, 10, 20, 19, Ui.Kind.GLASS, true, () -> Blaze3D.openPath(folder()));
		if (ui.hover(width - 118, 10, 20, 19)) ui.tip("Your screenshots");
		ui.button("save", saved != null ? Sign.CHECK : Sign.SAVE, saving ? "One moment…" : saved != null ? "Saved" : failed ? "Try again" : "Save", width - 12 - 82, 10, 82, 19, saved != null ? Ui.Kind.GLASS : Ui.Kind.PRIMARY, !saving && saved == null, this::save);

		int th = 57, y = height - th - 12, row = y - 24, x = 12, w = width - 24;
		for (Part p : Part.values()) x = tab(ui, p, x, row);
		boolean write = frame.words();
		words.setVisible(write);
		if (write) {
			int bw = Math.min(170, width - 12 - x - 10);
			words.setX(width - 12 - bw + 10);
			words.setY(row + 5);
			words.setWidth(bw - 18);
			ui.field(words, width - 12 - bw, row, bw, 19);
		}
		switch (part) {
			case LOOK -> strip.draw(ui, "look", Darkroom.Tone.values().length, tone.ordinal(), 12, y, w, 62, th, (i, tx, ty) -> thumb(ui, looks, i, Darkroom.Tone.values().length, Darkroom.Tone.values()[i].label, tx, ty, tone.ordinal() == i), i -> {
				tone = Darkroom.Tone.values()[i];
				keep("photo.tone", tone);
				again();
			});
			case FRAME -> strip.draw(ui, "frame", frames.size(), frames.indexOf(frame), 12, y, w, 62, th, (i, tx, ty) -> thumb(ui, framed, i, frames.size(), frames.get(i).label, tx, ty, frames.get(i) == frame), i -> {
				frame = frames.get(i);
				keep("photo.frame", frame);
				again();
			});
			case SHAPE -> shapes(ui, y, w, th);
		}

		int ay = 38, ah = row - 9 - ay;
		if (shown != null) {
			double k = Math.min(w / (double) shown.wide, ah / (double) shown.high);
			int pw = (int) Math.round(shown.wide * k), ph = (int) Math.round(shown.high * k), px = (width - pw) / 2, py = ay + (ah - ph) / 2;
			ui.g.fill(px - 2, py - 1, px + pw + 2, py + ph + 3, 0x50020410);
			shown.draw(ui, px, py, pw, ph);
		} else ui.center(Skin.body(working ? "One moment…" : "That did not work."), width / 2, ay + ah / 2, Skin.MUTED);
		float flash = 1 - (Util.getMillis() - since) / 320f;
		if (flash > 0) {
			ui.g.nextStratum();
			ui.g.fill(0, 0, width, height, Skin.white(0.9f * flash * flash));
		}
	}

	private int tab(Ui ui, Part p, int x, int y) {
		boolean on = part == p;
		String id = "part" + p;
		int w = ui.width(Skin.heavy(p.label)) + 31, h = 19;
		float t = ui.anim("n:" + id, ui.hover(x, y, w, h) || ui.focused(id), 18);
		if (on) ui.lit(x, y, w, h, 0.42f, 1f);
		else if (t > 0) ui.slab(x, y, w, h, Skin.white(0.12f * t));
		int ink = Skin.white(on ? 1f : 0.80f + 0.20f * t);
		ui.sign(p.sign, x + 12, y + h / 2f, 11, ink);
		ui.heavy(p.label, x + 22, y + 6, ink);
		ui.focus(id, x, y, w, h);
		ui.zone(id, x, y, w, h, () -> part = p);
		return x + w + 3;
	}

	private void thumb(Ui ui, Print from, int i, int n, String name, int x, int y, boolean on) {
		if (from != null) from.draw(ui, x + 4, y + 5, 54, 34, i, n);
		ui.center(Skin.small(ui.trimSmall(name, 58)), x + 31, y + 44, on ? Skin.TEXT : Skin.MUTED);
	}

	private void shapes(Ui ui, int y, int w, int th) {
		Darkroom.Cut[] all = Darkroom.Cut.values();
		int tw = 58, gap = 4, right = cut == Darkroom.Cut.WHOLE ? 0 : Math.min(150, w - 4 * (tw + gap) - 16), x = 12 + (w - 4 * (tw + gap) + gap - (right > 0 ? right + 16 : 0)) / 2;
		for (int i = 0; i < all.length; i++) {
			Darkroom.Cut c = all[i];
			String id = "cut" + i;
			double wide = c == Darkroom.Cut.WHOLE ? raw.getWidth() / (double) raw.getHeight() : c.wide, k = Math.min(40 / wide, 30);
			ui.card(id, x, y, tw, th);
			if (c == cut) ui.lit(x, y, tw, th, 0.30f, 1f);
			float cw = (float) (k * wide), ch = (float) k;
			ui.frame(x + tw / 2f - cw / 2, y + 22 - ch / 2, cw, ch, 3, Skin.white(0.9f));
			ui.center(Skin.small(c.label), x + tw / 2, y + 44, c == cut ? Skin.TEXT : Skin.MUTED);
			ui.focus(id, x, y, tw, th);
			ui.zone(id, x, y, tw, th, () -> {
				cut = c;
				keep("photo.cut", c);
				again();
			});
			x += tw + gap;
		}
		if (right <= 40) return;
		ui.small("Which part", x + 16, y + 17, Skin.MUTED);
		ui.slider("shift", x + 14, y + 29, right, shift, v -> {
			if (Math.abs(v - shift) < 0.002) return;
			shift = (float) v;
			again();
		});
	}

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) { return part != Part.SHAPE && strip.over(x, y) && strip.scroll(v) || super.mouseScrolled(x, y, h, v); }

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (getFocused() == words && (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER)) {
			setFocused(null);
			return true;
		}
		return super.keyPressed(e);
	}
}
