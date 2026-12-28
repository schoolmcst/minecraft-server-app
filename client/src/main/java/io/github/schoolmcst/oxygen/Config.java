package io.github.schoolmcst.oxygen;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Every OXYGEN setting, as one flat file: config/oxygen.json. Modded worlds share the file of the normal game. */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static JsonObject data = new JsonObject();
	private static boolean dirty;

	private Config() { }

	/** The normal game folder, also while a modded world (which has its own folder) is running. */
	public static Path home() {
		String h = System.getProperty("oxygen.home");
		return h != null ? Path.of(h) : FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
	}

	private static Path file() { return home().resolve("config").resolve("oxygen.json"); }

	public static void load() {
		try {
			if (Files.exists(file())) data = GSON.fromJson(Files.readString(file()), JsonObject.class);
		} catch (Exception e) {
			Oxygen.LOG.warn("Settings could not be read, starting fresh", e);
		}
		if (data == null) data = new JsonObject();
	}

	public static void save() {
		if (!dirty) return;
		dirty = false;
		try {
			Files.createDirectories(file().getParent());
			Path tmp = file().resolveSibling("oxygen.json.tmp");
			Files.writeString(tmp, GSON.toJson(data));
			Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Oxygen.LOG.warn("Settings could not be saved", e);
		}
	}

	private static JsonPrimitive prim(String key) {
		JsonElement e = data.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsJsonPrimitive() : null;
	}

	public static boolean bool(String key, boolean def) {
		JsonPrimitive p = prim(key);
		return p != null && p.isBoolean() ? p.getAsBoolean() : def;
	}

	public static double num(String key, double def) {
		JsonPrimitive p = prim(key);
		return p != null && p.isNumber() ? p.getAsDouble() : def;
	}

	public static int integer(String key, int def) { return (int) Math.round(num(key, def)); }

	public static String str(String key, String def) {
		JsonPrimitive p = prim(key);
		return p != null && p.isString() ? p.getAsString() : def;
	}

	public static void set(String key, Object value) {
		if (value == null) data.remove(key);
		else if (value instanceof Boolean b) data.addProperty(key, b);
		else if (value instanceof Number n) data.addProperty(key, n);
		else data.addProperty(key, value.toString());
		dirty = true;
	}
}
