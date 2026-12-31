// Starts Minecraft without the Minecraft Launcher. Everything a version needs is fetched from Mojang into the normal
// .minecraft folder, laid out the way that launcher does it, so both use the same files. Every file is checked against the
// checksum in Mojang's own lists. Only for somebody who signed in with an account that owns the game (see SignIn).

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

final class Game {
    private static final String RUNTIMES = System.getProperty("oxygen.runtimes", "https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json");
    private static final String ASSETS = System.getProperty("oxygen.assets", "https://resources.download.minecraft.net/");
    private static final String OS = Kit.WINDOWS ? "windows" : Kit.MAC ? "osx" : "linux";
    private static final String ARCH = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
    /** What the Minecraft Launcher says to Java for versions that don't say it themselves. */
    private static final List<String> OLD_DEFAULTS = List.of("-Xmx2G", "-XX:+UnlockExperimentalVMOptions", "-XX:+UseG1GC", "-XX:G1NewSizePercent=20", "-XX:G1ReservePercent=20",
            "-XX:MaxGCPauseMillis=50", "-XX:G1HeapRegionSize=32M");
    private static final List<String> OLD_START = List.of("-Djava.library.path=${natives_directory}", "-Dminecraft.launcher.brand=${launcher_name}", "-Dminecraft.launcher.version=${launcher_version}", "-cp", "${classpath}");

    /** One file to have, and how to know that it is the right one. */
    private record Want(String url, Path to, String sha1, long size) { }

    private final BiConsumer<String, Double> tell;
    private final List<Want> wants = new ArrayList<>();
    private final Set<Path> natives = new LinkedHashSet<>();
    private final Map<String, Path> classpath = new LinkedHashMap<>();

    private Game(BiConsumer<String, Double> tell) { this.tell = tell; }

    /** On a Mac the Minecraft Launcher still does it, because nothing here was ever tried on one. */
    static boolean possible() { return !Kit.MAC; }

    /** Gets everything ready and starts it. {@code s} is what {@link Prepare} returned. */
    static Process start(Setup s, SignIn.Account who, boolean boost, int memoryGb, BiConsumer<String, Double> tell) throws IOException, InterruptedException {
        return new Game(tell).run(s, who, Speed.java(s, boost, memoryGb));
    }

    /** {@code told} is what Java should be told, or null for what the Minecraft Launcher says to it anyway. */
    private Process run(Setup s, SignIn.Account who, String told) throws IOException, InterruptedException {
        Catalog.Version v = s.game;
        String id = s.file();
        tell.accept("Looking up what Minecraft " + v.id + " needs", 0.01);
        Object game = v.game();
        if (game == null) throw new IOException("Mojang's file about " + v.id + " can't be read right now. Try again in a minute.");
        Object own = null;
        Path extra = Kit.MINECRAFT.resolve("versions").resolve(id).resolve(id + ".json");
        if (!id.equals(v.id)) own = Kit.Json.parse(Files.readString(extra));

        // Java first: it is the largest part, and nothing works without it
        Path program = java(game, false);

        libraries(own);
        libraries(game);
        // Forge knows the game's file by the name of its own version file and keeps away from it
        String jar = own == null || s.loader.fabric() || s.loader == Loader.VANILLA ? v.id : id;
        Path client = Kit.MINECRAFT.resolve("versions").resolve(jar).resolve(jar + ".jar");
        want(Kit.Json.get(game, "downloads", "client"), client);
        classpath.put("client", client);
        Path log = null;
        Object logging = Kit.Json.get(game, "logging", "client");
        if (Kit.Json.str(logging, "file", "id") != null) {
            log = Kit.MINECRAFT.resolve("assets").resolve("log_configs").resolve(plain(Kit.Json.str(logging, "file", "id")));
            want(Kit.Json.get(logging, "file"), log);
        }
        String index = Kit.Json.str(game, "assetIndex", "id");
        Path assets = Kit.MINECRAFT.resolve("assets"), list = assets.resolve("indexes").resolve(plain(index) + ".json");
        want(Kit.Json.get(game, "assetIndex"), list);
        fetch("Getting Minecraft " + v.id, 0.25, 0.5);
        Path flat = assets(Kit.Json.parse(Files.readString(list)), assets, index);

        Path place = Kit.HOME.resolve("system").resolve(id);
        unpack(place);
        for (String d : List.of("java", "jna", "lwjgl", "netty")) Files.createDirectories(place.resolve(d));

        Map<String, String> fill = new HashMap<>();
        fill.put("auth_player_name", who.name());
        fill.put("auth_uuid", who.uuid());
        fill.put("auth_access_token", who.token());
        fill.put("auth_session", "token:" + who.token() + ":" + who.uuid());
        fill.put("user_type", "msa");
        fill.put("user_properties", "{}");
        fill.put("version_name", id);
        fill.put("version_type", Kit.Json.str(game, "type"));
        fill.put("game_directory", s.place().toString());
        fill.put("assets_root", assets.toString());
        fill.put("game_assets", flat.toString());
        fill.put("assets_index_name", index);
        fill.put("natives_directory", place.toString());
        fill.put("launcher_name", "OXYGEN");
        fill.put("launcher_version", Kit.VERSION);
        fill.put("library_directory", Kit.MINECRAFT.resolve("libraries").toString());
        fill.put("classpath_separator", java.io.File.pathSeparator);
        fill.put("classpath", String.join(java.io.File.pathSeparator, classpath.values().stream().map(Path::toString).toList()));

        List<String> cmd = new ArrayList<>();
        cmd.add(program.toString());
        List<String> defaults = given(Kit.Json.list(game, "arguments", "default-user-jvm"));
        cmd.addAll(told != null ? List.of(told.split(" ")) : defaults.isEmpty() ? OLD_DEFAULTS : defaults);
        List<String> start = given(Kit.Json.list(game, "arguments", "jvm"));
        cmd.addAll(start.isEmpty() ? OLD_START : start);
        cmd.addAll(given(Kit.Json.list(own, "arguments", "jvm")));
        if (log != null && Kit.Json.str(logging, "argument") != null) cmd.add(Kit.Json.str(logging, "argument").replace("${path}", log.toString()));
        String main = Kit.Json.str(own, "mainClass");
        cmd.add(main != null ? main : Kit.Json.str(game, "mainClass"));
        List<String> args = new ArrayList<>();
        String old = Kit.Json.str(own, "minecraftArguments"); // Forge repeats all of them
        if (old == null) old = Kit.Json.str(game, "minecraftArguments");
        if (old != null) args.addAll(List.of(old.trim().split("\\s+")));
        args.addAll(given(Kit.Json.list(game, "arguments", "game")));
        args.addAll(given(Kit.Json.list(own, "arguments", "game")));
        for (String a : List.of("--clientId", "--xuid")) { // only for Microsoft's statistics about its own launcher
            int i = args.indexOf(a);
            if (i >= 0) args.subList(i, Math.min(i + 2, args.size())).clear();
        }
        cmd.addAll(args);
        cmd.replaceAll(a -> fill(a, fill));
        String more = System.getProperty("oxygen.args"); // for the automatic tests
        if (more != null) cmd.addAll(1, List.of(more.split(" ")));

        tell.accept("Starting Minecraft " + v.id, 1.0);
        Files.createDirectories(s.place());
        ProcessBuilder b = new ProcessBuilder(cmd).directory(s.place().toFile()).redirectErrorStream(true);
        for (String e : List.of("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "CLASSPATH")) b.environment().remove(e); // meant for other programs
        return b.start();
    }

    /** The game itself, in the place where the Minecraft Launcher keeps it, too. */
    static Path client(Catalog.Version v) throws IOException, InterruptedException {
        Path to = Kit.MINECRAFT.resolve("versions").resolve(v.id).resolve(v.id + ".jar");
        Object d = Kit.Json.get(v.game(), "downloads", "client");
        if (d == null) {
            if (Files.exists(to)) return to;
            throw new IOException("Mojang's file about " + v.id + " can't be read right now. Try again in a minute.");
        }
        get(new Want(Kit.Json.str(d, "url"), to, Kit.Json.str(d, "sha1"), size(d)));
        return to;
    }

    /** The Java for a version, for programs without a window. When the Minecraft Launcher has it already, that one will do. */
    static Path java(Object game, BiConsumer<String, Double> tell) throws IOException, InterruptedException {
        String part = Kit.Json.str(game, "javaVersion", "component"), folder = Kit.WINDOWS ? "windows-x64" : Kit.MAC ? "mac-os" : "linux";
        if (part == null) part = "jre-legacy";
        List<Path> places = new ArrayList<>(List.of(Kit.MINECRAFT.resolve("runtime")));
        if (Kit.WINDOWS) {
            if (System.getenv("LOCALAPPDATA") != null) places.add(Path.of(System.getenv("LOCALAPPDATA"), "Packages", "Microsoft.4297127D64EC6_8wekyb3d8bbwe", "LocalCache", "Local", "runtime"));
            for (String p : List.of("ProgramFiles(x86)", "ProgramFiles")) if (System.getenv(p) != null) places.add(Path.of(System.getenv(p), "Minecraft Launcher", "runtime"));
        }
        for (Path p : places) {
            Path bin = p.resolve(part).resolve(folder).resolve(part).resolve("bin").resolve(Kit.WINDOWS ? "java.exe" : "java");
            if (Files.exists(bin)) return bin;
        }
        return new Game((s, d) -> tell.accept(s, d / 0.25)).java(game, true);
    }

    /** What the game says in its first minutes, without anything that could be used to play as this person. */
    static final class Ear extends Thread {
        private final Process p;
        private final String[] secret;
        private final Deque<String> last = new ArrayDeque<>();
        private boolean window;

        Ear(Process p, SignIn.Account who) {
            super("game");
            this.p = p;
            secret = new String[]{who.token()};
            setDaemon(true);
            start();
        }

        @Override
        public void run() {
            Charset c = StandardCharsets.UTF_8;
            try {
                c = Charset.forName(System.getProperty("native.encoding", "UTF-8"));
            } catch (IllegalArgumentException ignored) { } // one that the small Java of the installer doesn't have
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), c))) {
                for (String s; (s = r.readLine()) != null; ) {
                    for (String x : secret) if (x != null && x.length() > 3) s = s.replace(x, "…");
                    synchronized (last) {
                        last.add(s);
                        if (last.size() > 600) last.remove();
                    }
                    if (s.contains("LWJGL") || s.contains("Backend library") || s.contains("Created: ")) window = true;
                }
            } catch (IOException ignored) { }
        }

        boolean opened() { return window; }

        List<String> heard() {
            synchronized (last) {
                return new ArrayList<>(last);
            }
        }
    }

    // ------------------------------------------------------------------ what a version file asks for

    /** Whether a part of a version file counts on this computer. */
    static boolean allowed(List<?> rules) {
        boolean ok = rules.isEmpty();
        for (Object r : rules) {
            if (Kit.Json.get(r, "features") != null) continue; // trying it out, fixed window sizes and quick play: not used
            String os = Kit.Json.str(r, "os", "name"), arch = Kit.Json.str(r, "os", "arch"), version = Kit.Json.str(r, "os", "version");
            if (os != null && !os.equals(OS)) continue;
            if (arch != null && !(arch.equals("x86") ? ARCH.equals("x86") || ARCH.equals("i386") : arch.equals("arm64") ? ARCH.equals("aarch64") : ARCH.equals("amd64") || ARCH.equals("x86_64"))) continue;
            if (version != null && !Pattern.compile(version).matcher(System.getProperty("os.version", "")).find()) continue;
            if (Kit.Json.get(r, "os", "versionRange", "max") != null) continue; // Windows before 2018
            ok = "allow".equals(Kit.Json.str(r, "action"));
        }
        return ok;
    }

    /** The start settings that count on this computer. */
    static List<String> given(List<?> args) {
        List<String> out = new ArrayList<>();
        for (Object a : args) {
            if (a instanceof String s) out.add(s);
            else if (allowed(Kit.Json.list(a, "rules"))) {
                Object v = Kit.Json.get(a, "value");
                for (Object s : v instanceof List<?> l ? l : v == null ? List.of() : List.of(v)) out.add(s.toString());
            }
        }
        return out;
    }

    private static String fill(String s, Map<String, String> with) {
        Matcher m = Pattern.compile("\\$\\{(\\w+)}").matcher(s);
        StringBuilder b = new StringBuilder();
        while (m.find()) m.appendReplacement(b, Matcher.quoteReplacement(with.getOrDefault(m.group(1), "")));
        return m.appendTail(b).toString();
    }

    private void libraries(Object from) {
        for (Object l : Kit.Json.list(from, "libraries")) {
            if (!allowed(Kit.Json.list(l, "rules"))) continue;
            String name = Kit.Json.str(l, "name"), kind = Kit.Json.str(l, "natives", OS);
            Path root = Kit.MINECRAFT.resolve("libraries");
            if (kind != null) { // system files, up to 1.18 packed into jars of their own
                Object n = Kit.Json.get(l, "downloads", "classifiers", kind.replace("${arch}", "64"));
                if (n != null) {
                    Path to = inside(root, Kit.Json.str(n, "path"));
                    want(n, to);
                    natives.add(to);
                }
            }
            String[] p = name.split(":");
            if (classpath.containsKey(p[0] + ":" + p[1] + (p.length > 3 ? ":" + p[3] : ""))) continue; // Fabric's own comes first
            Object a = Kit.Json.get(l, "downloads", "artifact");
            Path to;
            if (a != null) {
                to = inside(root, Kit.Json.str(a, "path"));
                want(a, to);
            } else if (Kit.Json.get(l, "downloads") == null && p.length >= 3) { // the way Fabric writes it
                String path = p[0].replace('.', '/') + "/" + p[1] + "/" + p[2] + "/" + p[1] + "-" + p[2] + (p.length > 3 ? "-" + p[3] : "") + ".jar";
                String base = Kit.Json.str(l, "url");
                to = inside(root, path);
                wants.add(new Want((base == null ? "https://libraries.minecraft.net/" : base) + path, to, Kit.Json.str(l, "sha1"), size(l)));
            } else continue;
            classpath.put(p[0] + ":" + p[1] + (p.length > 3 ? ":" + p[3] : ""), to);
        }
    }

    private static long size(Object o) { return Kit.Json.get(o, "size") instanceof Number n ? n.longValue() : 0; }

    private void want(Object download, Path to) {
        if (download != null) wants.add(new Want(Kit.Json.str(download, "url"), to, Kit.Json.str(download, "sha1"), size(download)));
    }

    /** A place inside of a folder, whatever a list from the internet says. */
    private static Path inside(Path root, String path) {
        Path p = root.resolve(path).normalize();
        if (!p.startsWith(root)) throw new IllegalArgumentException("odd path: " + path);
        return p;
    }

    private static String plain(String name) {
        if (name == null || !name.matches("[\\w.\\- ]+")) throw new IllegalArgumentException("odd name: " + name);
        return name;
    }

    // ------------------------------------------------------------------ getting it

    /** Gets all files that are wanted and not there yet, many at a time. */
    private void fetch(String what, double from, double to) throws IOException, InterruptedException {
        List<Want> all = new ArrayList<>(new LinkedHashSet<>(wants));
        wants.clear();
        AtomicLong have = new AtomicLong();
        long total = Math.max(1, all.stream().mapToLong(w -> Math.max(20_000, w.size)).sum());
        Semaphore room = new Semaphore(20);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> jobs = new ArrayList<>();
            for (Want w : all) {
                jobs.add(pool.submit(() -> {
                    room.acquire();
                    try {
                        get(w);
                    } finally {
                        room.release();
                    }
                    tell.accept(what, from + (to - from) * have.addAndGet(Math.max(20_000, w.size)) / total);
                    return null;
                }));
            }
            for (Future<?> j : jobs) {
                try {
                    j.get();
                } catch (ExecutionException e) {
                    pool.shutdownNow();
                    if (e.getCause() instanceof IOException io) throw io;
                    throw new IOException(e.getCause());
                }
            }
        }
    }

    private static void get(Want w) throws IOException, InterruptedException {
        if (Files.exists(w.to) && (w.size == 0 || Files.size(w.to) == w.size) && (w.sha1 == null || w.to.toString().contains("objects") || Kit.hash(w.to, "SHA-1").equalsIgnoreCase(w.sha1))) return;
        for (int n = 1; ; n++) {
            try {
                Kit.download(w.url, w.to, w.sha1 == null ? null : "SHA-1", w.sha1, null);
                return;
            } catch (IOException e) {
                if (n == 4) throw e;
                Thread.sleep(700L * n);
            }
        }
    }

    /** Sounds, pictures and languages. Old versions want them under their real names; returns the folder with those. */
    private Path assets(Object list, Path root, String index) throws IOException, InterruptedException {
        Object o = Kit.Json.get(list, "objects");
        Map<?, ?> files = o instanceof Map<?, ?> m ? m : Map.of();
        String skip = System.getProperty("oxygen.fewassets"); // the automatic tests leave sounds out
        Map<String, Object> named = new LinkedHashMap<>();
        files.forEach((k, x) -> { if (skip == null || !k.toString().matches(skip)) named.put(k.toString(), x); });
        for (Object x : named.values()) {
            String h = Kit.Json.str(x, "hash");
            if (!h.matches("[0-9a-f]{40}")) throw new IOException("odd list of files");
            String path = h.substring(0, 2) + "/" + h;
            wants.add(new Want(ASSETS + path, root.resolve("objects").resolve(path), h, size(x)));
        }
        fetch("Getting sounds and pictures", 0.5, 0.97);
        boolean resources = Boolean.TRUE.equals(Kit.Json.get(list, "map_to_resources"));
        Path flat = resources ? Kit.MINECRAFT.resolve("resources") : root.resolve("virtual").resolve(plain(index));
        if (!resources && !Boolean.TRUE.equals(Kit.Json.get(list, "virtual"))) return root;
        for (Map.Entry<String, Object> e : named.entrySet()) {
            String h = Kit.Json.str(e.getValue(), "hash");
            Path to = inside(flat, e.getKey());
            if (Files.exists(to) && Files.size(to) == size(e.getValue())) continue;
            Files.createDirectories(to.getParent());
            Files.copy(root.resolve("objects").resolve(h.substring(0, 2)).resolve(h), to, StandardCopyOption.REPLACE_EXISTING);
        }
        return flat;
    }

    /** Up to 1.18 the game expects its system files unpacked in a folder. */
    private void unpack(Path to) throws IOException {
        Files.createDirectories(to);
        for (Path jar : natives) {
            try (ZipInputStream z = new ZipInputStream(Files.newInputStream(jar), StandardCharsets.UTF_8)) {
                for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                    String n = e.getName();
                    if (e.isDirectory() || n.startsWith("META-INF/") || !n.matches(".*\\.(dll|so|dylib|jnilib)")) continue;
                    byte[] b = z.readAllBytes();
                    Path f = inside(to, n.substring(n.lastIndexOf('/') + 1));
                    if (Files.exists(f) && Files.size(f) == b.length && Arrays.equals(Files.readAllBytes(f), b)) continue; // maybe in use by a running game
                    Files.write(f, b);
                }
            }
        }
    }

    // ------------------------------------------------------------------ Java

    /** The Java this version was made for, the same one the Minecraft Launcher uses. {@code bare} is for programs without a window. */
    private Path java(Object game, boolean bare) throws IOException, InterruptedException {
        String part = Kit.Json.str(game, "javaVersion", "component");
        if (part == null) part = "jre-legacy";
        boolean arm = ARCH.equals("aarch64");
        Object all = Kit.cached("runtimes", RUNTIMES);
        Object r = null;
        for (String os : Kit.WINDOWS ? arm ? List.of("windows-arm64", "windows-x64") : List.of("windows-x64") : List.of("linux")) {
            List<?> l = Kit.Json.list(all, os, part);
            if (!l.isEmpty()) {
                r = l.get(0);
                break;
            }
        }
        if (r == null) throw new IOException("Mojang has no Java for this version on this computer.");
        String sum = Kit.Json.str(r, "manifest", "sha1");
        Path root = Kit.HOME.resolve("runtime"), home = root.resolve(plain(part) + "-" + sum.substring(0, 10)), done = home.resolve(".complete");
        Path java = home.resolve("bin").resolve(!Kit.WINDOWS ? "java" : bare ? "java.exe" : "javaw.exe");
        if (Files.exists(done) && Files.exists(java)) return java;

        Path list = Kit.HOME.resolve("cache").resolve("runtime-" + part + ".json");
        get(new Want(Kit.Json.str(r, "manifest", "url"), list, sum, size(Kit.Json.get(r, "manifest"))));
        Object files = Kit.Json.get(Kit.Json.parse(Files.readString(list)), "files");
        if (!(files instanceof Map<?, ?> m)) throw new IOException("Mojang's list of Java files can't be read");
        List<Path> run = new ArrayList<>();
        Map<Path, String> links = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : m.entrySet()) {
            Path to = inside(home, e.getKey().toString());
            switch (String.valueOf(Kit.Json.str(e.getValue(), "type"))) {
                case "directory" -> Files.createDirectories(to);
                case "link" -> links.put(to, Kit.Json.str(e.getValue(), "target"));
                default -> {
                    want(Kit.Json.get(e.getValue(), "downloads", "raw"), to);
                    if (Boolean.TRUE.equals(Kit.Json.get(e.getValue(), "executable"))) run.add(to);
                }
            }
        }
        fetch("Getting Java for this version (only the first time)", 0.02, 0.25);
        if (!Kit.WINDOWS) for (Path p : run) p.toFile().setExecutable(true, false);
        for (Map.Entry<Path, String> e : links.entrySet()) if (!Files.exists(e.getKey(), LinkOption.NOFOLLOW_LINKS)) Files.createSymbolicLink(e.getKey(), Path.of(e.getValue()));
        Files.writeString(done, String.valueOf(Kit.Json.str(r, "version", "name")));
        // older ones of the same kind go; one that a running game still uses stays until next time
        try (Stream<Path> s = Files.list(root)) {
            for (Path p : s.toList()) if (p.getFileName().toString().startsWith(part + "-") && !p.equals(home)) remove(p);
        } catch (IOException ignored) { }
        return java;
    }

    private static void remove(Path folder) throws IOException {
        List<Path> all;
        try (Stream<Path> s = Files.walk(folder)) { all = new ArrayList<>(s.toList()); }
        Collections.reverse(all);
        for (Path p : all) Files.deleteIfExists(p);
    }
}
