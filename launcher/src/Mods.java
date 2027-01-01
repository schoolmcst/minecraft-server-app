// The mods of one version or one modpack: what is in its folder, switching them off and on, and getting new ones from Modrinth.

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

final class Mods {
    private Mods() { }

    private static final String OFF = ".disabled"; // other launchers use the same ending

    /** A mod in the folder. {@code ours} are the ones that OXYGEN puts there itself. */
    static final class Mod {
        Path file;
        String name, version = "", text = "", icon;
        final Set<String> ids = new HashSet<>();
        boolean on, ours;

        /** The name of the file as it is when the mod is on. */
        String plain() { return plain(file.getFileName().toString()); }

        static String plain(String n) { return n.endsWith(OFF) ? n.substring(0, n.length() - OFF.length()) : n; }
    }

    static List<Mod> in(Setup s) {
        List<Mod> out = new ArrayList<>();
        Path folder = s.mods();
        if (folder == null || !Files.isDirectory(folder)) return out;
        Set<String> ours = Prepare.ours(s);
        try (Stream<Path> all = Files.list(folder)) {
            for (Path p : all.filter(Files::isRegularFile).toList()) {
                String n = p.getFileName().toString();
                if (Mod.plain(n).endsWith(".jar")) out.add(read(p, ours.contains(Mod.plain(n))));
            }
        } catch (IOException ignored) { }
        out.sort(Comparator.comparing((Mod m) -> m.ours).thenComparing(m -> m.name.toLowerCase(Locale.ROOT)));
        return out;
    }

    /** How many are switched on, without those that OXYGEN has put there. */
    static int own(Setup s) {
        Set<String> ours = Prepare.ours(s);
        try (Stream<Path> all = Files.list(s.mods())) {
            return (int) all.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".jar") && !ours.contains(n)).count();
        } catch (IOException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ what a mod says about itself

    private static Mod read(Path p, boolean ours) {
        Mod m = new Mod();
        m.file = p;
        m.on = !p.toString().endsWith(OFF);
        m.ours = ours;
        m.name = m.plain().replaceAll("\\.jar$", "").replaceAll("[-_ ](mc|fabric|forge|neoforge)?[-_ ]?v?\\d.*$", "").replace('_', ' ').replace('-', ' ');
        try (ZipFile z = new ZipFile(p.toFile())) {
            String s;
            if ((s = text(z, "fabric.mod.json")) != null) fabric(m, p, Kit.Json.parse(s));
            else if ((s = text(z, "META-INF/neoforge.mods.toml")) != null || (s = text(z, "META-INF/mods.toml")) != null) forge(m, p, z, s);
            else if ((s = text(z, "mcmod.info")) != null) early(m, p, Kit.Json.parse(s));
        } catch (IOException | RuntimeException ignored) { } // then its file name has to do
        if (m.version.contains("$")) m.version = "";
        return m;
    }

    private static String text(ZipFile z, String name) throws IOException {
        ZipEntry e = z.getEntry(name);
        if (e == null) return null;
        try (InputStream in = z.getInputStream(e)) {
            return new String(in.readNBytes(1 << 20), StandardCharsets.UTF_8);
        }
    }

    private static void take(Mod m, Path p, String id, String name, String version, String text, String icon) {
        if (id != null) m.ids.add(id);
        if (name != null && !name.isBlank()) m.name = name.trim();
        if (version != null) m.version = version.trim();
        if (text != null) m.text = text.replaceAll("\\s+", " ").trim();
        if (icon != null && !icon.isBlank()) m.icon = "jar:" + p + "!" + icon.replaceAll("^(\\./|/)", "");
    }

    private static void fabric(Mod m, Path p, Object o) {
        Object icon = Kit.Json.get(o, "icon");
        if (icon instanceof Map<?, ?> sizes) { // the largest one
            Object best = null;
            int most = -1;
            for (Map.Entry<?, ?> e : sizes.entrySet()) {
                int n = Integer.parseInt(e.getKey().toString());
                if (n > most) best = e.getValue();
                most = Math.max(most, n);
            }
            icon = best;
        }
        take(m, p, Kit.Json.str(o, "id"), Kit.Json.str(o, "name"), Kit.Json.str(o, "version"), Kit.Json.str(o, "description"), icon == null ? null : icon.toString());
        for (Object x : Kit.Json.list(o, "provides")) m.ids.add(x.toString());
    }

    private static final Pattern VALUE = Pattern.compile("(?m)^\\s*(modId|displayName|version|logoFile|description)\\s*=\\s*(?:'''([\\s\\S]*?)'''|\"\"\"([\\s\\S]*?)\"\"\"|\"([^\"\\n]*)\"|'([^'\\n]*)')");

    /** Forge's files are TOML; of that only a few lines of the first mod in it matter. */
    private static void forge(Mod m, Path p, ZipFile z, String s) throws IOException {
        int a = s.indexOf("[[mods]]"), b = s.indexOf("[[dependencies");
        String top = a < 0 ? s : s.substring(0, a), mine = a < 0 ? "" : b > a ? s.substring(a, b) : s.substring(a);
        Map<String, String> v = new HashMap<>();
        for (String part : List.of(mine, top)) for (Matcher f = VALUE.matcher(part); f.find(); ) v.putIfAbsent(f.group(1), Stream.of(2, 3, 4, 5).map(f::group).filter(Objects::nonNull).findFirst().orElse(""));
        String version = v.get("version");
        if (version != null && version.contains("jarVersion")) {
            String mf = text(z, "META-INF/MANIFEST.MF");
            Matcher f = Pattern.compile("(?m)^Implementation-Version:\\s*(\\S+)").matcher(mf == null ? "" : mf);
            version = f.find() ? f.group(1) : "";
        }
        take(m, p, v.get("modId"), v.get("displayName"), version, v.get("description"), v.get("logoFile"));
    }

    private static void early(Mod m, Path p, Object o) {
        List<?> l = o instanceof List<?> x ? x : Kit.Json.list(o, "modList");
        if (!l.isEmpty()) take(m, p, Kit.Json.str(l.get(0), "modid"), Kit.Json.str(l.get(0), "name"), Kit.Json.str(l.get(0), "version"), Kit.Json.str(l.get(0), "description"), Kit.Json.str(l.get(0), "logoFile"));
    }

    /** With Forge and NeoForge: a mod that can't do without another one which isn't there, and the name of that; null when nothing is missing. */
    static Map.Entry<Mod, String> missing(List<Mod> all) {
        Map<Mod, Set<String>> needs = new LinkedHashMap<>();
        StringBuilder packed = new StringBuilder();
        Set<String> there = new HashSet<>(Set.of("minecraft", "forge", "neoforge", "java", "javafml", "fml"));
        for (Mod m : all) try (ZipFile z = new ZipFile(m.file.toFile())) {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry x = e.nextElement();
                if (x.getName().matches(TOML)) needs.put(m, blocks(new String(z.getInputStream(x).readNBytes(1 << 20), StandardCharsets.UTF_8), there));
                if (!x.getName().startsWith("META-INF/jarjar/") || !x.getName().endsWith(".jar")) continue;
                packed.append(x.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "")).append(' '); // a mod that is packed into it
                try (java.util.zip.ZipInputStream in = new java.util.zip.ZipInputStream(z.getInputStream(x))) {
                    for (ZipEntry y; (y = in.getNextEntry()) != null; ) if (y.getName().matches(TOML)) blocks(new String(in.readNBytes(1 << 20), StandardCharsets.UTF_8), there);
                } catch (IOException e2) { // then its name has to do
                    System.err.println(x.getName() + ": " + e2);
                }
            }
        } catch (IOException | RuntimeException e) {
            System.err.println(m.file + ": " + e);
            return null; // better say nothing than something wrong
        }
        for (Map.Entry<Mod, Set<String>> e : needs.entrySet()) for (String id : e.getValue())
            if (!there.contains(id) && !packed.toString().contains(id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""))) return Map.entry(e.getKey(), id);
        return null;
    }

    private static final String TOML = "META-INF/(neoforge\\.)?mods\\.toml";
    private static final Pattern ID = Pattern.compile("(?m)^\\s*modId\\s*=\\s*[\"']([\\w-]+)[\"']"), MUST = Pattern.compile("(?m)^\\s*mandatory\\s*=\\s*true"), MAY = Pattern.compile("(?mi)^\\s*(mandatory\\s*=\\s*false|type\\s*=\\s*[\"'](optional|incompatible|discouraged)|side\\s*=\\s*[\"']server)");

    /** Reads which mods are in such a file, and returns what they can't do without. */
    private static Set<String> blocks(String toml, Set<String> ids) {
        Set<String> needs = new LinkedHashSet<>();
        for (String b : toml.split("(?m)^\\s*\\[\\[")) {
            Matcher id = ID.matcher(b);
            if (!id.find()) continue;
            if (b.startsWith("mods")) ids.add(id.group(1));
            else if (b.startsWith("dependencies") && (MUST.matcher(b).find() || !b.contains("mandatory")) && !MAY.matcher(b).find()) needs.add(id.group(1));
        }
        return needs;
    }

    // ------------------------------------------------------------------ changing them

    static void turn(Mod m, boolean on) throws IOException {
        if (m.on == on) return;
        Path to = m.file.resolveSibling(on ? m.plain() : m.plain() + OFF);
        Files.move(m.file, to, StandardCopyOption.REPLACE_EXISTING);
        m.file = to;
        m.on = on;
    }

    static void remove(Setup s, Mod m) throws IOException {
        if (s.pack != null && s.pack.from == null) { // so that it doesn't come back
            s.pack.gone.add("mods/" + m.plain());
            s.pack.save();
        }
        Files.deleteIfExists(m.file);
    }

    /** A file of the player's own, dropped into the window. */
    static void add(Setup s, Path jar) throws IOException {
        Files.createDirectories(s.mods());
        Files.copy(jar, s.mods().resolve(jar.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
    }

    /** Which project at Modrinth each file is, by its checksum. */
    static Map<String, String> projects(Setup s) throws IOException, InterruptedException {
        Map<String, String> sums = new HashMap<>(), out = new HashMap<>();
        for (Mod m : in(s)) sums.put(Kit.hash(m.file, "SHA-1"), m.plain());
        Modrinth.known(sums.keySet()).forEach((sum, v) -> out.put(Kit.Json.str(v, "project_id"), sums.get(sum)));
        return out;
    }

    /** Gets a mod and what it needs. Returns the names of the files that are new. */
    static List<String> get(Setup s, String project, BiConsumer<String, Double> tell) throws IOException, InterruptedException {
        Map<String, String> have = projects(s);
        List<Modrinth.Need> needs = new ArrayList<>();
        Deque<String[]> todo = new ArrayDeque<>(List.<String[]>of(new String[]{project, null}));
        Set<String> seen = new HashSet<>(have.keySet());
        seen.remove(project);
        if (s.pack == null && s.loader.fabric()) seen.add(Speed.FABRIC_API); // that one always comes by itself
        while (!todo.isEmpty()) {
            String[] next = todo.remove();
            if (!seen.add(next[0]) || !next[0].equals(project) && Modrinth.inside(next[0], seen)) continue;
            Object v = next[1] != null ? Modrinth.version(next[1]) : Modrinth.best(Modrinth.versions(next[0], s.loader, s.game.id));
            Modrinth.Need n = v == null ? null : Modrinth.file(v);
            if (n == null) {
                if (next[0].equals(project)) throw new IOException("It isn't out for " + s.loader.label + " " + s.game.id + " yet.");
                throw new IOException("It needs another mod that isn't out for " + s.loader.label + " " + s.game.id + " yet.");
            }
            needs.add(n);
            Modrinth.needs(v).forEach((p, exact) -> todo.add(new String[]{p, exact}));
        }
        List<Kit.Get> wants = new ArrayList<>();
        for (Modrinth.Need n : needs) wants.add(new Kit.Get(n.url(), s.mods().resolve(n.name()), n.kind(), n.sum(), n.size()));
        Kit.fetch(wants, 6, d -> tell.accept("", d));
        String old = have.get(project); // an older version of the same mod goes
        if (old != null && !old.equals(needs.get(0).name())) for (String e : List.of("", OFF)) Files.deleteIfExists(s.mods().resolve(old + e));
        return needs.stream().map(Modrinth.Need::name).toList();
    }

    /** Files for which there is something newer: the file's name, then the new version. */
    static Map<String, Object> newer(Setup s) throws IOException, InterruptedException {
        Map<String, String> sums = new HashMap<>();
        for (Mod m : in(s)) if (!m.ours && m.on) sums.put(Kit.hash(m.file, "SHA-1"), m.plain());
        Map<String, Object> out = new HashMap<>();
        Map<String, Object> known = Modrinth.known(sums.keySet());
        Modrinth.newer(sums.keySet(), s.loader, s.game.id).forEach((sum, v) -> {
            Object now = known.get(sum);
            boolean fresher = now != null && String.valueOf(Kit.Json.str(v, "date_published")).compareTo(String.valueOf(Kit.Json.str(now, "date_published"))) > 0;
            boolean finished = "release".equals(Kit.Json.str(v, "version_type")) || !"release".equals(Kit.Json.str(now, "version_type")); // nobody gets a beta by surprise
            if (fresher && finished) out.put(sums.get(sum), v);
        });
        return out;
    }

    /** Puts a newer version in the place of a file. */
    static void renew(Setup s, String file, Object version) throws IOException, InterruptedException {
        Modrinth.Need n = Modrinth.file(version);
        if (n == null) return;
        Kit.download(n.url(), s.mods().resolve(n.name()), n.kind(), n.sum(), null);
        if (!n.name().equals(file)) Files.deleteIfExists(s.mods().resolve(file));
    }
}
