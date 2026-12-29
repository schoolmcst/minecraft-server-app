package io.github.schoolmcst.oxygen.worlds;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

/** Make a modded world: a name, then as many mods as you like. Also changes the mods of one that exists. */
public final class ModPickerScreen extends OxScreen {
	private static final String[][] KINDS = {{"Popular", null}, {"Adventure", "adventure"}, {"Mobs", "mobs"}, {"Magic", "magic"}, {"Tech", "technology"},
			{"Terrain", "worldgen"}, {"Decor", "decoration"}, {"Food", "food"}, {"Handy", "utility"}};
	/** Fabric API is part of OXYGEN's own setup, so packs never need their own copy. */
	private static final Set<String> HAVE = Set.of("P7dR8mSH", "fabric-api");
	private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "OXYGEN mods");
		t.setDaemon(true);
		return t;
	});

	private final WorldPacks.Pack pack;
	private final Map<String, String> picked = new LinkedHashMap<>();
	private volatile List<Modrinth.Project> found = List.of();
	private volatile String state = "Loading…";
	private volatile String job;
	private volatile String problem;
	private volatile long got, all;
	private EditBox name, search;
	private int kind, asked;
	private long typed;
	private boolean onlyPicked;

	public ModPickerScreen(Screen back, WorldPacks.Pack pack) {
		super(pack == null ? "New modded world" : "Mods", back);
		this.pack = pack;
		if (pack != null) for (WorldPacks.Mod m : pack.mods) if (m.title != null) picked.put(m.project, m.title);
	}

	@Override
	protected void init() {
		String n = name == null ? (pack == null ? "" : pack.name) : name.getValue(), s = search == null ? "" : search.getValue();
		int x = left(), w = wide();
		name = box(x + 23, top() + 41, w / 2 - 40, "Name your world", 40);
		search = box(x + w / 2 + 14, top() + 41, w / 2 - 40, "Search mods", 50);
		name.setValue(n);
		search.setValue(s);
		search.setResponder(t -> typed = System.currentTimeMillis());
		addRenderableWidget(name);
		addRenderableWidget(search);
		if (asked == 0) look();
	}

	private int wide() { return Math.min(450, width - 20); }

	private int left() { return (width - wide()) / 2; }

	private int top() { return Math.max(8, height / 2 - 140); }

	private void look() {
		int me = ++asked;
		String q = search.getValue().trim(), cat = KINDS[kind][1];
		state = "Loading…";
		ui.resetScroll("found");
		WORK.submit(() -> {
			if (me != asked) return;
			try {
				List<Modrinth.Project> l = Modrinth.search("mod", q, cat, WorldPacks.gameVersion(), 40);
				if (me != asked) return;
				found = l.stream().filter(p -> !HAVE.contains(p.id())).toList();
				state = found.isEmpty() ? "Nothing found for Minecraft " + WorldPacks.gameVersion() + "." : "";
			} catch (Exception e) {
				Oxygen.LOG.warn("Mod search failed", e);
				if (me == asked) state = "Modrinth can't be reached right now. Check your internet.";
			}
		});
	}

	@Override
	public void tick() {
		if (typed > 0 && System.currentTimeMillis() - typed > 350) {
			typed = 0;
			onlyPicked = false;
			look();
		}
	}

	// ---------------------------------------------------------------- putting it together

	private void build() {
		String title = name.getValue().isBlank() ? "My modded world" : name.getValue().trim(), mc = WorldPacks.gameVersion();
		Map<String, String> want = new LinkedHashMap<>(picked);
		job = "Getting ready…";
		problem = null;
		got = all = 0;
		WORK.submit(() -> {
			WorldPacks.Pack p = pack != null ? pack : WorldPacks.fresh(title);
			try {
				List<Modrinth.File> files = new ArrayList<>();
				List<WorldPacks.Mod> mods = new ArrayList<>();
				Set<String> seen = new HashSet<>(HAVE);
				ArrayDeque<String[]> todo = new ArrayDeque<>(); // project, title, who needs it
				want.forEach((id, t) -> todo.add(new String[]{id, t, null}));
				while (!todo.isEmpty()) {
					String[] t = todo.poll();
					if (!seen.add(t[0])) continue;
					String nice = t[1] != null ? t[1] : Modrinth.title(t[0]);
					job = "Finding " + nice;
					Modrinth.File f = Modrinth.newest(t[0], mc, "fabric");
					if (f == null) throw new IOException(t[2] == null ? nice + " isn't out for Minecraft " + mc + " yet. Take it off and try again."
							: t[2] + " needs " + nice + ", which isn't out for Minecraft " + mc + " yet. Take " + t[2] + " off and try again.");
					files.add(f);
					WorldPacks.Mod m = new WorldPacks.Mod();
					m.project = t[0];
					m.title = t[2] == null ? nice : null; // helpers aren't shown as picked
					m.version = f.versionName();
					m.file = f.name();
					mods.add(m);
					all += f.size();
					for (String need : f.needs()) todo.add(new String[]{need, null, t[2] == null ? nice : t[2]});
				}
				Path folder = p.folder().resolve("mods");
				Set<String> keep = new HashSet<>();
				for (Modrinth.File f : files) {
					job = "Downloading " + f.name();
					keep.add(Modrinth.download(f, folder, n -> got += n).getFileName().toString());
				}
				Files.createDirectories(folder);
				try (Stream<Path> s = Files.list(folder)) {
					for (Path x : s.filter(x -> x.toString().endsWith(".jar") && !keep.contains(x.getFileName().toString())).toList()) Files.delete(x);
				}
				p.name = title;
				p.minecraft = mc;
				p.mods = mods;
				WorldPacks.save(p);
				minecraft.execute(() -> {
					job = null;
					minecraft.gui.setScreen(new RestartScreen(back, p));
				});
			} catch (Exception e) {
				Oxygen.LOG.warn("Modded world could not be made", e);
				problem = e.getMessage() == null ? e.toString() : e.getMessage();
				job = null;
			}
		});
	}

	// ---------------------------------------------------------------- drawing

	@Override
	protected void paint(Ui ui) {
		int x = left(), w = wide(), y = top(), h = height - y * 2;
		ui.page(x, y, w, h);
		header(ui, pack == null ? "New modded world" : pack.name, null, x + 12, y + 11);
		String site = "Mods from Modrinth, for Minecraft " + WorldPacks.gameVersion();
		if (w > 330) ui.right(Skin.small(site), x + w - 15, y + 17, Skin.MUTED);
		ui.field(name, x + 12, y + 36, w / 2 - 15, 19);
		ui.field(search, x + w / 2 + 3, y + 36, w / 2 - 15, 19);

		int cx = x + 12, cy = y + 61;
		for (int i = 0; i < KINDS.length; i++) {
			int k = i, need = ui.chipWidth(KINDS[i][0]);
			if (cx + need > x + w - 12) break;
			cx += ui.chip("k" + i, KINDS[i][0], !onlyPicked && kind == i, cx, cy, () -> {
				kind = k;
				onlyPicked = false;
				look();
			}) + 1;
		}

		int ly = y + 83, lh = h - 83 - 37, rows, off = ui.startScroll("found", x + 12, ly, w - 24, lh), ry = ly - off;
		if (onlyPicked) {
			rows = picked.size();
			int i = 0;
			for (Map.Entry<String, String> e : List.copyOf(picked.entrySet())) row(ui, "p" + i++, e.getKey(), e.getValue(), "In your world", -1, x + 12, ry + (i - 1) * 34, w - 31, ly, lh);
		} else {
			List<Modrinth.Project> l = found;
			rows = l.size();
			for (int i = 0; i < l.size(); i++) row(ui, "r" + i, l.get(i).id(), l.get(i).title(), l.get(i).text(), l.get(i).downloads(), x + 12, ry + i * 34, w - 31, ly, lh);
		}
		ui.endScroll("found", x + 12, ly, w - 24, lh, rows * 34 - 4, 6);
		ui.rule(x + 1, ly + lh, w - 2, Skin.white(0.12f));
		if (!onlyPicked && !state.isEmpty()) ui.center(Skin.body(state), width / 2, ly + lh / 2 - 4, Skin.MUTED);

		int by = y + h - 29;
		String n = picked.isEmpty() ? "No mods picked yet" : picked.size() + (picked.size() == 1 ? " mod picked" : " mods picked");
		if (picked.isEmpty()) ui.small(n, x + 17, by + 6, Skin.MUTED);
		else ui.button("picked", onlyPicked ? "Back to all mods" : n, x + 10, by, 0, 18, Ui.Kind.GHOST, true, () -> {
			onlyPicked = !onlyPicked;
			ui.resetScroll("found");
		});
		String go = pack == null ? "Create world" : WorldPacks.gameVersion().equals(pack.minecraft) ? "Save mods" : "Update for " + WorldPacks.gameVersion();
		int gw = ui.width(Skin.heavy(go)) + 24;
		ui.button("go", go, x + w - 12 - gw, by, gw, 19, Ui.Kind.PRIMARY, job == null && !picked.isEmpty(), this::build);
	}

	private static final Map<String, String> OURS = Map.of("AANobbMI", "sodium", "YL57xq9U", "iris", "P7dR8mSH", "fabric-api");

	private void row(Ui ui, String id, String project, String title, String text, long downloads, int x, int y, int w, int top, int h) {
		if (y > top + h || y + 31 < top) return;
		boolean in = picked.containsKey(project), ours = OURS.containsKey(project) && FabricLoader.getInstance().isModLoaded(OURS.get(project));
		float t = ui.anim("row" + id, ui.hover(x, y, w, 30), 16);
		ui.card("mod" + id, x, y, w, 30);
		if (in) ui.lit(x, y, w, 30, 0.20f, 1f);
		int tw = w - 82;
		ui.heavy(ui.trimHeavy(title, tw - 62), x + 11, y + 5, Skin.TEXT);
		if (downloads >= 0) {
			String d = downloads >= 1_000_000 ? String.format(java.util.Locale.ROOT, "%.1fM", downloads / 1e6) : downloads >= 1000 ? downloads / 1000 + "K" : String.valueOf(downloads);
			ui.right(Skin.small(d + " downloads"), x + w - 70, y + 5, Skin.MUTED);
		}
		ui.small(ui.trimSmall(text.replace('\n', ' '), tw), x + 11, y + 17, Skin.MUTED);
		if (ours && !in) { // Sodium, Iris and Fabric API came with OXYGEN and run in every modded world too
			ui.right(Skin.small("Included"), x + w - 14, y + 11, Skin.MINT);
			return;
		}
		ui.rowButton("add" + id, in ? "Remove" : "Add", x + w - 61, y + 6, 53, 18, t, job == null, () -> {
			if (picked.remove(project) == null) picked.put(project, title);
		});
	}

	@Override
	protected void overlay(Ui ui) {
		String j = job, bad = problem;
		if (j == null && bad == null) return;
		ui.block();
		ui.g.nextStratum();
		int w = Math.min(290, width - 30), h = bad == null ? 68 : 104, x = (width - w) / 2, y = (height - h) / 2;
		ui.dialog(x, y, w, h);
		if (bad != null) {
			ui.text(Skin.title("That didn't work"), x + 16, y + 14, Skin.TEXT);
			ui.wrap(bad, x + 16, y + 31, w - 32, Skin.WARN, 4);
			ui.button("ok", "OK", x + w - 68, y + h - 28, 54, 18, Ui.Kind.PRIMARY, true, () -> problem = null);
			return;
		}
		ui.text(Skin.title("Putting your world together"), x + 16, y + 14, Skin.TEXT);
		ui.small(ui.trimSmall(j, w - 32), x + 16, y + 30, Skin.MUTED);
		ui.bar(x + 16, y + 49, w - 32, 4, all == 0 ? 0 : got / (double) all);
	}

	/** What went wrong, or null. */
	public String trouble() { return problem; }

	@Override
	public boolean shouldCloseOnEsc() { return job == null; }
}
