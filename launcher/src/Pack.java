// A modpack: mods that somebody chose to go together, with worlds and settings of its own. OXYGEN gets them from Modrinth and keeps
// them in .minecraft/oxygen-packs. Packs that the CurseForge app or Prism Launcher have on this computer can be played, too. Those stay
// where they are and as they are.

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class Pack {
    static final Path HOME = Kit.MINECRAFT.resolve("oxygen-packs");
    private static final String FILE = "oxygen-pack.json";
    /** Where files of a pack may come from; Modrinth has the same list. */
    private static final Set<String> HOSTS = System.getProperty("oxygen.modrinth") != null ? Set.of("localhost") : Set.of("cdn.modrinth.com", "github.com", "raw.githubusercontent.com", "gitlab.com");

    /** Whether a file may be downloaded from there. */
    static boolean known(String url) {
        try {
            return url != null && HOSTS.contains(String.valueOf(java.net.URI.create(url).getHost()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    String id, name, mc, build, icon;
    Loader loader = Loader.FABRIC;
    Path folder;
    String from;                     // which app it belongs to; null for OXYGEN's own
    String project, version, number; // at Modrinth: the pack, and which version of it
    int mods;
    long played;                     // when it was played last
    private String have;             // the version that is on this computer already
    private final Map<String, Long> files = new LinkedHashMap<>(); // what was downloaded, with its size
    private final Map<String, String> settled = new HashMap<>();   // the pack's own settings files, with their checksums as they came
    final Set<String> gone = new HashSet<>();                      // files of it that the player threw out

    /** One that somebody just picked at Modrinth. It is downloaded when Play is pressed. */
    static Pack of(Modrinth.Hit h, Object version) throws IOException {
        Pack p = new Pack();
        p.id = h.slug().replaceAll("[^A-Za-z0-9_-]", "");
        if (p.id.isEmpty()) p.id = h.id();
        p.folder = HOME.resolve(p.id);
        Pack old = read(p.folder);
        if (old != null) return old;
        p.name = h.title();
        p.icon = h.icon();
        p.project = h.id();
        p.take(version);
        p.save();
        return p;
    }

    /** One from a file on this computer. The file is kept, because its settings are in there. */
    static Pack local(Path file, Object index) throws IOException {
        Pack p = new Pack();
        p.name = Kit.Json.str(index, "name");
        if (p.name == null || p.name.isBlank()) p.name = file.getFileName().toString().replaceFirst("(?i)\\.mrpack$", "");
        String id = p.name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        p.id = "file-" + (id.isEmpty() ? Integer.toHexString(p.name.hashCode()) : id);
        p.folder = HOME.resolve(p.id);
        p.number = Kit.Json.str(index, "versionId");
        p.needs(Kit.Json.get(index, "dependencies"));
        for (Object f : Kit.Json.list(index, "files")) if (String.valueOf(Kit.Json.str(f, "path")).startsWith("mods/")) p.mods++;
        Pack old = read(p.folder);
        if (old != null) {
            old.number = p.number;
            old.mods = p.mods;
            p = old;
        }
        p.version = Kit.hash(file, "SHA-1");
        Files.createDirectories(p.folder);
        Files.copy(file, p.folder.resolve(KEPT), StandardCopyOption.REPLACE_EXISTING);
        p.save();
        return p;
    }

    private static final String KEPT = "oxygen-pack.mrpack";

    /** From now on it is this version of the pack. */
    void take(Object v) {
        version = Kit.Json.str(v, "id");
        number = Kit.Json.str(v, "version_number");
        List<?> games = Kit.Json.list(v, "game_versions");
        if (!games.isEmpty()) mc = games.get(games.size() - 1).toString();
        for (Object l : Kit.Json.list(v, "loaders")) loader = Loader.of(l.toString(), loader);
        mods = count(v);
    }

    /** How many mods are in a version of a pack. */
    static int count(Object version) {
        int n = 0;
        for (Object d : Kit.Json.list(version, "dependencies")) if ("embedded".equals(Kit.Json.str(d, "dependency_type"))) n++;
        return n;
    }

    /** Its name in the Minecraft Launcher: only plain letters, so that it can be found there again. */
    String plain() {
        String s = name.replaceAll("[^A-Za-z0-9 .+'&!_-]", " ").replaceAll("\\s+", " ").trim();
        return s.length() < 2 ? id : s.length() > 40 ? s.substring(0, 40).trim() : s;
    }

    /** Whether it has been downloaded, maybe in an older version. */
    boolean ready() { return from != null || have != null; }

    // ------------------------------------------------------------------ keeping it

    @SuppressWarnings("unchecked")
    private static Pack read(Path folder) {
        try {
            Object o = Kit.Json.parse(Files.readString(folder.resolve(FILE)));
            Pack p = new Pack();
            p.folder = folder;
            p.id = folder.getFileName().toString();
            p.name = Kit.Json.str(o, "name");
            p.mc = Kit.Json.str(o, "minecraft");
            p.loader = Loader.of(Kit.Json.str(o, "loader"), Loader.VANILLA);
            p.build = Kit.Json.str(o, "build");
            p.icon = Kit.Json.str(o, "icon");
            p.project = Kit.Json.str(o, "project");
            p.version = Kit.Json.str(o, "version");
            p.number = Kit.Json.str(o, "number");
            p.mods = Kit.Json.get(o, "mods") instanceof Number n ? n.intValue() : 0;
            p.played = Kit.Json.get(o, "played") instanceof Number n ? n.longValue() : 0;
            p.have = Kit.Json.str(o, "have");
            if (Kit.Json.get(o, "files") instanceof Map<?, ?> m) m.forEach((k, v) -> p.files.put(k.toString(), ((Number) v).longValue()));
            if (Kit.Json.get(o, "settings") instanceof Map<?, ?> m) p.settled.putAll((Map<String, String>) m);
            for (Object g : Kit.Json.list(o, "gone")) p.gone.add(g.toString());
            return p.name == null || p.mc == null ? null : p;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    void save() throws IOException {
        if (from != null) return;
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("name", name);
        o.put("minecraft", mc);
        o.put("loader", loader.id());
        o.put("build", build);
        o.put("icon", icon);
        o.put("project", project);
        o.put("version", version);
        o.put("number", number);
        o.put("mods", mods);
        o.put("played", played);
        o.put("have", have);
        o.put("files", files);
        o.put("settings", settled);
        o.put("gone", new ArrayList<>(gone));
        Files.createDirectories(folder);
        Files.writeString(folder.resolve(FILE), Kit.Json.write(o, ""));
    }

    /** All packs on this computer, the one played last first. */
    static List<Pack> all() {
        List<Pack> out = new ArrayList<>();
        for (Path p : folders(HOME)) {
            Pack k = read(p);
            if (k != null) out.add(k);
        }
        for (Path home : curseforge()) for (Path p : folders(home)) {
            Pack k = curseforge(p);
            if (k != null) out.add(k);
        }
        for (Path home : prism()) for (Path p : folders(home)) {
            Pack k = prism(p);
            if (k != null) out.add(k);
        }
        for (Pack p : out) if (p.from != null) p.played = Long.parseLong(Kit.get("played." + p.id, "0"));
        out.sort(Comparator.comparingLong((Pack p) -> -p.played));
        return out;
    }

    static Pack find(String id) {
        for (Pack p : all()) if (p.id.equals(id)) return p;
        return null;
    }

    void playedNow() throws IOException {
        played = System.currentTimeMillis();
        if (from != null) Kit.set("played." + id, String.valueOf(played));
        else save();
    }

    private static List<Path> folders(Path home) {
        if (!Files.isDirectory(home)) return List.of();
        try (Stream<Path> s = Files.list(home)) {
            return s.filter(Files::isDirectory).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** Into the bin if there is one, so that nobody loses a world by a wrong click. */
    void delete() throws IOException {
        if (from != null) throw new IOException("It belongs to " + from + ". Delete it there.");
        try {
            if (java.awt.Desktop.getDesktop().moveToTrash(folder.toFile())) return;
        } catch (RuntimeException ignored) { } // no bin on this system
        Loaders.remove(folder);
    }

    // ------------------------------------------------------------------ getting it

    /** Gets everything that is missing. {@code tell} hears how far it is, from 0 to 1. */
    void install(BiConsumer<String, Double> tell) throws IOException, InterruptedException {
        if (from != null || version.equals(have) && complete()) return;
        tell.accept("Getting " + name, 0.01);
        Path mr = folder.resolve(KEPT);
        if (project != null) {
            Modrinth.Need file = Modrinth.file(Modrinth.version(version));
            if (file == null) throw new IOException(name + " has no file to download.");
            mr = Kit.HOME.resolve("cache").resolve("packs").resolve(id + ".mrpack");
            long[] got = {0};
            Kit.download(file.url(), mr, file.kind(), file.sum(), b -> tell.accept("Getting " + name, 0.01 + 0.09 * Math.min(1, (got[0] += b) / (double) file.size())));
        }
        try (ZipFile z = new ZipFile(mr.toFile())) {
            Object index = Kit.Json.parse(text(z, "modrinth.index.json"));
            needs(Kit.Json.get(index, "dependencies"));
            Map<String, Long> now = new LinkedHashMap<>();
            List<Kit.Get> wants = new ArrayList<>();
            for (Object f : Kit.Json.list(index, "files")) {
                if ("unsupported".equals(Kit.Json.str(f, "env", "client"))) continue;
                String path = Kit.Json.str(f, "path").replace('\\', '/');
                long size = Kit.Json.get(f, "fileSize") instanceof Number n ? n.longValue() : 0;
                List<?> places = Kit.Json.list(f, "downloads");
                if (places.isEmpty() || !known(places.get(0).toString())) throw new IOException(path + " comes from a place that OXYGEN doesn't know.");
                now.put(path, size);
                if (!gone.contains(path) && !Files.exists(inside(path + ".disabled"))) wants.add(new Kit.Get(places.get(0).toString(), inside(path), "SHA-512", Kit.Json.str(f, "hashes", "sha512"), size));
            }
            for (String old : files.keySet()) if (!now.containsKey(old)) { // from the version before
                Files.deleteIfExists(inside(old));
                Files.deleteIfExists(inside(old + ".disabled"));
            }
            Kit.fetch(wants, 16, d -> tell.accept("Getting the " + (now.size() > 1 ? now.size() + " " : "") + "files of " + name, 0.1 + 0.85 * d));
            files.clear();
            files.putAll(now);
            unpack(z);
        }
        Prepare.borrow(folder, mc); // the first time it gets the player's own keys, volume and servers, unless it brings some
        have = version;
        save();
        if (project != null) Files.deleteIfExists(mr);
        tell.accept(name + " is ready", 1.0);
    }

    private void needs(Object o) throws IOException {
        if (Kit.Json.str(o, "minecraft") == null) throw new IOException(name + " doesn't say which Minecraft it is for.");
        mc = Kit.Json.str(o, "minecraft");
        loader = Loader.VANILLA;
        for (Loader l : new Loader[]{Loader.FABRIC, Loader.QUILT, Loader.FORGE, Loader.NEOFORGE}) {
            String b = Kit.Json.str(o, l == Loader.FABRIC || l == Loader.QUILT ? l.id() + "-loader" : l.id());
            if (b == null) continue;
            loader = l;
            build = b;
        }
    }

    private boolean complete() throws IOException {
        for (Map.Entry<String, Long> f : files.entrySet()) {
            Path p = inside(f.getKey());
            if (!gone.contains(f.getKey()) && !Files.exists(inside(f.getKey() + ".disabled")) && !(Files.exists(p) && (f.getValue() == 0 || Files.size(p) == f.getValue()))) return false;
        }
        return true;
    }

    private Path inside(String path) throws IOException {
        Path p;
        try {
            p = folder.resolve(path).normalize();
        } catch (InvalidPathException e) {
            throw new IOException(name + " has a file with an odd name: " + path);
        }
        if (!p.startsWith(folder) || p.equals(folder)) throw new IOException(name + " has a file with an odd name: " + path);
        return p;
    }

    /** The pack's own settings, and mods that aren't at Modrinth. What the player has changed since then stays. */
    private void unpack(ZipFile z) throws IOException {
        Map<String, ZipEntry> now = new LinkedHashMap<>();
        for (String top : List.of("overrides/", "client-overrides/"))
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry x = e.nextElement();
                String n = x.getName().replace('\\', '/');
                if (n.startsWith(top) && !x.isDirectory() && n.length() > top.length()) now.put(n.substring(top.length()), x);
            }
        for (String old : List.copyOf(settled.keySet())) if (!now.containsKey(old)) { // from the version before
            Path p = inside(old);
            if (Files.exists(p) && Kit.hash(p, "SHA-1").equals(settled.get(old))) Files.delete(p);
            settled.remove(old);
        }
        for (Map.Entry<String, ZipEntry> e : now.entrySet()) {
            String rel = e.getKey();
            Path to = inside(rel);
            if (gone.contains(rel) || Files.exists(inside(rel + ".disabled"))) continue;
            if (have != null && Files.exists(to) && !Kit.hash(to, "SHA-1").equals(settled.get(rel))) continue;
            Files.createDirectories(to.getParent());
            try (InputStream in = z.getInputStream(e.getValue())) {
                Files.copy(in, to, StandardCopyOption.REPLACE_EXISTING);
            }
            settled.put(rel, Kit.hash(to, "SHA-1"));
        }
    }

    private static String text(ZipFile z, String name) throws IOException {
        ZipEntry e = z.getEntry(name);
        if (e == null) throw new IOException("This isn't a modpack from Modrinth.");
        try (InputStream in = z.getInputStream(e)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    // ------------------------------------------------------------------ packs of other apps

    private static Path user(String... at) {
        Path p = Path.of(System.getProperty("oxygen.user", System.getProperty("user.home")));
        for (String s : at) p = p.resolve(s);
        return p;
    }

    private static Path data(String name) {
        String a = System.getProperty("oxygen.user") != null ? null : System.getenv("APPDATA");
        return a != null ? Path.of(a, name) : Kit.MAC ? user("Library", "Application Support", name) : Kit.WINDOWS ? user("AppData", "Roaming", name) : user(".local", "share", name);
    }

    /** The folders in which the CurseForge app keeps its packs: the usual one, and one that the player chose there. */
    private static Set<Path> curseforge() {
        Set<Path> out = new LinkedHashSet<>();
        out.add(Kit.WINDOWS ? user("curseforge", "minecraft", "Instances") : user("Documents", "curseforge", "minecraft", "Instances"));
        try (Stream<Path> s = Files.list(data("CurseForge"))) {
            for (Path f : s.filter(p -> p.toString().endsWith(".json") && p.toFile().length() < 4 << 20).toList()) {
                Matcher m = Pattern.compile("minecraftRoot\\\\*\"\\s*:\\s*\\\\*\"(.*?)\\\\*\"").matcher(Files.readString(f));
                while (m.find()) out.add(Path.of(m.group(1).replaceAll("\\\\+", "/"), "Instances"));
            }
        } catch (IOException | RuntimeException ignored) { } // it isn't installed
        return out;
    }

    /** What was in such a file when it was read last, and its date. With many mods it is very large. */
    private record Seen(long date, Map<String, String> told) { }

    private static final Map<Path, Seen> SEEN = new java.util.concurrent.ConcurrentHashMap<>();

    private static Pack curseforge(Path folder) {
        try {
            Path f = folder.resolve("minecraftinstance.json");
            long date = Files.getLastModifiedTime(f).toMillis();
            Seen s = SEEN.get(f);
            if (s == null || s.date != date) SEEN.put(f, s = new Seen(date, Kit.Json.pick(f, Set.of("name", "gameVersion", "profileImagePath", "baseModLoader.name", "installedModpack.thumbnailUrl"))));
            Map<String, String> o = s.told;
            Pack p = foreign(folder, folder, "CurseForge", "cf-", o.get("name"));
            p.mc = o.get("gameVersion");
            p.loaded(o.get("baseModLoader.name"));
            String own = o.get("profileImagePath");
            if (own != null && !own.isBlank() && Files.isRegularFile(Path.of(own))) p.icon = own;
            else p.icon = o.get("installedModpack.thumbnailUrl");
            return p.mc == null ? null : p;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** CurseForge calls it forge-47.4.0, neoforge-21.1.90 or fabric-0.16.9-1.21.1. */
    private void loaded(String s) {
        loader = Loader.VANILLA;
        if (s == null) return;
        int i = s.indexOf('-');
        loader = Loader.of(i < 0 ? s : s.substring(0, i), Loader.VANILLA);
        build = i < 0 ? null : s.substring(i + 1);
        if (build != null && loader.fabric() && build.endsWith("-" + mc)) build = build.substring(0, build.length() - mc.length() - 1);
    }

    private static List<Path> prism() { return List.of(data("PrismLauncher").resolve("instances")); }

    private static Pack prism(Path folder) {
        try {
            Path game = Files.isDirectory(folder.resolve("minecraft")) ? folder.resolve("minecraft") : folder.resolve(".minecraft");
            Object o = Kit.Json.parse(Files.readString(folder.resolve("mmc-pack.json")));
            Matcher m = Pattern.compile("(?m)^name=(.*)$").matcher(Files.readString(folder.resolve("instance.cfg")));
            Pack p = foreign(folder, game, "Prism Launcher", "prism-", m.find() ? m.group(1).trim() : null);
            p.loader = Loader.VANILLA;
            for (Object c : Kit.Json.list(o, "components")) {
                String v = Kit.Json.str(c, "version"), uid = String.valueOf(Kit.Json.str(c, "uid"));
                if (uid.equals("net.minecraft")) p.mc = v;
                Loader l = switch (uid) {
                    case "net.fabricmc.fabric-loader" -> Loader.FABRIC;
                    case "org.quiltmc.quilt-loader" -> Loader.QUILT;
                    case "net.minecraftforge" -> Loader.FORGE;
                    case "net.neoforged" -> Loader.NEOFORGE;
                    default -> null;
                };
                if (l == null) continue;
                p.loader = l;
                p.build = v;
            }
            Path icon = game.resolve("icon.png");
            if (Files.exists(icon)) p.icon = icon.toString();
            return p.mc == null || !Files.isDirectory(game) ? null : p;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static Pack foreign(Path at, Path game, String app, String start, String name) {
        Pack p = new Pack();
        p.from = app;
        p.folder = game;
        String f = at.getFileName().toString();
        p.name = name == null || name.isBlank() ? f : name;
        p.id = start + f.replaceAll("[^A-Za-z0-9_-]", "") + "-" + Integer.toHexString(at.toString().hashCode());
        p.mods = jars(game.resolve("mods"));
        return p;
    }

    static int jars(Path mods) {
        try (Stream<Path> s = Files.list(mods)) {
            return (int) s.filter(f -> f.toString().endsWith(".jar")).count();
        } catch (IOException e) {
            return 0;
        }
    }
}
