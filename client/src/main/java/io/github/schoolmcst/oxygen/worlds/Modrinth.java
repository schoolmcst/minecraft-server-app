package io.github.schoolmcst.oxygen.worlds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.schoolmcst.oxygen.Oxygen;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.function.LongConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Looks up and downloads mods and shader packs from modrinth.com. Every file is checked against the site's own checksum. */
public final class Modrinth {
	private Modrinth() { }

	private static final String API = System.getProperty("oxygen.modrinth", "https://api.modrinth.com/v2");
	private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build();

	public record Project(String id, String slug, String title, String text, String author, long downloads) { }

	public record File(String project, String version, String versionName, String name, String url, String sha512, long size, List<String> needs) { }

	private static HttpRequest.Builder ask(String url) {
		return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60))
				.header("User-Agent", "schoolmcst/oxygen-client/" + Oxygen.version() + " (github.com/schoolmcst/minecraft-server-app)");
	}

	private static JsonElement json(String path) throws IOException, InterruptedException {
		HttpResponse<String> r = HTTP.send(ask(API + path).build(), HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() != 200) throw new IOException("Modrinth answered " + r.statusCode());
		return JsonParser.parseString(r.body());
	}

	private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

	/** kind: "mod" or "shader". */
	public static List<Project> search(String kind, String text, String category, String minecraft, int limit) throws IOException, InterruptedException {
		StringBuilder f = new StringBuilder("[[\"project_type:").append(kind).append("\"],[\"versions:").append(minecraft).append("\"]");
		if (kind.equals("mod")) f.append(",[\"categories:fabric\"]");
		if (category != null) f.append(",[\"categories:").append(category).append("\"]");
		f.append("]");
		JsonObject o = json("/search?limit=" + limit + "&index=" + (text.isBlank() ? "downloads" : "relevance") + "&query=" + enc(text) + "&facets=" + enc(f.toString())).getAsJsonObject();
		List<Project> out = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("hits")) {
			JsonObject h = e.getAsJsonObject();
			out.add(new Project(str(h, "project_id"), str(h, "slug"), str(h, "title"), str(h, "description"), str(h, "author"), h.get("downloads").getAsLong()));
		}
		return out;
	}

	public static String title(String project) throws IOException, InterruptedException { return str(json("/project/" + enc(project)).getAsJsonObject(), "title"); }

	/** The newest finished version for this Minecraft version, or a test version if there is nothing else. Null when there is none. */
	public static File newest(String project, String minecraft, String loader) throws IOException, InterruptedException { return fitting(project, minecraft, loader, ""); }

	private static final Pattern LINE = Pattern.compile("\\d+\\.\\d+");

	/** The first two numbers of a version: "fabric-2.6.28+26.4.1" is a 2.6. */
	private static String line(String version) {
		Matcher m = LINE.matcher(version);
		return m.find() ? m.group() : "";
	}

	/** The same, but rather one that goes with another version, when there is one: for "2.6.25" the newest 2.6. */
	public static File fitting(String project, String minecraft, String loader, String with) throws IOException, InterruptedException {
		JsonArray a = json("/project/" + enc(project) + "/version?game_versions=" + enc("[\"" + minecraft + "\"]") + (loader == null ? "" : "&loaders=" + enc("[\"" + loader + "\"]"))).getAsJsonArray();
		JsonObject best = null;
		int most = -1;
		for (JsonElement e : a) { // newest first
			JsonObject v = e.getAsJsonObject();
			int good = (!line(with).isEmpty() && line(with).equals(line(str(v, "version_number"))) ? 2 : 0) + ("release".equals(str(v, "version_type")) ? 1 : 0);
			if (good <= most) continue;
			best = v;
			most = good;
		}
		if (best == null) return null;
		JsonObject file = null;
		for (JsonElement e : best.getAsJsonArray("files")) {
			JsonObject x = e.getAsJsonObject();
			if (file == null || (x.has("primary") && x.get("primary").getAsBoolean())) file = x;
		}
		if (file == null) return null;
		List<String> needs = new ArrayList<>();
		for (JsonElement e : best.getAsJsonArray("dependencies")) {
			JsonObject d = e.getAsJsonObject();
			if ("required".equals(str(d, "dependency_type")) && d.has("project_id") && !d.get("project_id").isJsonNull()) needs.add(str(d, "project_id"));
		}
		return new File(project, str(best, "id"), str(best, "version_number"), str(file, "filename"), str(file, "url"),
				str(file.getAsJsonObject("hashes"), "sha512"), file.get("size").getAsLong(), needs);
	}

	private static String str(JsonObject o, String k) { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : ""; }

	/** Downloads next to the final place, checks it, then moves it there. */
	public static Path download(File f, Path folder, LongConsumer progress) throws IOException, InterruptedException {
		String name = Path.of(f.name.replace('\\', '/')).getFileName().toString();
		Path to = folder.resolve(name);
		Files.createDirectories(folder);
		if (Files.exists(to) && hash(to).equalsIgnoreCase(f.sha512)) return to;
		if (!f.url.startsWith("https://") && System.getProperty("oxygen.modrinth") == null) throw new IOException("Not a safe address: " + f.url);
		Path tmp = Files.createTempFile(folder, "download", ".tmp");
		try {
			HttpResponse<InputStream> r = HTTP.send(ask(f.url).timeout(Duration.ofMinutes(5)).build(), HttpResponse.BodyHandlers.ofInputStream());
			if (r.statusCode() != 200) throw new IOException(name + ": the download answered " + r.statusCode());
			try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(tmp)) {
				byte[] b = new byte[1 << 16];
				for (int n; (n = in.read(b)) > 0; ) {
					out.write(b, 0, n);
					progress.accept(n);
				}
			}
			if (!hash(tmp).equalsIgnoreCase(f.sha512)) throw new IOException(name + " did not match its checksum");
			Files.move(tmp, to, StandardCopyOption.REPLACE_EXISTING);
			return to;
		} finally {
			Files.deleteIfExists(tmp);
		}
	}

	private static String hash(Path p) throws IOException {
		try (InputStream in = Files.newInputStream(p)) {
			MessageDigest d = MessageDigest.getInstance("SHA-512");
			byte[] b = new byte[1 << 16];
			for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n);
			return HexFormat.of().formatHex(d.digest());
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IOException(e);
		}
	}
}
