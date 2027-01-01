// Forge and NeoForge. They come with installers of their own, which also change files of the game, so those do the work: without a
// window and in a folder of OXYGEN's. What they made is copied into .minecraft; the player's own list of versions isn't touched.

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class Loaders {
    private Loaders() { }

    private static final String FORGE = System.getProperty("oxygen.forgefiles", "https://maven.minecraftforge.net/"), NEO = System.getProperty("oxygen.neofiles", "https://maven.neoforged.net/releases/"),
            MOJANG = System.getProperty("oxygen.libraries", "https://libraries.minecraft.net/"), CENTRAL = System.getProperty("oxygen.central", "https://repo1.maven.org/maven2/");

    /** The version file of this build; everything it needs is in .minecraft afterwards. {@code tell} hears how far it is, from 0 to 1. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> get(Catalog.Version v, Loader l, String build, BiConsumer<String, Double> tell) throws IOException, InterruptedException {
        String full = l == Loader.FORGE ? full(v.id, build) : build.replaceFirst("^1\\.20\\.1-", ""), what = l.label + " " + build;
        Path home = Kit.HOME.resolve("loaders").resolve(l.id() + "-" + full), version = home.resolve("version.json"), list = home.resolve("files.txt");
        if (!Files.exists(version) || !there(list)) {
            tell.accept("Getting " + what, 0.02);
            Path jar = home.resolve("installer.jar");
            Files.createDirectories(home);
            String url = l == Loader.FORGE ? FORGE + "net/minecraftforge/forge/" + full + "/forge-" + full + "-installer.jar"
                    : v.id.equals("1.20.1") ? NEO + "net/neoforged/forge/1.20.1-" + full + "/forge-1.20.1-" + full + "-installer.jar" // its first builds still had the old name
                    : NEO + "net/neoforged/neoforge/" + full + "/neoforge-" + full + "-installer.jar";
            Kit.download(url, jar, "SHA-1", Kit.text(url + ".sha1").trim().split("\\s")[0], null);
            Object profile = Kit.Json.parse(inside(jar, "install_profile.json"));
            Object own = Kit.Json.get(profile, "versionInfo") != null ? early(v, jar, profile, list, tell, what) : modern(v, l, jar, home, list, tell, what);
            Files.writeString(version, Kit.Json.write(own, ""));
            Files.deleteIfExists(jar);
        }
        if (Kit.Json.parse(Files.readString(version)) instanceof Map<?, ?> m) return (Map<String, Object>) m;
        throw new IOException(what + " can't be read");
    }

    /** Forge's files carry both numbers, and some old ones the first one twice: 1.8.9-11.15.1.2318-1.8.9. */
    private static String full(String mc, String build) throws IOException, InterruptedException {
        String want = mc + "-" + build;
        if (Kit.compare(mc, "1.12") >= 0) return want;
        Path f = Kit.HOME.resolve("cache").resolve("forge-all.xml");
        String all;
        try {
            all = Kit.text(FORGE + "net/minecraftforge/forge/maven-metadata.xml");
            Files.createDirectories(f.getParent());
            Files.writeString(f, all);
        } catch (IOException e) {
            if (!Files.exists(f)) throw e;
            all = Files.readString(f);
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<version>(" + java.util.regex.Pattern.quote(want) + "(-[^<]+)?)</version>").matcher(all);
        return m.find() ? m.group(1) : want;
    }

    private static String inside(Path jar, String name) throws IOException {
        try (ZipFile z = new ZipFile(jar.toFile())) {
            ZipEntry e = z.getEntry(name);
            if (e == null) throw new IOException(name + " is missing in " + jar.getFileName());
            try (InputStream in = z.getInputStream(e)) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
    }

    /** Whether all files that came out of an installer are still where they were put. */
    private static boolean there(Path list) throws IOException {
        if (!Files.exists(list)) return false;
        for (String s : Files.readAllLines(list)) {
            int i = s.indexOf(' ');
            Path p = Kit.MINECRAFT.resolve("libraries").resolve(s.substring(i + 1));
            if (!Files.exists(p) || Files.size(p) != Long.parseLong(s.substring(0, i))) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ since 1.12.2: the installer does it

    private static Object modern(Catalog.Version v, Loader l, Path jar, Path home, Path list, BiConsumer<String, Double> tell, String what) throws IOException, InterruptedException {
        Path work = home.resolve("work"), client = Kit.MINECRAFT.resolve("versions").resolve(v.id).resolve(v.id + ".jar"), copy = work.resolve("versions").resolve(v.id).resolve(v.id + ".jar");
        String said = null;
        Path stock = home.resolve("stock");
        stock(jar, stock, d -> tell.accept("Getting the files of " + what + " (only the first time)", 0.03 + 0.25 * d));
        // The Java of the game first. Forge 1.13.2 checks what it made down to the last bit, and the old one that Windows has for that packs files a little differently.
        for (Object with : List.of(v.game(), Map.of("javaVersion", Map.of("component", "java-runtime-beta")), Map.of("javaVersion", Map.of("component", "java-runtime-epsilon")))) {
            Path java = Game.java(with, (s, d) -> tell.accept(s, 0.28 + 0.05 * d));
            remove(work);
            Files.createDirectories(work);
            try (Stream<Path> all = Files.walk(stock)) {
                for (Path p : all.filter(Files::isRegularFile).toList()) {
                    Path there = work.resolve("libraries").resolve(stock.relativize(p).toString());
                    Files.createDirectories(there.getParent());
                    Files.copy(p, there);
                }
            }
            Files.writeString(work.resolve("launcher_profiles.json"), "{\"profiles\":{}}"); // it only works where a launcher has been
            if (Files.exists(client)) { // spares it a download; it looks at the checksum itself
                Files.createDirectories(copy.getParent());
                Files.copy(client, copy);
            }
            for (String how : l == Loader.FORGE ? List.of("--installClient") : List.of("--install-client", "--installClient")) {
                said = run(java, jar, how, work, home.resolve("installer.txt"), tell, what);
                if (said == null) break;
            }
            if (said == null) break;
        }
        if (said != null) throw new IOException(what + " couldn't be set up. What its installer said is in " + home.resolve("installer.txt") + ".");
        Object own = null;
        try (Stream<Path> s = Files.walk(work.resolve("versions"))) {
            for (Path p : s.filter(p -> p.toString().endsWith(".json")).toList()) {
                Object o = Kit.Json.parse(Files.readString(p));
                if (Kit.Json.str(o, "inheritsFrom") != null) own = o;
            }
        }
        if (own == null) throw new IOException(what + " didn't leave a version file");
        tell.accept("Setting up " + what, 0.95);
        List<String> made = new ArrayList<>();
        Path from = work.resolve("libraries"), to = Kit.MINECRAFT.resolve("libraries");
        try (Stream<Path> s = Files.walk(from)) {
            for (Path p : s.filter(Files::isRegularFile).toList()) {
                String rel = from.relativize(p).toString().replace('\\', '/');
                if (rel.endsWith(".cache") || rel.endsWith(".log")) continue;
                made.add(Files.size(p) + " " + rel);
                move(p, to.resolve(rel));
            }
        }
        if (Files.exists(copy) && !Files.exists(client)) move(copy, client);
        remove(work);
        remove(stock);
        Files.write(list, made);
        return own;
    }

    /**
     * The files that the installer would get by itself. It gives up on each after five seconds, and Forge's server often takes longer than that. So they are
     * fetched here, with more patience and several at once, and the installer finds them in their places. What can't be had now is left to the installer.
     */
    static void stock(Path jar, Path to, java.util.function.DoubleConsumer share) throws IOException, InterruptedException {
        Files.createDirectories(to);
        try {
            Map<Path, Kit.Get> all = new LinkedHashMap<>();
            Object profile = Kit.Json.parse(inside(jar, "install_profile.json"));
            String own = Kit.Json.str(profile, "json");
            List<Object> libraries = new ArrayList<>(Kit.Json.list(profile, "libraries"));
            libraries.addAll(Kit.Json.list(Kit.Json.parse(inside(jar, own == null ? "version.json" : own.replaceFirst("^/", ""))), "libraries"));
            for (Object l : libraries) {
                Object f = Kit.Json.get(l, "downloads", "artifact");
                String url = Kit.Json.str(f, "url"), path = Kit.Json.str(f, "path"), sum = Kit.Json.str(f, "sha1");
                if (url == null || url.isEmpty() || path == null || sum == null) continue; // that one is in the installer
                Path here = to.resolve(path).normalize(), had = Kit.MINECRAFT.resolve("libraries").resolve(path);
                if (!here.startsWith(to)) continue;
                if (Files.exists(had) && !Files.exists(here) && Kit.hash(had, "SHA-1").equalsIgnoreCase(sum)) {
                    Files.createDirectories(here.getParent());
                    Files.copy(had, here);
                }
                all.put(here, new Kit.Get(url, here, "SHA-1", sum, Kit.Json.get(f, "size") instanceof Number n ? n.longValue() : 0));
            }
            List<Kit.Get> gets = new ArrayList<>(all.values());
            try {
                Kit.fetch(gets, 8, share);
            } catch (IOException e) {
                Kit.fetch(gets, 8, share); // once more: what is there by now isn't fetched again
            }
        } catch (IOException | RuntimeException e) {
            System.out.println("not everything for " + jar.getParent().getFileName() + " could be had: " + e);
        }
    }

    private static void move(Path from, Path to) throws IOException {
        if (Files.exists(to) && Files.size(to) == Files.size(from)) return; // maybe a running game uses it
        Files.createDirectories(to.getParent());
        Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Null when it worked, otherwise what it said last. */
    private static String run(Path java, Path jar, String how, Path work, Path diary, BiConsumer<String, Double> tell, String what) throws IOException, InterruptedException {
        ProcessBuilder b = new ProcessBuilder(java.toString(), "-Djava.awt.headless=true", "-Djava.net.useSystemProxies=true", "-jar", jar.toString(), how, work.toString()).directory(work.toFile()).redirectErrorStream(true);
        for (String s : List.of("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "CLASSPATH")) b.environment().remove(s);
        Process p = b.start();
        List<String> said = Collections.synchronizedList(new ArrayList<>());
        Thread ear = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                for (String s; (s = r.readLine()) != null; ) said.add(s);
            } catch (IOException ignored) { }
        }, "installer");
        ear.setDaemon(true);
        ear.start();
        long start = System.nanoTime();
        try {
            while (!p.waitFor(400, TimeUnit.MILLISECONDS)) {
                double t = (System.nanoTime() - start) / 1e9;
                tell.accept("Setting up " + what + " (only the first time)", 0.33 + 0.61 * (1 - Math.exp(-t / 60)));
                if (t > 1500) {
                    p.destroyForcibly();
                    said.add("It took too long.");
                }
            }
        } finally {
            p.destroyForcibly();
        }
        ear.join(3000);
        Files.write(diary, said);
        return p.exitValue() == 0 ? null : said.isEmpty() ? "nothing" : said.get(said.size() - 1);
    }

    // ------------------------------------------------------------------ before that: everything is in the installer

    /** The old installers can't work without a window, but all they do is to put files into their places. */
    @SuppressWarnings("unchecked")
    private static Object early(Catalog.Version v, Path jar, Object profile, Path list, BiConsumer<String, Double> tell, String what) throws IOException, InterruptedException {
        Map<String, Object> own = (Map<String, Object>) Kit.Json.get(profile, "versionInfo");
        String main = Kit.Json.str(profile, "install", "path"), file = Kit.Json.str(profile, "install", "filePath");
        Path root = Kit.MINECRAFT.resolve("libraries");
        List<String> made = new ArrayList<>();
        List<Object> libraries = new ArrayList<>(Kit.Json.list(own, "libraries"));
        // Some are only for servers. And the game's own system files are in Mojang's list, too, which knows where to get them.
        libraries.removeIf(o -> Boolean.FALSE.equals(Kit.Json.get(o, "clientreq")) || Kit.Json.get(o, "natives") != null && Kit.Json.get(o, "downloads") == null);
        own.put("libraries", libraries);
        int n = 0;
        for (Object o : libraries) {
            tell.accept("Setting up " + what + " (only the first time)", 0.1 + 0.85 * n++ / libraries.size());
            Map<String, Object> l = (Map<String, Object>) o;
            String name = Kit.Json.str(l, "name"), path = path(name), from = Kit.Json.str(l, "url");
            Path to = root.resolve(path).normalize();
            if (!to.startsWith(root)) throw new IOException("odd name: " + name);
            if (name.equals(main)) {
                Files.createDirectories(to.getParent());
                try (ZipFile z = new ZipFile(jar.toFile()); InputStream in = z.getInputStream(z.getEntry(file))) {
                    Files.copy(in, to, StandardCopyOption.REPLACE_EXISTING);
                }
                l.put("url", FORGE);
            } else if (from != null || Kit.Json.get(l, "downloads") == null) {
                String good = null;
                if (Files.exists(to) && Files.size(to) > 0) good = from == null ? null : FORGE;
                else {
                    IOException last = null;
                    for (String base : from == null ? List.of(MOJANG, CENTRAL, FORGE) : List.of(FORGE, CENTRAL, MOJANG)) {
                        try {
                            Kit.download(base + path, to, "SHA-1", sum(base + path), null);
                            good = base;
                            break;
                        } catch (IOException e) {
                            last = e;
                        }
                    }
                    if (good == null) throw last;
                }
                if (good != null && !good.equals(MOJANG)) l.put("url", good);
                else l.remove("url");
            } else continue;
            l.remove("checksums"); // of files packed in a way that Java doesn't know any more
            made.add(Files.size(to) + " " + path);
        }
        own.putIfAbsent("inheritsFrom", v.id);
        own.remove("jar");
        Files.write(list, made);
        return own;
    }

    private static String sum(String url) throws InterruptedException {
        try {
            String s = Kit.text(url + ".sha1").trim();
            return s.matches("[0-9a-fA-F]{40}.*") ? s.substring(0, 40) : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** Where a library lies: org.ow2.asm:asm:5.0.3 is org/ow2/asm/asm/5.0.3/asm-5.0.3.jar. */
    static String path(String name) {
        String end = "jar";
        int at = name.indexOf('@');
        if (at >= 0) {
            end = name.substring(at + 1);
            name = name.substring(0, at);
        }
        String[] p = name.split(":");
        return p[0].replace('.', '/') + "/" + p[1] + "/" + p[2] + "/" + p[1] + "-" + p[2] + (p.length > 3 ? "-" + p[3] : "") + "." + end;
    }

    /** Takes a folder away. Links in it go, but never what they lead to. */
    static void remove(Path folder) throws IOException {
        if (!Files.exists(folder, LinkOption.NOFOLLOW_LINKS)) return;
        Files.walkFileTree(folder, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path d, java.nio.file.attribute.BasicFileAttributes a) throws IOException {
                if (!a.isOther() && !a.isSymbolicLink()) return FileVisitResult.CONTINUE;
                Files.delete(d);
                return FileVisitResult.SKIP_SUBTREE;
            }

            @Override
            public FileVisitResult visitFile(Path f, java.nio.file.attribute.BasicFileAttributes a) throws IOException {
                Files.delete(f);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException {
                if (e != null) throw e;
                Files.delete(d);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
