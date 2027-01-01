package io.github.schoolmcst.oxygen.cosmetics;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Your skins: picture files in the folder oxygen/skins. Wearing one changes the skin of the account that is playing, on Minecraft's own
 * server, so everybody sees it. Your sign-in is sent to that server and to nobody else.
 */
public final class Skins {
	private Skins() { }

	/** The automatic tests have a stand-in for Minecraft's servers on the same computer. */
	private static String test() {
		String s = System.getProperty("oxygen.skins", "");
		return s.startsWith("http://localhost:") ? s : null;
	}

	private static final Pattern PLAYER = Pattern.compile("\\w{2,16}");
	private static final int MOST = 100_000;
	private static final HttpClient WEB = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();

	/** One of them, read and ready to be shown. */
	public static final class Skin {
		public final Path file;
		public final String name;
		public final Identifier picture;
		private final long changed;
		private final boolean thin;

		private Skin(Path file, long changed, Identifier picture, boolean thin) {
			this.file = file;
			this.name = file.getFileName().toString().replaceFirst("(?i)\\.png$", "");
			this.changed = changed;
			this.picture = picture;
			this.thin = thin;
		}

		/** Whether it is made for the thin arms. The picture tells, and you can say otherwise. */
		public boolean slim() { return Config.bool("skin.slim." + name, thin); }

		public void slim(boolean yes) { Config.set("skin.slim." + name, yes == thin ? null : yes); }
	}

	public static List<Skin> all = List.of();
	public static boolean busy;
	private static boolean looking, started;
	private static long looked, saidAt;
	private static String said;
	private static Skin worn;
	private static Look shown;
	private static PlayerSkin from, made;
	private static boolean madeSlim;

	public static Path folder() { return Config.home().resolve("oxygen").resolve("skins"); }

	private static void say(String s) {
		said = s;
		saidAt = Util.getMillis();
	}

	/** What there is to say about the last thing you did, for a while. */
	public static String said() { return said != null && Util.getMillis() - saidAt < 9000 ? said : null; }

	public static Skin worn() { return worn; }

	/** For the tests: as if this one had been put on, without telling anybody. */
	public static void pretend(Skin s) { worn = s; }

	// ---------------------------------------------------------------- the folder

	private record Read(Path file, long changed, byte[] png, boolean thin) { }

	/** Looks into the folder again, not more than once a second. */
	public static void look() {
		long now = Util.getMillis();
		if (looking || started && now - looked < 1000) return;
		boolean first = !started;
		started = true;
		looking = true;
		looked = now;
		List<Skin> had = all;
		Util.ioPool().execute(() -> {
			List<Object> found = new ArrayList<>(); // known ones as they are, new ones as Read
			try {
				Files.createDirectories(folder());
				if (first) start();
				List<Path> files;
				try (Stream<Path> s = Files.list(folder())) {
					files = s.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")).sorted(Comparator.comparingLong(Skins::changed).reversed()).toList();
				}
				for (Path f : files) {
					long when = changed(f);
					Skin old = had.stream().filter(s -> s.file.equals(f) && s.changed == when).findFirst().orElse(null);
					if (old != null) found.add(old);
					else {
						Read r = read(f, when);
						if (r != null) found.add(r);
					}
				}
			} catch (IOException e) {
				Oxygen.LOG.warn("The skins can't be listed", e);
			}
			Minecraft.getInstance().execute(() -> {
				all = found.stream().map(x -> x instanceof Skin s ? s : show((Read) x)).toList();
				looking = false;
			});
		});
	}

	private static long changed(Path f) {
		try {
			return Files.getLastModifiedTime(f).toMillis();
		} catch (IOException e) {
			return 0;
		}
	}

	private static Read read(Path f, long when) {
		try {
			if (Files.size(f) > MOST) return null;
			byte[] png = Files.readAllBytes(f);
			try (NativeImage i = NativeImage.read(png)) {
				return fits(i) ? new Read(f, when, png, i.getHeight() == 64 && i.getPixel(54, 20) >>> 24 < 128 && i.getPixel(55, 31) >>> 24 < 128) : null;
			}
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	private static boolean fits(NativeImage i) { return i.getWidth() == 64 && (i.getHeight() == 64 || i.getHeight() == 32); }

	private static Skin show(Read r) {
		Identifier id = Oxygen.id("skin/" + Integer.toHexString(Arrays.hashCode(r.png)));
		Minecraft.getInstance().getTextureManager().registerProvider(id, new Picture(r.png));
		return new Skin(r.file, r.changed, id, r.thin);
	}

	/** What is in there at first: the skin that you have now, so that you can always go back to it, and four that come with OXYGEN (tools/skins.py). */
	private static void start() throws IOException {
		boolean before = Config.bool("skins.given", false); // came along with an older version, which had three
		if (before && Config.bool("skins.given.skater", false)) return;
		long now = System.currentTimeMillis();
		int n = 0;
		if (!before) for (String s : List.of("you.png", "you-slim.png")) {
			Path f = folder().resolveSibling(s), to = folder().resolve("My first skin.png");
			if (!Files.exists(f) || Files.exists(to)) continue;
			Files.copy(f, to);
			Files.setLastModifiedTime(to, FileTime.fromMillis(now));
		}
		for (String s : before ? List.of("Skater") : List.of("Skater", "Explorer", "Diver", "Stargazer")) {
			Path to = folder().resolve(s + ".png");
			if (Files.exists(to)) continue;
			try (InputStream in = Skins.class.getResourceAsStream("/assets/oxygen/skins/" + s.toLowerCase(Locale.ROOT) + ".png")) {
				if (in == null) continue;
				Files.copy(in, to);
			}
			Files.setLastModifiedTime(to, FileTime.fromMillis(now - 1000L * ++n)); // the newest ones come first
		}
		Config.set("skins.given", true);
		Config.set("skins.given.skater", true);
	}

	private static Path free(String name) {
		Path to = folder().resolve(name + ".png");
		for (int i = 2; Files.exists(to); i++) to = folder().resolve(name + " " + i + ".png");
		return to;
	}

	/** Files that were dropped onto the window. */
	public static void add(List<Path> files) {
		Util.ioPool().execute(() -> {
			int n = 0;
			for (Path f : files) {
				if (read(f, 0) == null) continue;
				try {
					Files.createDirectories(folder());
					Files.copy(f, free(f.getFileName().toString().replaceFirst("(?i)\\.png$", "")));
					n++;
				} catch (IOException e) {
					Oxygen.LOG.warn("Could not take over {}", f, e);
				}
			}
			int got = n;
			Minecraft.getInstance().execute(() -> {
				say(got == 0 ? "That isn't a skin. They are pictures of 64 by 64." : got == 1 ? "Got it." : "Got " + got + " skins.");
				looked = 0;
			});
		});
	}

	public static void remove(Skin s) {
		if (worn == s) worn = null;
		all = all.stream().filter(x -> x != s).toList();
		Util.ioPool().execute(() -> {
			try {
				Files.deleteIfExists(s.file);
			} catch (IOException e) {
				Oxygen.LOG.warn("Could not remove {}", s.file, e);
			}
		});
	}

	// ---------------------------------------------------------------- Minecraft's servers

	private static URI at(String host, String path) { return URI.create((test() == null ? "https://" + host : test()) + path); }

	private static <T> HttpResponse<T> ask(HttpRequest.Builder r, HttpResponse.BodyHandler<T> as) throws IOException {
		try {
			return WEB.send(r.timeout(Duration.ofSeconds(20)).build(), as);
		} catch (InterruptedException e) {
			throw new IOException(e);
		}
	}

	/** What the skin of your account says you wear, for others with OXYGEN. */
	public static Look shown() { return shown != null ? shown : Look.of(Person.real(Minecraft.getInstance())); }

	/** Writes your look into the skin that you wear now, or takes it out again, and wears that. Nobody without OXYGEN sees any difference. */
	public static void share(Look look) {
		if (busy) return;
		Minecraft mc = Minecraft.getInstance();
		String token = mc.getUser().getAccessToken();
		if (test() == null && token.length() < 100) {
			say("You're offline, so nobody would see it.");
			return;
		}
		PlayerSkin real = Person.real(mc);
		Skin now = worn;
		busy = true;
		Util.ioPool().execute(() -> {
			String bad;
			try {
				byte[] png = coded(now != null ? Files.readAllBytes(now.file) : picture(mc, real), look);
				bad = png == null ? "This skin has no free corner for it. Try another one." : send(png, now != null ? now.slim() : real.model() == PlayerModelType.SLIM, token);
			} catch (IOException e) {
				Oxygen.LOG.warn("The look could not be sent: {}", e.toString());
				bad = "Minecraft's skin server can't be reached.";
			}
			String why = bad;
			mc.execute(() -> {
				busy = false;
				if (why == null) {
					shown = look;
					Config.set("look.share", !look.equals(Look.NONE));
				}
				say(why != null ? why : look.equals(Look.NONE) ? "Hidden. Friends see your plain skin when you join again." : "Friends see it when you join again.");
			});
		});
	}

	/** The picture of a skin as a file. */
	private static byte[] picture(Minecraft mc, PlayerSkin s) throws IOException {
		if (s.body() instanceof ClientAsset.DownloadedTexture t) {
			Path f = Person.file(t.texturePath().getPath());
			if (f != null) return Files.readAllBytes(f);
			HttpResponse<byte[]> r = ask(HttpRequest.newBuilder(URI.create(t.url().replaceFirst("^http://textures\\.minecraft\\.net/", "https://textures.minecraft.net/"))), HttpResponse.BodyHandlers.ofByteArray());
			if (r.statusCode() != 200) throw new IOException("answer " + r.statusCode());
			return r.body();
		}
		try (InputStream in = mc.getResourceManager().open(s.body().texturePath())) { // one of the game's own
			return in.readAllBytes();
		}
	}

	/** The same skin with the code for this look in it, or null if there is no room for it. */
	private static byte[] coded(byte[] png, Look look) throws IOException {
		NativeImage i = NativeImage.read(png);
		if (i.getHeight() == 32) i = whole(i);
		Path f = Files.createTempFile("oxygen", ".png");
		try (NativeImage skin = i) {
			if (!fits(skin)) throw new IOException("not a skin");
			if (!Look.write(skin, look)) return null;
			skin.writeToFile(f);
			return Files.readAllBytes(f);
		} finally {
			Files.deleteIfExists(f);
		}
	}

	/** Puts it on. You see it at once, others when their game asks for your skin the next time. */
	public static void wear(Skin s) {
		if (busy) return;
		String token = Minecraft.getInstance().getUser().getAccessToken();
		if (test() == null && token.length() < 100) { // the token of a real sign-in is long
			worn = s;
			Person.trying = null;
			say("You're offline, so only you see it.");
			return;
		}
		busy = true;
		boolean slim = s.slim();
		Look look = Config.bool("look.share", false) ? Look.mine() : Look.NONE;
		Util.ioPool().execute(() -> {
			String bad;
			boolean full = false;
			try {
				byte[] png = Files.readAllBytes(s.file), with = look.equals(Look.NONE) && !Look.in(png) ? png : coded(png, look); // a friend's skin comes with their look
				full = with == null;
				bad = send(full ? png : with, slim, token);
				if (bad == null) Person.keep(s.file, slim);
			} catch (IOException e) {
				Oxygen.LOG.warn("The skin could not be sent: {}", e.toString());
				bad = "Minecraft's skin server can't be reached.";
			}
			String why = bad;
			Look there = full ? Look.NONE : look;
			Minecraft.getInstance().execute(() -> {
				busy = false;
				if (why == null) {
					worn = s;
					shown = there;
					if (Person.trying == s) Person.trying = null;
				}
				say(why == null ? "Yours now. Others see it when you join again." : why);
			});
		});
	}

	/** Returns what is wrong, or null. */
	private static String send(byte[] png, boolean slim, String token) throws IOException {
		String line = "----oxygen" + Long.toHexString(System.nanoTime());
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		body.write(("--" + line + "\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\n" + (slim ? "slim" : "classic") + "\r\n--" + line
				+ "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		body.write(png);
		body.write(("\r\n--" + line + "--\r\n").getBytes(StandardCharsets.UTF_8));
		HttpResponse<String> r = ask(HttpRequest.newBuilder(at("api.minecraftservices.com", "/minecraft/profile/skins")).header("Authorization", "Bearer " + token)
				.header("Content-Type", "multipart/form-data; boundary=" + line).POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())), HttpResponse.BodyHandlers.ofString());
		int code = r.statusCode();
		if (code / 100 == 2) return null;
		Oxygen.LOG.warn("Minecraft's skin server answered {}", code);
		return switch (code) {
			case 401, 403 -> "Your sign-in is too old. Start Minecraft again and try once more.";
			case 429 -> "That was too often. Wait a minute and try again.";
			case 400 -> "Minecraft doesn't take this picture as a skin.";
			default -> "Minecraft's skin server has a problem (" + code + "). Try again later.";
		};
	}

	/** Gets the skin that a player wears right now. */
	public static void get(String player) {
		String name = player.trim();
		if (busy) return;
		if (!PLAYER.matcher(name).matches()) {
			say("No player can have that name.");
			return;
		}
		busy = true;
		Util.ioPool().execute(() -> {
			String answer;
			try {
				answer = fetch(name);
			} catch (IOException | RuntimeException e) {
				Oxygen.LOG.warn("No skin of {}: {}", name, e.toString());
				answer = "Minecraft's skin server can't be reached.";
			}
			String what = answer;
			Minecraft.getInstance().execute(() -> {
				busy = false;
				looked = 0;
				say(what);
			});
		});
	}

	private static String fetch(String name) throws IOException {
		HttpResponse<String> who = null;
		for (URI u : List.of(at("api.mojang.com", "/users/profiles/minecraft/" + name), at("api.minecraftservices.com", "/minecraft/profile/lookup/name/" + name))) {
			try { // both know it, and one of them is sometimes out of order
				who = ask(HttpRequest.newBuilder(u), HttpResponse.BodyHandlers.ofString());
				if (who.statusCode() == 200) break;
				if (who.statusCode() == 404 || who.statusCode() == 204) return "Nobody is called " + name + ".";
			} catch (IOException e) {
				Oxygen.LOG.warn("{} doesn't answer: {}", u.getHost(), e.toString());
			}
		}
		if (who == null || who.statusCode() != 200) throw new IOException("nobody answers");
		JsonObject player = JsonParser.parseString(who.body()).getAsJsonObject();
		HttpResponse<String> profile = ask(HttpRequest.newBuilder(at("sessionserver.mojang.com", "/session/minecraft/profile/" + player.get("id").getAsString())), HttpResponse.BodyHandlers.ofString());
		if (profile.statusCode() != 200) throw new IOException("answer " + profile.statusCode());
		String all = JsonParser.parseString(profile.body()).getAsJsonObject().getAsJsonArray("properties").asList().stream().map(p -> p.getAsJsonObject())
				.filter(p -> p.get("name").getAsString().equals("textures")).findFirst().orElseThrow().get("value").getAsString();
		JsonObject skin = JsonParser.parseString(new String(Base64.getDecoder().decode(all), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
		if (skin == null) return name + " has no skin of their own.";
		URI where = URI.create(skin.get("url").getAsString().replaceFirst("^http://textures\\.minecraft\\.net/", "https://textures.minecraft.net/"));
		if (!where.toString().startsWith(test() == null ? "https://textures.minecraft.net/texture/" : test())) throw new IOException("a skin from another place");
		HttpResponse<byte[]> png = ask(HttpRequest.newBuilder(where), HttpResponse.BodyHandlers.ofByteArray());
		if (png.statusCode() != 200 || png.body().length > MOST) throw new IOException("answer " + png.statusCode());
		try (NativeImage i = NativeImage.read(png.body())) {
			if (!fits(i)) throw new IOException("not a skin");
		}
		Files.createDirectories(folder());
		Files.write(free(player.get("name").getAsString()), png.body());
		return "Got the skin of " + player.get("name").getAsString() + ".";
	}

	// ---------------------------------------------------------------- showing it

	/** This skin on somebody who really has {@code real}, with the same cape. */
	static PlayerSkin on(Skin s, PlayerSkin real) {
		ClientAsset.Texture body = new ClientAsset.ResourceTexture(s.picture, s.picture);
		return new PlayerSkin(body, real.cape(), real.elytra(), s.slim() ? PlayerModelType.SLIM : PlayerModelType.WIDE, real.secure());
	}

	/** Your own skin: what the game knows, or what you have put on since it started. */
	public static PlayerSkin yours(PlayerSkin real) {
		if (worn == null) return real;
		if (from != real || madeSlim != worn.slim() || !made.body().texturePath().equals(worn.picture)) {
			from = real;
			madeSlim = worn.slim();
			made = on(worn, real);
		}
		return made;
	}

	private static final class Picture extends TextureProvider2d {
		private final byte[] png;

		Picture(byte[] png) { this.png = png; }

		@Override
		public TextureContents prepareState(ResourceManager files, Identifier id) {
			NativeImage img;
			try {
				img = whole(NativeImage.read(png));
			} catch (IOException | RuntimeException e) {
				img = new NativeImage(64, 64, true);
			}
			Depth.found(id, img);
			return new TextureContents(img, new TextureMetadataSection(false, true, MipmapStrategy.AUTO, 0f));
		}
	}

	/** Skins from before 2014 are half as high: they have one arm and one leg, and the others are their mirror pictures. */
	private static NativeImage whole(NativeImage i) {
		boolean old = i.getHeight() == 32;
		if (old) {
			NativeImage full = new NativeImage(64, 64, true);
			for (int y = 0; y < 32; y++) for (int x = 0; x < 64; x++) full.setPixel(x, y, i.getPixel(x, y));
			i.close();
			i = full;
			mirror(i, 0, 16, 16, 48);
			mirror(i, 40, 16, 32, 48);
			boolean solid = true; // without any clear spot it is no hat, only a filled background
			for (int y = 0; y < 16; y++) for (int x = 32; x < 64; x++) solid &= i.getPixel(x, y) >>> 24 >= 128;
			if (solid) for (int y = 0; y < 16; y++) for (int x = 32; x < 64; x++) i.setPixel(x, y, 0);
		}
		for (int[] r : new int[][]{{0, 0, 32, 16}, {0, 16, 64, 32}, {16, 48, 48, 64}}) // the body itself has no holes
			for (int y = r[1]; y < r[3]; y++) for (int x = r[0]; x < r[2]; x++) i.setPixel(x, y, i.getPixel(x, y) | 0xFF000000);
		return i;
	}

	/** The sides of an arm or leg on the picture: from the left, from the top, how wide, how high, and where its mirror picture belongs. */
	private static final int[][] SIDES = {{4, 0, 4, 4, 4}, {8, 0, 4, 4, 8}, {0, 4, 4, 12, 8}, {4, 4, 4, 12, 4}, {8, 4, 4, 12, 0}, {12, 4, 4, 12, 12}};

	private static void mirror(NativeImage i, int x, int y, int toX, int toY) {
		for (int[] s : SIDES) for (int v = 0; v < s[3]; v++) for (int u = 0; u < s[2]; u++) i.setPixel(toX + s[4] + s[2] - 1 - u, toY + s[1] + v, i.getPixel(x + s[0] + u, y + s[1] + v));
	}
}
