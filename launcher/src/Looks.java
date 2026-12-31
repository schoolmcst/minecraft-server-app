// Shaders and texture packs of what is chosen: which are there, which are on, and getting more from Modrinth. Iris (on Forge: Oculus) shows
// the shaders and reads its own small file on the start of the game; texture packs are in Minecraft's options.txt.

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.DoubleConsumer;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

final class Looks {
    private Looks() { }

    enum Kind {
        SHADER("shader", "iris", "shaderpacks"), TEXTURE("resourcepack", "minecraft", "resourcepacks");

        /** What Modrinth calls it, what its files have to be made for, and the folder that Minecraft looks into. */
        final String type, loader, folder;

        Kind(String type, String loader, String folder) {
            this.type = type;
            this.loader = loader;
            this.folder = folder;
        }
    }

    /** One that is in the folder already. */
    static final class Item {
        Path file;
        String name, project, picture;
        boolean on;
    }

    static Path folder(Setup s, Kind k) { return s.place().resolve(k.folder); }

    static List<Item> in(Setup s, Kind k) {
        List<Item> out = new ArrayList<>();
        Object known = known();
        Set<String> on = k == Kind.SHADER ? Set.of(Objects.requireNonNullElse(shader(s), "")) : textures(s);
        try (Stream<Path> l = Files.list(folder(s, k))) {
            for (Path p : l.toList()) {
                String n = p.getFileName().toString();
                boolean zip = n.toLowerCase(Locale.ROOT).endsWith(".zip"), folder = Files.isDirectory(p) && Files.exists(p.resolve(k == Kind.SHADER ? "shaders" : "pack.mcmeta"));
                if (!zip && !folder) continue;
                Item i = new Item();
                i.file = p;
                i.on = on.contains(n);
                i.project = Kit.Json.str(known, n, "project");
                i.name = Objects.requireNonNullElse(Kit.Json.str(known, n, "title"), nice(n));
                if (k == Kind.SHADER) i.name = brief(i.name);
                i.picture = Kit.Json.str(known, n, "picture");
                if (i.picture == null && k == Kind.TEXTURE) i.picture = folder ? p.resolve("pack.png").toString() : inside(p);
                out.add(i);
            }
        } catch (IOException ignored) { } // no folder yet
        out.sort(Comparator.comparing((Item i) -> !i.on).thenComparing(i -> i.name.toLowerCase(Locale.ROOT)));
        return out;
    }

    private static String nice(String file) { return file.replaceFirst("(?i)\\.zip$", "").replaceAll("§.", "").replaceAll("(?<=\\D)[_-]+|[_-]+(?=\\D)", " ").replaceAll("(?<=[a-z])(?=[A-Z])", " ").trim(); }

    private static String inside(Path zip) {
        try (ZipFile z = new ZipFile(zip.toFile())) {
            return z.getEntry("pack.png") == null ? null : "jar:" + zip + "!pack.png";
        } catch (IOException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ on and off

    private static Path iris(Setup s) { return s.place().resolve("config").resolve(s.loader == Loader.FORGE ? "oculus.properties" : "iris.properties"); }

    /** The file of the shader that is on; null for none. */
    static String shader(Setup s) {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(iris(s))) {
            p.load(in);
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
        String n = p.getProperty("shaderPack", "");
        return n.isEmpty() || "false".equals(p.getProperty("enableShaders")) || !Files.exists(folder(s, Kind.SHADER).resolve(n)) ? null : n;
    }

    /** Its name for people. */
    static String shaderName(Setup s) {
        String n = shader(s), t = n == null ? null : Kit.Json.str(known(), n, "title");
        return n == null ? null : t != null ? brief(t) : nice(n);
    }

    /** "Complementary Shaders - Reimagined" is long, and everything on that page is a shader. */
    static String brief(String title) {
        String s = title.replaceAll("(?i)\\s*\\bshaders?\\b\\s*-?\\s*", " ").trim();
        return s.isEmpty() ? title : s;
    }

    private static void shader(Setup s, String file) throws IOException {
        Path f = iris(s);
        Properties p = new Properties();
        if (Files.exists(f)) try (InputStream in = Files.newInputStream(f)) {
            p.load(in);
        } catch (IllegalArgumentException ignored) { }
        if (file != null) p.setProperty("shaderPack", file);
        p.setProperty("enableShaders", String.valueOf(file != null));
        Files.createDirectories(f.getParent());
        try (var out = Files.newOutputStream(f)) {
            p.store(out, null);
        }
    }

    private static final String LIST = "resourcePacks:", OLD = "incompatibleResourcePacks:";

    private static List<String> list(List<String> lines, String key) {
        List<String> out = new ArrayList<>();
        for (String l : lines) if (l.startsWith(key)) try {
            for (Object o : Kit.Json.parse(l.substring(key.length())) instanceof List<?> x ? x : List.of()) out.add(o.toString());
        } catch (IOException ignored) { }
        return out;
    }

    /** The files of the texture packs that are on. */
    private static Set<String> textures(Setup s) {
        Set<String> out = new HashSet<>();
        try {
            for (String n : list(Files.readAllLines(s.place().resolve("options.txt")), LIST)) out.add(n.replaceFirst("^file/", ""));
        } catch (IOException | java.io.UncheckedIOException ignored) { }
        return out;
    }

    /** Whether a texture pack says that it is made for this Minecraft. It can name one number, or from which to which. */
    static boolean fits(Path pack, String mc) {
        int game = Numbers.textures(mc);
        if (game < 0) return true;
        try {
            byte[] b;
            if (Files.isDirectory(pack)) b = Files.readAllBytes(pack.resolve("pack.mcmeta"));
            else try (ZipFile z = new ZipFile(pack.toFile()); InputStream in = z.getInputStream(z.getEntry("pack.mcmeta"))) {
                b = in.readAllBytes();
            }
            Object p = Kit.Json.get(Kit.Json.parse(new String(b, StandardCharsets.UTF_8).replace("\ufeff", "")), "pack"), many = Kit.Json.get(p, "supported_formats");
            int from = first(Kit.Json.get(p, "min_format")), to = first(Kit.Json.get(p, "max_format"));
            if (from < 0 && many != null) {
                from = many instanceof Map<?, ?> m ? first(m.get("min_inclusive")) : first(many);
                to = many instanceof Map<?, ?> m ? first(m.get("max_inclusive")) : many instanceof List<?> l && l.size() > 1 ? first(l.get(1)) : from;
            }
            if (from < 0) from = to = first(Kit.Json.get(p, "pack_format"));
            return from <= game && game <= Math.max(from, to);
        } catch (IOException | RuntimeException e) {
            return true;
        }
    }

    private static int first(Object o) { return o instanceof Number n ? n.intValue() : o instanceof List<?> l && !l.isEmpty() ? first(l.get(0)) : -1; }

    /**
     * The last one in Minecraft's list lies on top of the others. Packs that aren't made for this version are only loaded when they are in a
     * second list, too; one that is made for it must not be in there, or the game leaves it out the first time.
     */
    private static void texture(Setup s, String file, boolean on) throws IOException {
        if (s.apart() && s.pack == null) Prepare.borrow(s.place(), s.game.id);
        Path f = s.place().resolve("options.txt");
        List<String> lines = new ArrayList<>(Files.exists(f) ? Files.readAllLines(f) : List.of());
        String name = Kit.compare(s.game.id, "1.13") >= 0 ? "file/" + file : file;
        for (String key : List.of(LIST, OLD)) {
            List<String> now = list(lines, key);
            now.remove(name);
            if (on && (key.equals(LIST) || !fits(folder(s, Kind.TEXTURE).resolve(file), s.game.id))) now.add(name);
            String line = key + "[" + String.join(",", now.stream().map(Kit.Json::q).toList()) + "]";
            boolean there = false;
            for (int i = 0; i < lines.size(); i++) if (lines.get(i).startsWith(key)) {
                lines.set(i, line);
                there = true;
            }
            if (!there) lines.add(line);
        }
        Files.createDirectories(f.getParent());
        Path tmp = f.resolveSibling("options.txt.oxygen.tmp");
        Files.write(tmp, lines);
        Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Only one shader can be on; of texture packs as many as somebody likes. */
    static void turn(Setup s, Kind k, String file, boolean on) throws IOException {
        if (k == Kind.SHADER) shader(s, on ? file : null);
        else texture(s, file, on);
    }

    static void remove(Setup s, Kind k, Item i) throws IOException {
        if (i.on) turn(s, k, i.file.getFileName().toString(), false);
        try {
            if (java.awt.Desktop.getDesktop().moveToTrash(i.file.toFile())) return;
        } catch (RuntimeException ignored) { }
        throw new IOException("It couldn't be moved to the recycle bin.");
    }

    /** Whether there is something that shows shaders with this. Without internet nobody knows, so then it says yes. */
    static boolean able(Setup s) throws InterruptedException {
        if (s.mods() == null) return false;
        if (s.pack != null) return Mods.in(s).stream().anyMatch(m -> m.on && (m.ids.contains("iris") || m.ids.contains("oculus") || m.ids.contains("angelica") || m.plain().toLowerCase(Locale.ROOT).contains("optifine")));
        try {
            return !Modrinth.versions(s.loader == Loader.FORGE ? "oculus" : "iris", s.loader, s.game.id).isEmpty();
        } catch (IOException e) {
            return true;
        }
    }

    // ------------------------------------------------------------------ getting more

    /** The newest file for this Minecraft goes into the folder, and it is switched on. */
    static void get(Setup s, Kind k, Modrinth.Hit h, DoubleConsumer share) throws IOException, InterruptedException {
        Modrinth.Need n = Modrinth.file(Modrinth.best(Modrinth.versions(h.id(), k.loader, s.game.id)));
        if (n == null) throw new IOException(h.title() + " isn't out for Minecraft " + s.game.id + ".");
        Files.createDirectories(folder(s, k));
        long[] got = {0};
        Kit.download(n.url(), folder(s, k).resolve(n.name()), n.kind(), n.sum(), b -> share.accept(Math.min(1, (got[0] += b) / (double) Math.max(1, n.size()))));
        for (Item i : in(s, k)) if (h.id().equals(i.project) && !i.file.getFileName().toString().equals(n.name())) { // the one before it
            if (i.on) turn(s, k, i.file.getFileName().toString(), false);
            Files.deleteIfExists(i.file);
        }
        remember(n.name(), h.id(), h.title(), h.picture() != null ? h.picture() : h.icon());
        turn(s, k, n.name(), true);
    }

    private static final Path KNOWN = Kit.HOME.resolve("looks.json");
    private static Object all;

    /** Names and pictures of the files that came from Modrinth. */
    private static synchronized Object known() {
        if (all == null) try {
            all = Kit.Json.parse(Files.readString(KNOWN));
        } catch (IOException e) {
            all = new LinkedHashMap<String, Object>();
        }
        return all;
    }

    @SuppressWarnings("unchecked")
    private static synchronized void remember(String file, String project, String title, String picture) throws IOException {
        Map<String, Object> m = known() instanceof Map<?, ?> x ? (Map<String, Object>) x : new LinkedHashMap<>(), one = new LinkedHashMap<>();
        one.put("project", project);
        one.put("title", title);
        if (picture != null) one.put("picture", picture);
        m.put(file, one);
        all = m;
        Files.createDirectories(KNOWN.getParent());
        Files.writeString(KNOWN, Kit.Json.write(m, ""), StandardCharsets.UTF_8);
    }

    /** Asks Modrinth what the files are that the player had before. Returns whether something new came out. */
    static boolean learn(Setup s, Kind k) throws IOException, InterruptedException {
        Map<String, String> sums = new HashMap<>();
        for (Item i : in(s, k)) if (i.project == null && Files.isRegularFile(i.file)) sums.put(Kit.hash(i.file, "SHA-1"), i.file.getFileName().toString());
        Map<String, String> projects = new HashMap<>(); // file, project
        Modrinth.known(sums.keySet()).forEach((sum, v) -> projects.put(sums.get(sum), Kit.Json.str(v, "project_id")));
        Map<String, Object> about = Modrinth.projects(new HashSet<>(projects.values()));
        boolean any = false;
        for (Map.Entry<String, String> e : projects.entrySet()) {
            Object p = about.get(e.getValue());
            if (p == null) continue;
            String picture = null;
            for (Object g : Kit.Json.list(p, "gallery")) if (picture == null || Boolean.TRUE.equals(Kit.Json.get(g, "featured"))) picture = Kit.Json.str(g, "url");
            remember(e.getKey(), e.getValue(), Kit.Json.str(p, "title"), picture != null ? picture : Kit.Json.str(p, "icon_url"));
            any = true;
        }
        return any;
    }
}
