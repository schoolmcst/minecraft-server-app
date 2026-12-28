package io.github.schoolmcst.oxygen.worlds;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.OxScreen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Get shader packs from Modrinth and pick one. The drawing itself is done by Iris, which the launcher sets up. */
public final class ShaderScreen extends OxScreen {
	private volatile List<Modrinth.Project> found = List.of();
	private volatile String state = "Loading…";
	private final Map<String, String> jobs = new ConcurrentHashMap<>();
	private boolean asked;

	private ShaderScreen(Screen back) { super("Shaders", back); }

	public static void open(Screen back) { Minecraft.getInstance().gui.setScreen(new ShaderScreen(back)); }

	private static boolean iris() { return FabricLoader.getInstance().isModLoaded("iris"); }

	private static Path folder() { return FabricLoader.getInstance().getGameDir().resolve("shaderpacks"); }

	@Override
	protected void init() {
		if (asked) return;
		asked = true;
		run(() -> {
			try {
				found = Modrinth.search("shader", "", null, WorldPacks.gameVersion(), 25);
				state = found.isEmpty() ? "No shader packs for this version yet." : "";
			} catch (Exception e) {
				state = "Modrinth can't be reached right now. Check your internet.";
			}
		});
	}

	private static void run(Runnable r) {
		Thread t = new Thread(r, "OXYGEN shaders");
		t.setDaemon(true);
		t.start();
	}

	private void get(Modrinth.Project p) {
		jobs.put(p.id(), "…");
		run(() -> {
			try {
				Modrinth.File f = Modrinth.newest(p.id(), WorldPacks.gameVersion(), "iris");
				if (f == null) throw new java.io.IOException("not out for this version");
				Files.createDirectories(folder());
				Modrinth.download(f, folder(), n -> { });
				jobs.put(p.id(), "Got it");
			} catch (Exception e) {
				Oxygen.LOG.warn("Shader pack {} failed", p.title(), e);
				jobs.put(p.id(), "Failed");
			}
		});
	}

	/** Iris is optional, so its own screen is reached without linking to it. */
	private void choose() {
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object it = api.getMethod("getInstance").invoke(null);
			Object screen = api.getMethod("openMainIrisScreenObj", Object.class).invoke(it, this);
			if (screen instanceof Screen s) minecraft.gui.setScreen(s);
		} catch (ReflectiveOperationException e) {
			Oxygen.LOG.warn("Iris screen could not be opened", e);
		}
	}

	@Override
	protected void paint(Ui ui) {
		int w = Math.min(420, width - 24), x = (width - w) / 2, y = Math.max(10, height / 2 - 130), h = height - y * 2;
		ui.panel(x, y, w, h, Skin.GLASS, Skin.LINE);
		header(ui, "Shaders", iris() ? "Get a pack, then choose it" : "Needs Iris: the OXYGEN launcher sets it up", x + 10, y + 10);
		ui.button("pick", "Choose a pack", x + w - 106, y + 10, 96, 18, Ui.Kind.PRIMARY, iris(), this::choose);
		int ly = y + 38, lh = h - 48, off = ui.startScroll("sh", x + 10, ly, w - 20, lh), ry = ly - off;
		List<Modrinth.Project> l = found;
		for (int i = 0; i < l.size(); i++) {
			Modrinth.Project p = l.get(i);
			boolean hot = ui.hover(x + 10, ry, w - 26, 29);
			ui.panel(x + 10, ry, w - 26, 29, hot ? Skin.GLASS_UP : Skin.WELL, Skin.LINE);
			ui.heavy(ui.trim(p.title(), w - 110), x + 19, ry + 6, Skin.TEXT);
			ui.text(ui.trim(p.text().replace('\n', ' '), w - 104), x + 19, ry + 17, Skin.MUTED);
			String j = jobs.get(p.id());
			ui.button("g" + i, j == null ? "Get" : j, x + w - 74, ry + 6, 50, 17, j == null ? Ui.Kind.PRIMARY : Ui.Kind.GLASS, j == null || j.equals("Failed"), () -> get(p));
			ry += 32;
		}
		ui.endScroll("sh", x + 10, ly, w - 20, lh, l.size() * 32);
		if (!state.isEmpty()) ui.center(Skin.body(state), width / 2, y + h / 2, Skin.MUTED);
	}
}
