package io.github.schoolmcst.oxygen.worlds;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Modded worlds. Mods can only be loaded while the game starts, so each modded world is a folder of its own
 * (oxygen-worlds/name: its mods, its world, its settings) and the game restarts into it. The normal game never sees
 * those worlds, so they can't be opened without their mods by accident.
 */
public final class WorldPacks {
	private WorldPacks() { }

	public static final class Mod {
		public String project, title, version, file;
	}

	public static final class Pack {
		public String id, name, minecraft;
		public long created, played;
		public List<Mod> mods = new ArrayList<>();
		transient Path folder;

		public Path folder() { return folder; }
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Pack current;
	private static boolean looked;
	private static int waiting = 10;

	public static String gameVersion() { return SharedConstants.getCurrentVersion().name(); }

	static Path root() { return Config.home().resolve("oxygen-worlds"); }

	private static Pack read(Path folder) {
		try {
			Pack p = GSON.fromJson(Files.readString(folder.resolve("pack.json")), Pack.class);
			if (p == null || p.name == null) return null;
			p.id = folder.getFileName().toString();
			p.folder = folder;
			if (p.mods == null) p.mods = new ArrayList<>();
			return p;
		} catch (Exception e) {
			Oxygen.LOG.warn("Modded world {} could not be read", folder, e);
			return null;
		}
	}

	public static List<Pack> list() {
		List<Pack> out = new ArrayList<>();
		if (!Files.isDirectory(root())) return out;
		try (Stream<Path> s = Files.list(root())) {
			s.filter(f -> Files.exists(f.resolve("pack.json"))).map(WorldPacks::read).filter(java.util.Objects::nonNull).forEach(out::add);
		} catch (IOException e) {
			Oxygen.LOG.warn("Modded worlds could not be listed", e);
		}
		out.sort(Comparator.comparingLong((Pack p) -> Math.max(p.played, p.created)).reversed());
		return out;
	}

	static void save(Pack p) throws IOException {
		Files.createDirectories(p.folder);
		Files.writeString(p.folder.resolve("pack.json"), GSON.toJson(p));
	}

	static Pack fresh(String name) {
		String id = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
		if (id.isEmpty()) id = "world";
		if (id.length() > 40) id = id.substring(0, 40);
		Path f = root().resolve(id);
		for (int i = 2; Files.exists(f); i++) f = root().resolve(id + "-" + i);
		Pack p = new Pack();
		p.id = f.getFileName().toString();
		p.folder = f;
		p.name = name;
		p.minecraft = gameVersion();
		p.created = System.currentTimeMillis();
		return p;
	}

	/** Moves the folder aside instead of wiping it: a world is not something to lose to one wrong click. */
	static void remove(Pack p) throws IOException {
		Path bin = root().resolve(".removed");
		Files.createDirectories(bin);
		Files.move(p.folder, bin.resolve(p.id + "-" + System.currentTimeMillis()));
	}

	/** The modded world this game is running, or null in the normal game. */
	public static Pack current() {
		if (!looked) {
			looked = true;
			String id = System.getProperty("oxygen.pack");
			if (id != null) current = read(root().resolve(id));
		}
		return current;
	}

	/** Right after a restart into a modded world, go straight on to the world. */
	public static void tick(Minecraft mc) {
		if (waiting < 0 || current() == null) return;
		if (!(mc.gui.screen() instanceof TitleScreen) || mc.gui.overlay() != null) return;
		if (--waiting == 0) {
			waiting = -1;
			if (!Boolean.getBoolean("oxygen.stay")) enter(mc.gui.screen());
		}
	}

	/** Opens this pack's world, or the screen to make it when it doesn't exist yet. */
	public static void enter(Screen from) {
		Minecraft mc = Minecraft.getInstance();
		waiting = -1;
		Pack p = current();
		if (p != null) {
			p.played = System.currentTimeMillis();
			try {
				save(p);
			} catch (IOException e) {
				Oxygen.LOG.warn("Could not save {}", p.id, e);
			}
		}
		try {
			LevelStorageSource src = mc.getLevelSource();
			src.loadLevelSummaries(src.findLevelCandidates()).thenAccept(all -> mc.execute(() -> {
				LevelSummary best = all.stream().filter(l -> !l.isDisabled()).max(Comparator.comparingLong(LevelSummary::getLastPlayed)).orElse(null);
				if (best != null) mc.createWorldOpenFlows().openWorld(best.getLevelId(), () -> mc.gui.setScreen(from));
				else create(mc, from, p);
			}));
		} catch (Exception e) {
			create(mc, from, p);
		}
	}

	private static void create(Minecraft mc, Screen from, Pack p) {
		CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(from));
		if (p != null && mc.gui.screen() instanceof CreateWorldScreen c) {
			// The box belongs to the game's own screen; writing in it also tells the screen the name.
			for (var e : c.children()) {
				if (e instanceof EditBox box) {
					box.setValue(p.name);
					break;
				}
			}
			c.getUiState().setName(p.name);
		}
	}

	public static void leave(Screen from) {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new RestartScreen(from, null));
	}
}
