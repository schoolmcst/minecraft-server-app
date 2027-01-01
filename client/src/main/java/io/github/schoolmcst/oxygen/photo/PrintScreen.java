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
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** What became of a picture: it gets a look, a frame and a shape here, and then goes to the screenshots, where the launcher shows it too. */
public final class PrintScreen extends OxScreen {
	private enum Part {
		LOOK("Look"), FRAME("Frame"), SHAPE("Shape");

		final String label;

		Part(String label) { this.label = label; }
	}

	private static final int THUMB_W = 132, THUMB_H = 84;
	private static Part part = Part.LOOK;
	private static String said = "";

	private final BufferedImage raw;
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
		int side = 134, px = width - 12 - side, py = 38, ph = height - py - 12;
		ui.button("folder", Sign.FOLDER, null, px, 10, 20, 19, Ui.Kind.GLASS, true, () -> Blaze3D.openPath(folder()));
		if (ui.hover(px, 10, 20, 19)) ui.tip("Your screenshots");
		ui.button("save", saved != null ? Sign.CHECK : Sign.SAVE, saving ? "One moment…" : saved != null ? "Saved" : failed ? "Try again" : "Save", px + 25, 10, side - 25, 19, saved != null ? Ui.Kind.GLASS : Ui.Kind.PRIMARY, !saving && saved == null, this::save);

		// ---- what there is to choose from
		ui.pane(px, py, side, ph, 1, 0);
		int tab = (side - 10) / 3;
		for (Part p : Part.values()) tab(ui, p, px + 5 + p.ordinal() * tab, py + 5, tab);
		int x = px + 6, y = py + 28, w = side - 8, h = ph - 29;
		switch (part) {
			case LOOK -> tiles(ui, "look", Darkroom.Tone.values().length, tone.ordinal(), i -> Darkroom.Tone.values()[i].label, looks, x, y, w, h, i -> {
				tone = Darkroom.Tone.values()[i];
				keep("photo.tone", tone);
			});
			case FRAME -> tiles(ui, "frame", frames.size(), frames.indexOf(frame), i -> frames.get(i).label, framed, x, y, w, h, i -> {
				frame = frames.get(i);
				keep("photo.frame", frame);
			});
			case SHAPE -> {
				tiles(ui, "cut", Darkroom.Cut.values().length, cut.ordinal(), i -> Darkroom.Cut.values()[i].label, null, x, y, w, h, i -> {
					cut = Darkroom.Cut.values()[i];
					keep("photo.cut", cut);
				});
				if (cut != Darkroom.Cut.WHOLE) {
					ui.small("Which part of it", x + 3, y + 112, Skin.MUTED);
					ui.slider("shift", x + 1, y + 123, w - 6, shift, v -> {
						if (Math.abs(v - shift) < 0.002) return;
						shift = (float) v;
						again();
					});
				}
			}
		}

		// ---- the picture, and what is written on it
		int left = 12, room = px - 12 - left, high = ph;
		boolean write = frame.words();
		words.setVisible(write);
		if (write) {
			high -= 27;
			int bw = Math.min(room, 220), bx = left + (room - bw) / 2, by = py + ph - 20;
			words.setX(bx + 11);
			words.setY(by + 6);
			words.setWidth(bw - 20);
			ui.field(words, bx, by, bw, 20);
		}
		if (shown != null) {
			double k = Math.min(room / (double) shown.wide, high / (double) shown.high);
			int iw = (int) Math.round(shown.wide * k), ih = (int) Math.round(shown.high * k), ix = left + (room - iw) / 2, iy = py + (high - ih) / 2;
			ui.g.fill(ix - 2, iy - 1, ix + iw + 2, iy + ih + 3, 0x50020410);
			shown.draw(ui, ix, iy, iw, ih);
		} else ui.center(Skin.body(working ? "One moment…" : "That did not work."), left + room / 2, py + high / 2, Skin.MUTED);
		float flash = 1 - (Util.getMillis() - since) / 320f;
		if (flash > 0) {
			ui.g.nextStratum();
			ui.g.fill(0, 0, width, height, Skin.white(0.9f * flash * flash));
		}
	}

	private void tab(Ui ui, Part p, int x, int y, int w) {
		boolean on = part == p;
		String id = "part" + p;
		int h = 18;
		float t = ui.anim("n:" + id, ui.hover(x, y, w, h) || ui.focused(id), 18);
		if (on) ui.lit(x, y, w, h, 0.42f, 1f);
		else if (t > 0) ui.slab(x, y, w, h, Skin.white(0.12f * t));
		ui.center(Skin.heavy(p.label), x + w / 2, y + 5, Skin.white(on ? 1f : 0.80f + 0.20f * t));
		ui.focus(id, x, y, w, h);
		ui.zone(id, x, y, w, h, () -> part = p);
	}

	/** Small pictures, two next to each other. Without {@code from} they are the outlines of the shapes. */
	private void tiles(Ui ui, String kind, int n, int now, IntFunction<String> name, Print from, int x, int y, int w, int h, IntConsumer pick) {
		int gap = 4, tw = (w - 5 - gap) / 2, th = 51, off = ui.startScroll(kind, x, y, w, h);
		for (int i = 0; i < n; i++) {
			int tx = x + i % 2 * (tw + gap), ty = y - off + i / 2 * (th + gap), k = i;
			if (ty + th < y || ty > y + h) continue;
			String id = kind + i;
			ui.card(id, tx, ty, tw, th);
			if (i == now) ui.lit(tx, ty, tw, th, 0.30f, 1f);
			if (from != null) from.draw(ui, tx + (tw - 52) / 2, ty + 4, 52, 33, i, n);
			else if (kind.equals("cut")) {
				double wide = i == 0 ? raw.getWidth() / (double) raw.getHeight() : Darkroom.Cut.values()[i].wide, one = Math.min(40 / wide, 28);
				ui.frame(tx + tw / 2f - (float) (one * wide / 2), ty + 20 - (float) one / 2, (float) (one * wide), (float) one, 3, Skin.white(0.9f));
			}
			ui.center(Skin.small(ui.trimSmall(name.apply(i), tw - 4)), tx + tw / 2, ty + 39, i == now ? Skin.TEXT : Skin.MUTED);
			ui.focus(id, tx, ty, tw, th);
			ui.zone(id, tx, ty, tw, th, () -> {
				pick.accept(k);
				again();
			});
		}
		ui.endScroll(kind, x, y, w, h, (n + 1) / 2 * (th + gap) - gap, 5);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (getFocused() == words && (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER)) {
			setFocused(null);
			return true;
		}
		return super.keyPressed(e);
	}
}
