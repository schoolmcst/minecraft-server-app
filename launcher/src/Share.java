// All mods of what is chosen, in one small file for a friend, and such a file back into the mods. It is a normal modpack file with one more
// file in it, so other launchers can open it too. Mods from Modrinth are only named in it, the others are inside.

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiFunction;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

final class Share {
    private Share() { }

    static final String MARK = "oxygen.json";

    /** Where people find a file again. */
    private static Path desk() {
        Path home = Paths.get(System.getProperty("user.home"));
        try {
            Path d = javax.swing.filechooser.FileSystemView.getFileSystemView().getHomeDirectory().toPath(); // on Windows that is the desktop, wherever it is
            if (!d.equals(home) && Files.isWritable(d)) return d;
        } catch (RuntimeException ignored) { }
        for (String s : List.of("Desktop", "Downloads")) if (Files.isDirectory(home.resolve(s))) return home.resolve(s);
        return home;
    }

    /** Writes the file and says where it is. */
    static Path pack(Setup s) throws IOException, InterruptedException {
        Map<String, Mods.Mod> sums = new LinkedHashMap<>();
        for (Mods.Mod m : Mods.in(s)) if (m.on && !m.ours) sums.put(Kit.hash(m.file, "SHA-1"), m);
        if (sums.isEmpty()) throw new IOException("There are no mods of your own to share yet.");
        Map<String, Object> known = Modrinth.known(sums.keySet()), projects = new LinkedHashMap<>();
        List<Object> files = new ArrayList<>();
        List<Mods.Mod> rest = new ArrayList<>();
        for (Map.Entry<String, Mods.Mod> e : sums.entrySet()) {
            Mods.Mod m = e.getValue();
            Object v = known.get(e.getKey()), file = null;
            for (Object f : Kit.Json.list(v, "files")) if (e.getKey().equalsIgnoreCase(Kit.Json.str(f, "hashes", "sha1"))) file = f;
            if (file == null || !Pack.known(Kit.Json.str(file, "url"))) {
                rest.add(m);
                continue;
            }
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("path", "mods/" + m.plain());
            o.put("hashes", Map.of("sha1", e.getKey(), "sha512", Kit.hash(m.file, "SHA-512")));
            o.put("downloads", List.of(Kit.Json.str(file, "url")));
            o.put("fileSize", Files.size(m.file));
            files.add(o);
            projects.put(m.plain(), Kit.Json.str(v, "project_id"));
        }
        String build = s.loader.fabric() ? Prepare.loader(s) : s.build(), name = "Mods for " + (s.loader.fabric() ? "" : s.loader.label + " ") + s.game.id;
        Map<String, Object> index = new LinkedHashMap<>(), needs = new LinkedHashMap<>(), own = new LinkedHashMap<>();
        needs.put("minecraft", s.game.id);
        needs.put(s.loader.fabric() ? "fabric-loader" : s.loader.id(), build);
        index.put("formatVersion", 1);
        index.put("game", "minecraft");
        index.put("versionId", "1");
        index.put("name", name);
        index.put("files", files);
        index.put("dependencies", needs);
        own.put("loader", s.loader.id());
        own.put("game", s.game.id);
        own.put("projects", projects);
        Path to = desk().resolve(name + ".mrpack"), tmp = Files.createTempFile(to.getParent(), "oxygen", ".tmp");
        try {
            try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(tmp))) {
                for (Map.Entry<String, Object> e : Map.of("modrinth.index.json", (Object) index, MARK, own).entrySet()) {
                    z.putNextEntry(new ZipEntry(e.getKey()));
                    z.write(Kit.Json.write(e.getValue(), "").getBytes(StandardCharsets.UTF_8));
                }
                for (Mods.Mod m : rest) {
                    z.putNextEntry(new ZipEntry("overrides/mods/" + m.plain()));
                    Files.copy(m.file, z);
                }
            }
            Files.move(tmp, to, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
        return to;
    }

    /** What a friend's file was for, and how many of its mods are new. */
    record Got(Setup setup, int mods) { }

    /** Puts the mods of a friend's file to the others. Null if this isn't one, or if it is for something that can't be played here. */
    static Got take(Path f, BiFunction<Loader, String, Setup> find) throws IOException, InterruptedException {
        try (ZipFile z = new ZipFile(f.toFile())) {
            if (z.getEntry(MARK) == null) return null;
            Object own = json(z, MARK), index = json(z, "modrinth.index.json");
            Setup s = find.apply(Loader.of(Kit.Json.str(own, "loader"), Loader.FABRIC), Kit.Json.str(own, "game"));
            if (s == null || s.mods() == null) return null;
            Files.createDirectories(s.mods());
            Map<String, String> have = new HashMap<>(); // the project, and its file here
            try {
                have.putAll(Mods.projects(s));
            } catch (IOException ignored) { } // then nothing is replaced
            List<Kit.Get> wants = new ArrayList<>();
            Map<String, String> old = new HashMap<>();
            for (Object o : Kit.Json.list(index, "files")) {
                String name = name(Kit.Json.str(o, "path")), url = Kit.Json.list(o, "downloads").isEmpty() ? null : Kit.Json.list(o, "downloads").get(0).toString(), sum = Kit.Json.str(o, "hashes", "sha512");
                if (name == null) continue;
                if (sum == null || !Pack.known(url)) throw new IOException(name + " comes from a place that OXYGEN doesn't know.");
                String there = have.get(Kit.Json.str(own, "projects", name));
                if (name.equals(there) && Kit.hash(s.mods().resolve(name), "SHA-512").equalsIgnoreCase(sum)) continue;
                if (there != null && !there.equals(name)) old.put(name, there);
                wants.add(new Kit.Get(url, s.mods().resolve(name), "SHA-512", sum, Kit.Json.get(o, "fileSize") instanceof Number n ? n.longValue() : 0));
            }
            Kit.fetch(wants, 8, d -> { });
            for (String gone : old.values()) Files.deleteIfExists(s.mods().resolve(gone)); // the same mod in another version
            int n = wants.size();
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry x = e.nextElement();
                if (x.isDirectory() || !x.getName().startsWith("overrides/mods/")) continue;
                String name = name(x.getName().substring("overrides/".length()));
                if (name == null || Files.exists(s.mods().resolve(name))) continue;
                try (InputStream in = z.getInputStream(x)) {
                    Files.copy(in, s.mods().resolve(name));
                }
                n++;
            }
            return new Got(s, n);
        }
    }

    /** Only mods, and only right into their folder: "mods/name.jar". */
    private static String name(String path) { return path != null && path.matches("mods/[^/\\\\:*?\"<>|\\x00-\\x1f]+\\.jar") ? path.substring(5) : null; }

    private static Object json(ZipFile z, String name) throws IOException {
        ZipEntry e = z.getEntry(name);
        if (e == null) throw new IOException("This file is damaged. Ask for it once more.");
        try (InputStream in = z.getInputStream(e)) {
            return Kit.Json.parse(new String(in.readNBytes(4_000_000), StandardCharsets.UTF_8));
        }
    }

    /** Shows the file in its folder. */
    static void show(Path f) {
        try {
            if (System.getProperty("os.name").startsWith("Windows")) new ProcessBuilder("explorer.exe", "/select,", f.toString()).start();
            else java.awt.Desktop.getDesktop().open(f.getParent().toFile());
        } catch (IOException | RuntimeException ignored) { }
    }
}
