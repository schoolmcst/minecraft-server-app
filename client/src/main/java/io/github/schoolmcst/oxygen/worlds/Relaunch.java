package io.github.schoolmcst.oxygen.worlds;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Starts the same game again with another folder or set of mods, the way the Minecraft Launcher started this one. */
public final class Relaunch {
	private Relaunch() { }

	private static final String KNOT = "net.fabricmc.loader.impl.launch.knot.KnotClient";
	private static final Set<String> OURS = Set.of("--gameDir", "--resourcePackDir", "--quickPlayPath", "--quickPlaySingleplayer", "--quickPlayMultiplayer", "--quickPlayRealms");

	/** The folder that the Minecraft Launcher gives a game for its system files goes away with that game, so the next one gets a folder that stays. */
	private static final Map<String, String> SYSTEM_FILES = Map.of("-Djava.library.path=", "java", "-Djna.tmpdir=", "jna",
			"-Dorg.lwjgl.system.SharedLibraryExtractPath=", "lwjgl", "-Dio.netty.native.workdir=", "netty");

	private static String staying(String arg, Path home) throws IOException {
		for (Map.Entry<String, String> e : SYSTEM_FILES.entrySet()) {
			if (arg.startsWith(e.getKey())) return e.getKey() + Files.createDirectories(home.resolve("oxygen-worlds").resolve(".system").resolve(e.getValue()));
		}
		return arg;
	}

	/** The full command. {@code pack} is null for the normal game, {@code server} where it goes right away, or null. */
	static List<String> command(WorldPacks.Pack pack, String server) throws IOException {
		Path home = Config.home();
		boolean win = System.getProperty("os.name", "").toLowerCase().contains("win");
		String java = ProcessHandle.current().info().command().filter(c -> Files.exists(Path.of(c)))
				.orElse(Path.of(System.getProperty("java.home"), "bin", win ? "javaw.exe" : "java").toString());

		List<String> jvm = new ArrayList<>();
		for (String a : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
			if (a.startsWith("-Doxygen.home=") || a.startsWith("-Doxygen.pack=") || a.startsWith("-Dfabric.addMods=")) continue;
			jvm.add(staying(a, home));
		}
		if (pack != null) {
			jvm.add("-Doxygen.home=" + home);
			jvm.add("-Doxygen.pack=" + pack.id);
			// Started from the OXYGEN launcher, OXYGEN's own mods have a folder of their own (fabric.modsFolder, passed on above),
			// so the world's mods are the extra ones. Otherwise the world's folder comes first and ours are the extra ones.
			boolean own = System.getProperty("fabric.modsFolder") != null;
			jvm.add("-Dfabric.addMods=" + (own ? pack.folder().resolve("mods") : home.resolve("mods")));
		}
		jvm.add("-cp");
		jvm.add(System.getProperty("java.class.path"));

		// Windows limits how long a command may be, so these go into a file. The sign-in stays out of it.
		Path file = home.resolve("oxygen-worlds").resolve(".start.txt");
		Files.createDirectories(file.getParent());
		StringBuilder b = new StringBuilder();
		for (String a : jvm) b.append('"').append(a.replace("\\", "\\\\").replace("\"", "\\\"")).append("\"\n");
		// java reads this file in the computer's own text encoding, which on Windows isn't UTF-8 (a user folder like "Zoé")
		Files.writeString(file, b, Charset.forName(System.getProperty("sun.jnu.encoding", System.getProperty("native.encoding", "UTF-8"))));

		List<String> cmd = new ArrayList<>(List.of(java, "@" + file, main()));
		String[] args = FabricLoader.getInstance().getLaunchArguments(false);
		for (int i = 0; i < args.length; i++) {
			if (OURS.contains(args[i])) {
				i++;
				continue;
			}
			cmd.add(args[i]);
		}
		cmd.add("--gameDir");
		cmd.add((pack == null ? home : pack.folder()).toString());
		if (pack != null) {
			cmd.add("--resourcePackDir");
			cmd.add(home.resolve("resourcepacks").toString());
		}
		if (server != null) {
			cmd.add("--quickPlayMultiplayer");
			cmd.add(server);
		}
		return cmd;
	}

	private static String main() {
		String c = System.getProperty("sun.java.command", "");
		int sp = c.indexOf(' ');
		String first = sp < 0 ? c : c.substring(0, sp);
		return first.startsWith("net.fabricmc.") ? first : KNOT;
	}

	/** Starts it, and closes this game as soon as the new one stands on its own feet. Not on the game's thread. */
	public static void andClose(Minecraft mc, WorldPacks.Pack pack, String server) throws IOException, InterruptedException {
		Process p = start(pack, server);
		if (p == null) return; // picture test
		for (int i = 0; i < 25; i++) {
			Thread.sleep(100);
			if (!p.isAlive()) throw new IOException("The new game closed right away (code " + p.exitValue() + ")");
		}
		mc.execute(mc::stop);
	}

	private static Process start(WorldPacks.Pack pack, String server) throws IOException {
		if (pack != null) copySettings(pack);
		Config.save();
		List<String> cmd = command(pack, server);
		String dry = System.getProperty("oxygen.dryrun");
		if (dry != null) {
			Files.write(Path.of(dry), cmd);
			return null;
		}
		Oxygen.LOG.info("Restarting into {}", pack == null ? "the normal game" : pack.name);
		return new ProcessBuilder(cmd).directory(Path.of(System.getProperty("user.dir")).toFile())
				.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
	}

	/** A new modded world starts with your own controls, video settings and servers. */
	private static void copySettings(WorldPacks.Pack pack) throws IOException {
		Files.createDirectories(pack.folder());
		for (String n : List.of("options.txt", "servers.dat")) {
			Path from = Config.home().resolve(n), to = pack.folder().resolve(n);
			if (Files.exists(from) && !Files.exists(to)) Files.copy(from, to);
		}
	}
}
