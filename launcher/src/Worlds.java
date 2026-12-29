// The worlds of one version or one modpack, and copies of them. A copy is a zip file in the folder "backups", the same kind that Minecraft
// makes itself.

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.DoubleConsumer;
import java.util.stream.Stream;
import java.util.zip.*;

final class Worlds {
    private Worlds() { }

    /** A world, or a copy of one. */
    static final class World {
        Path at;
        String name, mode = "", game;
        long played, size = -1;
        boolean copy;

        String icon() { return copy ? null : at.resolve("icon.png").toString(); }
    }

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    static Path saves(Setup s) { return s.place().resolve("saves"); }

    static Path copies(Setup s) { return s.place().resolve("backups"); }

    /** All worlds, the one played last first. */
    static List<World> all(Setup s) {
        List<World> out = new ArrayList<>();
        try (Stream<Path> l = Files.list(saves(s))) {
            for (Path p : l.filter(Files::isDirectory).toList()) {
                Path f = p.resolve("level.dat");
                if (!Files.exists(f)) continue;
                World w = new World();
                w.at = p;
                w.name = p.getFileName().toString();
                w.played = Files.getLastModifiedTime(f).toMillis();
                try {
                    Map<?, ?> d = Nbt.read(f).get("Data") instanceof Map<?, ?> m ? m : Map.of();
                    if (d.get("LevelName") instanceof String n && !n.isBlank()) w.name = n;
                    if (d.get("LastPlayed") instanceof Long t && t > 0) w.played = t;
                    if (d.get("GameType") instanceof Integer g) w.mode = List.of("Survival", "Creative", "Adventure", "Spectator").get(Math.clamp(g, 0, 3));
                    if (Byte.valueOf((byte) 1).equals(d.get("hardcore"))) w.mode = "Hardcore";
                    if (d.get("Version") instanceof Map<?, ?> v && v.get("Name") instanceof String n) w.game = n;
                } catch (IOException | RuntimeException ignored) { } // then the folder's name has to do
                out.add(w);
            }
        } catch (IOException ignored) { }
        out.sort(Comparator.comparingLong((World w) -> -w.played));
        return out;
    }

    static int count(Setup s) {
        try (Stream<Path> l = Files.list(saves(s))) {
            return (int) l.filter(p -> Files.exists(p.resolve("level.dat"))).count();
        } catch (IOException e) {
            return 0;
        }
    }

    static List<World> copiesOf(Setup s) {
        List<World> out = new ArrayList<>();
        try (Stream<Path> l = Files.list(copies(s))) {
            for (Path p : l.filter(f -> f.toString().endsWith(".zip")).toList()) {
                World w = new World();
                w.at = p;
                w.copy = true;
                w.name = p.getFileName().toString().replaceFirst("^\\d{4}-\\d\\d-\\d\\d_\\d\\d-\\d\\d-\\d\\d_", "").replaceFirst("\\.zip$", "");
                w.played = Files.getLastModifiedTime(p).toMillis();
                w.size = Files.size(p);
                out.add(w);
            }
        } catch (IOException ignored) { }
        out.sort(Comparator.comparingLong((World w) -> -w.played));
        return out;
    }

    static long size(Path folder) {
        long[] n = {0};
        try {
            Files.walkFileTree(folder, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                    n[0] += a.size();
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path f, IOException e) { return FileVisitResult.CONTINUE; }
            });
        } catch (IOException ignored) { }
        return n[0];
    }

    /** Whether a game has this world open right now. */
    static boolean open(Path world) {
        Path f = world.resolve("session.lock");
        if (!Files.exists(f)) return false;
        try (FileChannel c = FileChannel.open(f, StandardOpenOption.WRITE); FileLock l = c.tryLock()) {
            return l == null;
        } catch (OverlappingFileLockException | IOException e) {
            return true;
        }
    }

    /** Makes a copy; {@code share} hears how far it is. */
    static void save(Setup s, World w, DoubleConsumer share) throws IOException {
        if (open(w.at)) throw new IOException("This world is open in Minecraft. Leave it first.");
        String folder = w.at.getFileName().toString();
        Files.createDirectories(copies(s));
        Path to = copies(s).resolve(STAMP.format(LocalDateTime.now()) + "_" + folder + ".zip"), tmp = to.resolveSibling(to.getFileName() + ".part");
        double all = Math.max(1, size(w.at));
        long[] done = {0};
        try (ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp), 1 << 16))) {
            z.setLevel(Deflater.BEST_SPEED); // the world's files are packed already
            Files.walkFileTree(w.at, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException {
                    if (f.getFileName().toString().equals("session.lock")) return FileVisitResult.CONTINUE;
                    z.putNextEntry(new ZipEntry(folder + "/" + w.at.relativize(f).toString().replace('\\', '/')));
                    Files.copy(f, z);
                    z.closeEntry();
                    share.accept((done[0] += a.size()) / all);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            Files.deleteIfExists(tmp);
            throw e;
        }
        Files.move(tmp, to, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Brings a copy back as a world of its own; nothing that is there gets lost. Returns its folder. */
    static Path back(Setup s, World w, DoubleConsumer share) throws IOException {
        try (ZipFile z = new ZipFile(w.at.toFile())) {
            String top = null; // the folder in the zip that has the world in it
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                String n = e.nextElement().getName().replace('\\', '/');
                if (n.equals("level.dat") || n.endsWith("/level.dat") && (top == null || n.length() < top.length() + 9)) top = n.substring(0, n.length() - 9);
            }
            if (top == null) throw new IOException("There is no world in this file.");
            String name = top.isEmpty() ? w.name : top.substring(top.lastIndexOf('/', top.length() - 2) + 1, top.length() - 1);
            Path to = saves(s).resolve(name);
            String day = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH).format(java.time.Instant.ofEpochMilli(w.played).atZone(java.time.ZoneId.systemDefault()));
            for (int i = 1; Files.exists(to); i++) to = saves(s).resolve(name + " (" + day + (i > 1 ? ", " + i : "") + ")");
            to = to.normalize();
            if (!to.startsWith(saves(s).normalize())) throw new IOException("This file has odd names in it.");
            double all = Math.max(1, z.size());
            int done = 0;
            try {
                for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                    ZipEntry x = e.nextElement();
                    String n = x.getName().replace('\\', '/');
                    share.accept(++done / all);
                    if (x.isDirectory() || !n.startsWith(top)) continue;
                    Path f = to.resolve(n.substring(top.length())).normalize();
                    if (!f.startsWith(to)) throw new IOException("This file has odd names in it.");
                    Files.createDirectories(f.getParent());
                    try (InputStream in = z.getInputStream(x)) {
                        Files.copy(in, f, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            } catch (IOException e) {
                Loaders.remove(to); // half a world is of no use
                throw e;
            }
            return to;
        }
    }

    /** Into the bin, so that nobody loses a world by a wrong click. */
    static void delete(World w) throws IOException {
        if (!w.copy && open(w.at)) throw new IOException("This world is open in Minecraft. Leave it first.");
        try {
            if (java.awt.Desktop.getDesktop().moveToTrash(w.at.toFile())) return;
        } catch (RuntimeException ignored) { }
        throw new IOException("It couldn't be moved to the recycle bin.");
    }

    /** 812 MB, 2.4 GB. */
    static String large(long n) { return n < 0 ? "" : n >= 1L << 30 ? Math.round(n / 107374182.4) / 10.0 + " GB" : Math.max(1, n >> 20) + " MB"; }

    // ------------------------------------------------------------------ Minecraft's own file format, only for reading

    private static final class Nbt {
        static Map<String, Object> read(Path f) throws IOException {
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(f))))) {
                if (in.readByte() != 10) throw new IOException("not a compound");
                in.readUTF();
                return compound(in, 0);
            }
        }

        private static Map<String, Object> compound(DataInputStream in, int deep) throws IOException {
            if (deep > 512) throw new IOException("too deep");
            Map<String, Object> m = new HashMap<>();
            for (int t; (t = in.readByte()) != 0; ) {
                String n = in.readUTF();
                m.put(n, value(in, t, deep + 1));
            }
            return m;
        }

        private static Object value(DataInputStream in, int type, int deep) throws IOException {
            return switch (type) {
                case 1 -> in.readByte();
                case 2 -> in.readShort();
                case 3 -> in.readInt();
                case 4 -> in.readLong();
                case 5 -> in.readFloat();
                case 6 -> in.readDouble();
                case 7 -> skip(in, in.readInt());
                case 8 -> in.readUTF();
                case 9 -> {
                    int t = in.readByte(), n = in.readInt();
                    for (int i = 0; i < n; i++) value(in, t, deep + 1);
                    yield null;
                }
                case 10 -> compound(in, deep);
                case 11 -> skip(in, 4L * in.readInt());
                case 12 -> skip(in, 8L * in.readInt());
                default -> throw new IOException("unknown kind " + type);
            };
        }

        private static Object skip(DataInputStream in, long n) throws IOException {
            in.skipNBytes(Math.max(0, n));
            return null;
        }
    }
}
