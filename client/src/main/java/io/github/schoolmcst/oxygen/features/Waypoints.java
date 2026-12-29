package io.github.schoolmcst.oxygen.features;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.ui.Skin;
import io.github.schoolmcst.oxygen.ui.Ui;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Places you marked, shown as a small label in the direction they are. Kept separately for every world and server. */
public final class Waypoints {
	private Waypoints() { }

	public static final class Point {
		public String name;
		public String dimension;
		public int x, y, z;
		public int color;
		public boolean death;
		public boolean hidden;
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Map<String, List<Point>> all;
	private static boolean wasDead;

	private static Path file() { return Config.home().resolve("config").resolve("oxygen-waypoints.json"); }

	private static Map<String, List<Point>> all() {
		if (all == null) {
			try {
				if (Files.exists(file())) all = GSON.fromJson(Files.readString(file()), new TypeToken<TreeMap<String, List<Point>>>() { }.getType());
			} catch (Exception e) {
				Oxygen.LOG.warn("Waypoints could not be read", e);
			}
			if (all == null) all = new TreeMap<>();
		}
		return all;
	}

	private static void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(all()));
		} catch (Exception e) {
			Oxygen.LOG.warn("Waypoints could not be saved", e);
		}
	}

	private static String place(Minecraft mc) {
		if (mc.getSingleplayerServer() != null) return "world:" + mc.getSingleplayerServer().getWorldData().getLevelName();
		return mc.getCurrentServer() != null ? "server:" + mc.getCurrentServer().ip : "other";
	}

	public static List<Point> here(Minecraft mc) {
		return mc.level == null ? List.of() : all().computeIfAbsent(place(mc), k -> new ArrayList<>());
	}

	public static void remove(Minecraft mc, Point p) {
		here(mc).remove(p);
		save();
	}

	public static void toggle(Point p) {
		p.hidden = !p.hidden;
		save();
	}

	private static Point add(Minecraft mc, String name, int color, boolean death) {
		Point p = new Point();
		p.name = name;
		p.x = mc.player.blockPosition().getX();
		p.y = mc.player.blockPosition().getY();
		p.z = mc.player.blockPosition().getZ();
		p.dimension = mc.level.dimension().identifier().toString();
		p.color = color;
		p.death = death;
		here(mc).add(p);
		save();
		return p;
	}

	/** The key for a new waypoint. */
	public static void addHere(Minecraft mc) {
		if (!Features.WAYPOINTS.on()) return;
		long n = here(mc).stream().filter(p -> !p.death).count() + 1;
		Point p = add(mc, "Place " + n, (int) (n % Skin.ACCENTS.length), false);
		mc.gui.hud.setOverlayMessage(Component.literal(p.name + " saved at " + p.x + " " + p.y + " " + p.z), false);
	}

	static void tick(Minecraft mc) {
		boolean dead = mc.player != null && mc.player.isDeadOrDying();
		if (dead && !wasDead && Config.bool("f.waypoints.death", true)) {
			here(mc).removeIf(p -> p.death);
			add(mc, "You died here", 0, true);
		}
		wasDead = dead;
	}

	static void draw(Ui ui, Minecraft mc, int w, int h) {
		if (!Features.WAYPOINTS.on()) return;
		Camera cam = mc.gameRenderer.mainCamera();
		Vec3 eye = cam.position();
		String dim = mc.level.dimension().identifier().toString();
		List<int[]> taken = new ArrayList<>(); // labels that would lie on top of each other go below each other
		for (Point p : here(mc)) {
			if (p.hidden || !dim.equals(p.dimension)) continue;
			Vec3 at = new Vec3(p.x + 0.5, p.y + 1.2, p.z + 0.5);
			double dx = at.x - eye.x, dy = at.y - eye.y, dz = at.z - eye.z, dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
			var f = cam.forwardVector();
			if (dx * f.x() + dy * f.y() + dz * f.z() <= 0.05) continue; // behind you
			Vec3 s = mc.gameRenderer.projectPointToScreen(at);
			int x = (int) Math.round((s.x * 0.5 + 0.5) * w), y = (int) Math.round((0.5 - s.y * 0.5) * h);
			if (x < -40 || x > w + 40 || y < -20 || y > h + 20) continue;
			int color = Skin.ACCENTS[Math.floorMod(p.color, Skin.ACCENTS.length)];
			boolean near = Math.abs(x - w / 2) < 26 && Math.abs(y - h / 2) < 26;
			ui.slab(x - 5, y - 5, 10, 10, 5, 0xB00A0D1C);
			ui.slab(x - 3, y - 3, 6, 6, 3, color);
			String far = dist < 1000 ? Math.round(dist) + " m" : String.format("%.1f km", dist / 1000);
			Component c = Skin.hud(near || p.death ? p.name + "  " + far : far);
			int tw = ui.width(c);
			for (int[] l : taken) if (Math.abs(l[0] - x) < (l[2] + tw) / 2 + 12 && Math.abs(l[1] - y) < 16) y = l[1] + 16;
			taken.add(new int[]{x, y, tw});
			ui.slab(x - tw / 2f - 6, y + 8, tw + 12, 14, 4, 0x9C0A0D1C);
			ui.text(c, x - tw / 2, y + 11, near || p.death ? Skin.TEXT : 0xC0F3F8FB);
		}
	}
}
