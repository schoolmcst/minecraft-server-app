package io.github.schoolmcst.oxygen.worlds;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.menu.TitleMenu;
import io.github.schoolmcst.oxygen.servers.ServerIcon;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Photo;
import io.github.schoolmcst.oxygen.ui.Sign;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;

import java.lang.ref.WeakReference;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

/** Your worlds with their pictures, the one you played last first. One click on it and you are in. */
public final class WorldsScreen extends OxScreen {
	private static WeakReference<Screen> full = new WeakReference<>(null);

	private List<LevelSummary> all;
	private boolean asked;
	private LevelSummary leaving; // the one that is about to be deleted, if you say yes
	private EditBox search;

	public WorldsScreen(Screen back) { super("Worlds", back); }

	/** This page in place of the game's own list, unless that one was asked for with "Full list". */
	public static Screen instead(Screen s) {
		if (s == null || s.getClass() != SelectWorldScreen.class || !enabled() || full.refersTo(s)) return s;
		return new WorldsScreen(new TitleScreen());
	}

	public static boolean enabled() { return TitleMenu.enabled() && Config.bool("look.worlds", true); }

	private void openFull() {
		Screen s = new SelectWorldScreen(this);
		full = new WeakReference<>(s);
		minecraft.gui.setScreen(s);
	}

	private void load() {
		asked = true;
		try {
			LevelStorageSource from = minecraft.getLevelSource();
			from.loadLevelSummaries(from.findLevelCandidates()).thenAcceptAsync(found -> all = found.stream().sorted().toList(), minecraft).exceptionally(t -> {
				Oxygen.LOG.warn("The worlds can't be listed", t);
				minecraft.execute(this::openFull); // it explains what is wrong
				return null;
			});
		} catch (Exception e) {
			Oxygen.LOG.warn("The worlds can't be listed", e);
			all = List.of();
		}
	}

	@Override
	protected void init() {
		if (!asked) load();
		String s = search == null ? "" : search.getValue();
		search = box(0, 0, 70, "Search", 40);
		search.setValue(s);
		addRenderableWidget(search);
	}

	/** Coming back from one of the game's pages: something may have changed there. */
	@Override
	public void added() {
		super.added();
		asked = false;
	}

	private void create() { CreateWorldScreen.openFresh(minecraft, () -> minecraft.gui.setScreen(this)); }

	private void play(LevelSummary s) {
		if (s.isDisabled()) return;
		if (!s.primaryActionActive()) openFull();
		else minecraft.createWorldOpenFlows().openWorld(s.getLevelId(), () -> minecraft.gui.setScreen(this));
	}

	private void edit(LevelSummary s) {
		LevelStorageSource.LevelStorageAccess at = null;
		try {
			LevelStorageSource.LevelStorageAccess open = at = minecraft.getLevelSource().validateAndCreateAccess(s.getLevelId());
			minecraft.gui.setScreen(EditWorldScreen.create(minecraft, open, changed -> {
				open.safeClose();
				minecraft.gui.setScreen(this);
			}));
		} catch (Exception e) {
			Oxygen.LOG.warn("Could not open {}", s.getLevelId(), e);
			if (at != null) at.safeClose();
			SystemToast.onWorldAccessFailure(minecraft, s.getLevelId());
		}
	}

	private void delete(LevelSummary s) {
		leaving = null;
		all = all.stream().filter(x -> x != s).toList();
		Util.ioPool().execute(() -> {
			try (LevelStorageSource.LevelStorageAccess at = minecraft.getLevelSource().createAccess(s.getLevelId())) {
				at.deleteLevel();
			} catch (Exception e) {
				Oxygen.LOG.warn("Could not delete {}", s.getLevelId(), e);
				minecraft.execute(() -> SystemToast.onWorldDeleteFailure(minecraft, s.getLevelId()));
			}
			minecraft.execute(this::load);
		});
	}

	static String name(LevelSummary s) { return s.getLevelName().isBlank() ? s.getLevelId() : s.getLevelName(); }

	private static String ago(long when) {
		if (when <= 0) return "";
		LocalDate day = LocalDate.ofInstant(Instant.ofEpochMilli(when), ZoneId.systemDefault());
		long days = ChronoUnit.DAYS.between(day, LocalDate.now());
		if (days <= 0) return "Today";
		if (days == 1) return "Yesterday";
		if (days < 14) return days + " days ago";
		return DateTimeFormatter.ofPattern(day.getYear() == LocalDate.now().getYear() ? "MMMM d" : "MMMM d, yyyy", Locale.ENGLISH).format(day);
	}

	/** How it is played, and when that was the last time. */
	private static String line(LevelSummary s) {
		String mode = s.isHardcore() ? "hardcore" : s.getGameMode().getName(), ago = ago(s.getLastPlayed());
		return mode.substring(0, 1).toUpperCase(Locale.ROOT) + mode.substring(1) + (ago.isEmpty() ? "" : "  ·  " + ago);
	}

	/** What there is to know before opening it, or null. */
	private static String warning(LevelSummary s) {
		if (s.isLocked()) return "Open in another game";
		if (s.requiresManualConversion()) return "Too old to be opened here";
		if (!s.isCompatible()) return "Only for " + s.getWorldVersionName().getString();
		if (s.isDowngrade()) return "Last played in newer " + s.getWorldVersionName().getString();
		return s.getWorldVersionName().getString().equals(SharedConstants.getCurrentVersion().name()) ? null : "Last played in " + s.getWorldVersionName().getString();
	}

	@Override
	protected void paint(Ui ui) {
		int w = Math.min(430, width - 24), x = (width - w) / 2, top = Math.max(10, height / 2 - 140), h = height - top * 2;
		ui.page(x, top, w, h);
		header(ui, "Worlds", null, x + 12, top + 11);
		int bx = x + w - 12;
		bx -= ui.button("new", Sign.PLUS, "New world", bx - 84, top + 11, 84, 19, Ui.Kind.PRIMARY, true, this::create) + 5;
		bx -= ui.button("full", "Full list", bx - 56, top + 11, 56, 19, Ui.Kind.GLASS, true, this::openFull) + 5;
		boolean many = all != null && all.size() > 4 && bx - 106 > x + 88;
		search.setVisible(many && leaving == null);
		if (many) {
			search.setX(bx - 80);
			search.setY(top + 16);
			ui.field(search, bx - 104, top + 11, 104, 19);
			ui.sign(Sign.SEARCH, bx - 92, top + 20.5f, 10, Skin.white(0.6f));
		} else if (!search.getValue().isEmpty()) search.setValue("");
		int ly = top + 40, lh = h - 41;
		if (all == null) {
			ui.center(Skin.body("Looking for your worlds…"), width / 2, top + h / 2, Skin.MUTED);
			return;
		}
		if (all.isEmpty()) {
			ui.sign(Sign.GLOBE, width / 2f, top + h / 2f - 34, 32, Skin.white(0.5f));
			ui.center(Skin.heavy("No worlds yet"), width / 2, top + h / 2 - 6, Skin.TEXT);
			ui.button("first", Sign.PLUS, "Make your first one", width / 2 - 66, top + h / 2 + 12, 132, 21, Ui.Kind.GLASS, true, this::create);
			return;
		}
		String word = search.getValue().trim().toLowerCase(Locale.ROOT);
		List<LevelSummary> some = word.isEmpty() ? all : all.stream().filter(s -> (s.getLevelName() + " " + s.getLevelId()).toLowerCase(Locale.ROOT).contains(word)).toList();
		if (some.isEmpty()) {
			ui.center(Skin.body("No world with that name."), width / 2, top + h / 2, Skin.MUTED);
			return;
		}
		int cols = w > 330 ? 2 : 1, cw = (w - 31 - (cols - 1) * 6) / cols, high = 50, off = ui.startScroll("worlds", x + 12, ly, w - 24, lh), y = ly - off;
		for (int i = 0; i < some.size(); i++) card(ui, some.get(i), i, x + 12 + i % cols * (cw + 6), y + i / cols * (high + 6), cw, high);
		ui.endScroll("worlds", x + 12, ly, w - 24, lh, (some.size() + cols - 1) / cols * (high + 6) - 6, 10);
	}

	private void card(Ui ui, LevelSummary s, int i, int x, int y, int w, int h) {
		boolean dead = s.isDisabled(), hot = ui.hover(x, y, w, h);
		String id = "world" + i, warning = warning(s);
		float t = ui.anim(id, hot && !dead, 16);
		ui.card(id, x, y, w, h);
		if (t > 0 && !dead) ui.lit(x, y, w, h, 0.16f * t, 0.9f * t);
		Identifier photo = Photo.of(s.getIcon());
		int side = h - 10;
		if (photo != null) ui.picture(photo, x + 5, y + 5, side, 6.5f, 0, 0, 64, 64, 64);
		else ServerIcon.plain(ui, s.getLevelId(), Sign.GLOBE, x + 5, y + 5, side);
		if (t > 0.02f) { // what a click does
			ui.slab(x + 5, y + 5, side, side, 6.5f, Skin.night(0.42f * t));
			ui.sign(Sign.PLAY, x + 5 + side / 2f, y + 5 + side / 2f, 15, Skin.white(t));
		}
		boolean tools = hot || ui.focused("edit" + i) || ui.focused("del" + i);
		int tx = x + side + 14, room = w - side - 20;
		ui.heavy(ui.trimHeavy(name(s), room), tx, y + (warning == null ? 13 : 8), Skin.TEXT);
		ui.small(ui.trimSmall(line(s), tools ? room - 42 : room), tx, y + (warning == null ? 27 : 21), Skin.MUTED);
		if (warning != null) ui.small(ui.trimSmall(warning, tools ? room - 42 : room), tx, y + 33, dead ? Skin.WARN : Skin.SUN);
		ui.focus(id, x, y, w, h);
		ui.zone(id, x, y, w, h, () -> play(s));
		if (!tools) return;
		if (s.canEdit()) ui.button("edit" + i, Sign.SLIDERS, null, x + w - 46, y + h - 23, 18, 18, Ui.Kind.GLASS, true, () -> edit(s));
		if (s.canDelete()) ui.button("del" + i, Sign.TRASH, null, x + w - 24, y + h - 23, 18, 18, Ui.Kind.DANGER, true, () -> leaving = s);
		if (s.canEdit() && ui.hover(x + w - 46, y + h - 23, 18, 18)) ui.tip("Rename, back up and more");
		if (s.canDelete() && ui.hover(x + w - 24, y + h - 23, 18, 18)) ui.tip("Delete");
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		if (!asked) load();
		if (leaving == null) {
			super.extractRenderState(g);
			return;
		}
		ui.begin(g);
		paint(ui);
		ui.block();
		g.nextStratum();
		int w = 236, h = 92, x = (width - w) / 2, y = height / 2 - 50;
		ui.dialog(x, y, w, h);
		ui.text(Skin.title("Delete this world?"), x + 15, y + 14, Skin.TEXT);
		ui.text(ui.trim(name(leaving) + " will be gone for good.", w - 30), x + 15, y + 33, Skin.MUTED);
		ui.button("keep", "Keep it", x + 14, y + h - 33, 66, 19, Ui.Kind.GLASS, true, () -> leaving = null);
		LevelSummary s = leaving;
		ui.button("delete", Sign.TRASH, "Delete", x + w - 84, y + h - 33, 70, 19, Ui.Kind.DANGER, true, () -> delete(s));
		ui.end(width, height);
	}

	@Override
	public void onClose() {
		if (leaving != null) leaving = null;
		else super.onClose();
	}
}
