package io.github.schoolmcst.oxygen.servers;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.schoolmcst.oxygen.Oxygen;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Finds the servers made with the Minecraft Server app on this PC. */
public final class LocalServers {
	private LocalServers() { }

	public record Local(String name, Path folder, int port, boolean current) {
		public String address() { return port == 25565 ? "localhost" : "localhost:" + port; }
	}

	static Path app() {
		String test = System.getProperty("oxygen.serverapp");
		if (test != null) return Path.of(test);
		String la = System.getenv("LOCALAPPDATA");
		return la == null ? null : Path.of(la, "Programs", "Minecraft Server");
	}

	public static boolean appInstalled() {
		Path a = app();
		return a != null && Files.exists(a.resolve("launcher.jar"));
	}

	private static Properties props(Path f) {
		Properties p = new Properties();
		if (Files.exists(f)) {
			try (Reader r = Files.newBufferedReader(f)) {
				p.load(r);
			} catch (IOException | IllegalArgumentException e) {
				Oxygen.LOG.debug("Could not read {}", f, e);
			}
		}
		return p;
	}

	public static List<Local> list() {
		List<Local> out = new ArrayList<>();
		Path a = app();
		if (a == null || !Files.exists(a.resolve("servers.json"))) return out;
		String current = props(a.resolve("app-settings.properties")).getProperty("app.current", "");
		try {
			JsonObject o = JsonParser.parseString(Files.readString(a.resolve("servers.json"))).getAsJsonObject();
			for (JsonElement e : o.getAsJsonArray("servers")) {
				JsonObject s = e.getAsJsonObject();
				if (!s.has("path")) continue;
				Path folder = Path.of(s.get("path").getAsString());
				if (!Files.isDirectory(folder)) continue;
				String name = s.has("name") ? s.get("name").getAsString() : folder.getFileName().toString();
				int port = 25565;
				try {
					port = Integer.parseInt(props(folder.resolve("server.properties")).getProperty("server-port", "25565").trim());
				} catch (NumberFormatException ignored) { }
				out.add(new Local(name, folder, port, folder.toString().equalsIgnoreCase(current)));
			}
		} catch (Exception e) {
			Oxygen.LOG.warn("The server app's list could not be read", e);
		}
		// The app runs one server at a time: the one it has open comes first.
		out.sort((x, y) -> Boolean.compare(y.current, x.current));
		return out;
	}

	/** Opens the server app, where a server is started and stopped. */
	public static boolean openApp() {
		Path a = app();
		if (!appInstalled()) return false;
		String home = System.getProperty("java.home");
		boolean win = System.getProperty("os.name", "").toLowerCase().contains("win");
		Path java = Path.of(home, "bin", win ? "javaw.exe" : "java");
		try {
			new ProcessBuilder(java.toString(), "-jar", a.resolve("launcher.jar").toString()).directory(a.toFile())
					.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
			return true;
		} catch (IOException e) {
			Oxygen.LOG.warn("The server app did not open", e);
			return false;
		}
	}
}
