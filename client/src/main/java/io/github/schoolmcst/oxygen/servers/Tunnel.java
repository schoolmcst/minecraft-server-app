package io.github.schoolmcst.oxygen.servers;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.Oxygen;
import io.netty.channel.ChannelHandler;
import io.netty.channel.EventLoopGroup;
import io.netty.util.internal.PlatformDependent;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The way out of a world of your own: e4mc, a free mod by skyevg (MIT), and the service that belongs to it. It is used here without being a mod of the game: it gets a place of
 * its own, and nothing of it is there before somebody wants to play together. So it can't hinder the game from starting when a new Minecraft comes out. It is always this one
 * version, and every file is checked against the fingerprint that is written down here.
 */
public final class Tunnel {
	private Tunnel() { }

	private static final String CODE = "https://cdn.modrinth.com/data/qANg5Jrr/versions/RNDvrMAd/e4mc-fabric-6.2.3-modern.jar";
	private static final String CODE_SUM = "4e5dac0458cd533346d7a9572582a19f2f775371027ff0bfe445e025c2fa16ce22d9da924e73f64806373f82257e32b0e264cb0c29feaaa40fb03b6ff2cae8c9";
	/** Its part for the network is different for every kind of computer. */
	private static final String NET = "https://natives.e4mc.link/";
	private static final Map<String, String> NET_SUM = Map.of(
			"netty_quiche_windows_x86_64_74.dll", "cca45c8f4c08525a4edf032b1c77dad9fa03ab99276f9df02a7a13126b600804",
			"libnetty_quiche_linux_x86_64_74.so", "96139aaf56d7193be493fbedec55013a215b7a5fd551cf2a624ff2440406f702",
			"libnetty_quiche_linux_aarch_64_74.so", "07a5dbd61979785b6466ffa77c44b0e24523c884fc0a72ea61ea591458ae3ec0",
			"libnetty_quiche_osx_x86_64_74.dylib", "721cda544e76686f0ff82a184b84053d153cd5104f512168943545d1d243a53f",
			"libnetty_quiche_osx_aarch_64_74.dylib", "f52c90792b06683a3d0b481de738f34e39765f7887250d7a4e273ba44bacb37c");

	/** How the game greets somebody who connects, and on which threads. {@code ListenerMixin} brings it when a world is opened. */
	public static volatile ChannelHandler greet;
	public static volatile EventLoopGroup threads;

	private static ClassLoader parts;

	private static Path folder() { return Config.home().resolve("oxygen").resolve("e4mc"); }

	private static String net() { return System.mapLibraryName("netty_quiche_" + PlatformDependent.normalizedOs() + "_" + PlatformDependent.normalizedArch() + "_74"); }

	/** Somebody has it as a mod, in a version that fits. Then that one does it. */
	private static boolean mod() { return FabricLoader.getInstance().isModLoaded("e4mc"); }

	/** Whether there is one for this kind of computer. */
	static boolean fits() { return mod() || NET_SUM.containsKey(net()); }

	/** Fetches what is missing, about 4 MB, and gets it ready. Takes a moment, so not on the game's own thread. */
	static synchronized void get(DoubleConsumer share) throws IOException, InterruptedException, GeneralSecurityException, ReflectiveOperationException {
		if (parts != null) return;
		if (mod()) {
			parts = Tunnel.class.getClassLoader();
			return;
		}
		Path to = Files.createDirectories(folder()), code = to.resolve("e4mc-6.2.3.jar"), net = to.resolve(net());
		fetch(CODE, "SHA-512", CODE_SUM, code, n -> share.accept(n * 0.25));
		fetch(NET + net(), "SHA-256", NET_SUM.get(net()), net, n -> share.accept(0.25 + n * 0.75));
		List<URL> at = new ArrayList<>(List.of(code.toUri().toURL()));
		try (ZipFile z = new ZipFile(code.toFile())) { // it has a library inside
			for (ZipEntry e : Collections.list(z.entries())) {
				if (!e.getName().matches("META-INF/jars/[^/\\\\]+\\.jar")) continue;
				Path inner = to.resolve(e.getName().substring(14));
				if (!Files.exists(inner) || Files.size(inner) != e.getSize()) try (InputStream in = z.getInputStream(e)) {
					Files.copy(in, inner, StandardCopyOption.REPLACE_EXISTING);
				}
				at.add(inner.toUri().toURL());
			}
		}
		System.setProperty("link.e4mc.native_path", net.toAbsolutePath().toString());
		ClassLoader all = new URLClassLoader("e4mc", at.toArray(URL[]::new), Tunnel.class.getClassLoader());
		Class<?> config = Class.forName("link.e4mc.Config", true, all);
		Object now = config.getField("INSTANCE").get(null);
		for (String direct : List.of("dialtoneHostEnabled", "dialtonePlayerEnabled")) { // straight from computer to computer: needs its changes to the game, and friends would see your internet address
			java.lang.reflect.Field f = config.getField(direct);
			f.getType().getMethod("setOverride", Object.class).invoke(f.get(now), false);
		}
		parts = all;
	}

	private static void fetch(String url, String kind, String sum, Path to, DoubleConsumer share) throws IOException, InterruptedException, GeneralSecurityException {
		if (Files.exists(to)) {
			MessageDigest d = MessageDigest.getInstance(kind);
			try (InputStream in = new DigestInputStream(Files.newInputStream(to), d)) {
				in.transferTo(OutputStream.nullOutputStream());
			}
			if (HexFormat.of().formatHex(d.digest()).equals(sum)) {
				share.accept(1);
				return;
			}
		}
		Path half = Files.createTempFile(to.getParent(), "download", ".tmp");
		try (HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build()) {
			HttpResponse<InputStream> r = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(3))
					.header("User-Agent", "schoolmcst/oxygen-client/" + Oxygen.version() + " (github.com/schoolmcst/minecraft-server-app)").build(), HttpResponse.BodyHandlers.ofInputStream());
			if (r.statusCode() != 200) throw new IOException(url + " answered " + r.statusCode());
			double all = r.headers().firstValueAsLong("Content-Length").orElse(4_000_000);
			MessageDigest d = MessageDigest.getInstance(kind);
			long had = 0;
			try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(half)) {
				byte[] b = new byte[1 << 15];
				for (int n; (n = in.read(b)) > 0; ) {
					out.write(b, 0, n);
					d.update(b, 0, n);
					share.accept(Math.min(1, (had += n) / all));
				}
			}
			if (!HexFormat.of().formatHex(d.digest()).equals(sum)) throw new IOException(url + " is not the file it should be");
			Files.move(half, to, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(half);
		}
	}

	// ---------------------------------------------------------------- on and off

	private static java.lang.reflect.Field session() throws ReflectiveOperationException { return Class.forName("link.e4mc.E4mcClient", true, parts).getField("session"); }

	/** Asks the service for an address. That comes as a line for the chat, see {@link Together#heard}. The world has to be open already. */
	static void start() throws ReflectiveOperationException {
		if (mod()) return; // it has started by itself
		Object s = Class.forName("link.e4mc.QuiclimeSession", true, parts).getConstructor(ChannelHandler.class, EventLoopGroup.class).newInstance(greet, threads);
		session().set(null, s);
		s.getClass().getMethod("startAsync").invoke(s);
	}

	/** STARTING, STARTED, UNHEALTHY, STOPPING or STOPPED; an empty text when there is nothing. */
	static String state() {
		if (parts == null) return "";
		try {
			Object s = session().get(null);
			return s == null ? "" : String.valueOf(s.getClass().getField("state").get(s));
		} catch (ReflectiveOperationException | LinkageError e) {
			return "";
		}
	}

	/** Nobody can come in over the address any more, and who is there over it is out. */
	public static void stop() {
		if (parts == null) return;
		try {
			Object s = session().get(null);
			session().set(null, null);
			if (s != null) s.getClass().getMethod("stop").invoke(s);
		} catch (ReflectiveOperationException | LinkageError e) {
			Oxygen.LOG.warn("The way out of the world could not be closed", e);
		}
	}
}
