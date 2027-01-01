// The FPS boost: which mods make each version faster, and what Java should be told. All of these mods only change how fast the game is,
// not how it plays, so they are fine on servers. Which ones there are for a version is looked up at Modrinth every time.

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;

final class Speed {
    private Speed() { }

    /** Mods that do the same job; the first one that is out for a version is taken. {@code quiet} ones can be added to a modpack: they draw nothing. */
    private record Job(boolean quiet, String... mods) { }

    private static Job job(String... mods) { return new Job(false, mods); }

    private static Job quiet(String... mods) { return new Job(true, mods); }

    static final String FABRIC_API = "P7dR8mSH";

    // Drawing the world, shaders, the game's own calculations, memory, starting up, things behind walls, menus and maps, small things.
    private static final List<Job> FABRIC = List.of(job("sodium"), job("iris"), quiet("lithium"), quiet("ferrite-core"), quiet("modernfix", "modernfix-mvus", "lazydfu"), job("entityculling"), job("immediatelyfast"),
            job("badoptimizations"), job("krypton"), job("starlight", "phosphor"));
    private static final List<Job> NEOFORGE = List.of(job("sodium", "embeddium"), job("iris"), quiet("lithium", "radium", "canary"), quiet("ferrite-core"), quiet("modernfix", "modernfix-mvus"), job("entityculling"), job("immediatelyfast"), job("badoptimizations"));
    private static final List<Job> FORGE = List.of(job("embeddium", "rubidium", "angelica"), job("oculus"), quiet("radium", "canary"), quiet("ferrite-core"), quiet("modernfix", "vintagefix", "hodgepodge", "foamfix"), job("entityculling"), job("immediatelyfast"),
            job("badoptimizations"), job("starlight-forge"));
    /** Light was slow until 1.20; from then on these two only stand in the way. */
    private static final Set<String> LIGHT = Set.of("starlight", "phosphor", "starlight-forge");
    /** The files that belong into the mods folder of this: the speed mods, what those need, and for Fabric always its own library. */
    static List<Modrinth.Need> mods(Setup s, boolean boost) throws IOException, InterruptedException {
        boolean fabric = s.loader.fabric(), pack = s.pack != null;
        Map<String, Object> got = new LinkedHashMap<>(); // by project
        if (fabric && !pack) add(got, best("fabric-api", s, true));
        if (boost) {
            Set<String> have = pack ? Mods.projects(s).keySet() : Set.of();
            List<Future<Object>> all = new ArrayList<>();
            for (Job j : fabric ? FABRIC : s.loader == Loader.NEOFORGE ? NEOFORGE : FORGE) {
                if (pack && !j.quiet) continue;
                FutureTask<Object> f = new FutureTask<>(() -> pick(j, s, have));
                Thread.ofVirtual().start(f);
                all.add(f);
            }
            for (Future<Object> f : all) {
                try {
                    add(got, f.get());
                } catch (ExecutionException e) { // the boost is a bit smaller then, but the game starts
                    System.err.println("speed mod: " + e.getCause());
                }
            }
            exact(got);
            needs(got, s, have);
            off(got, s);
        }
        return got.values().stream().map(Modrinth::file).filter(Objects::nonNull).toList();
    }

    private static void add(Map<String, Object> got, Object version) { if (version != null) got.putIfAbsent(Kit.Json.str(version, "project_id"), version); }

    private static Object pick(Job j, Setup s, Set<String> have) throws IOException, InterruptedException {
        Object found = null;
        for (String m : j.mods) {
            if (LIGHT.contains(m) && Kit.compare(s.game.id, "1.20") >= 0) continue;
            Object v = best(m, s, j == FABRIC.get(0) || j == NEOFORGE.get(0));
            if (v == null) continue;
            if (have.contains(Kit.Json.str(v, "project_id"))) return null; // the pack has one of them already
            if (found == null) found = v;
            if (have.isEmpty()) break;
        }
        return found;
    }

    /** The newest finished version of a mod for this. An unfinished one only counts when there is nothing better and it matters. */
    private static Object best(String mod, Setup s, boolean matters) throws IOException, InterruptedException {
        Object v = Modrinth.best(Modrinth.versions(mod, s.loader, s.game.id));
        return v == null || matters || "release".equals(Kit.Json.str(v, "version_type")) ? v : null;
    }

    /** Some versions of Iris only work with one certain Sodium, and say which. */
    private static void exact(Map<String, Object> got) throws InterruptedException {
        for (Object v : List.copyOf(got.values())) for (Map.Entry<String, String> n : Modrinth.needs(v).entrySet()) {
            if (n.getValue() == null || !got.containsKey(n.getKey())) continue;
            try {
                got.put(n.getKey(), Modrinth.version(n.getValue()));
            } catch (IOException ignored) { } // then the newest one will do
        }
    }

    /** Adds what these mods can't do without. One whose needs can't be met is left out. */
    private static void needs(Map<String, Object> got, Setup s, Set<String> have) throws InterruptedException {
        Deque<Object> todo = new ArrayDeque<>(got.values());
        while (!todo.isEmpty()) {
            Object v = todo.remove();
            for (Map.Entry<String, String> n : Modrinth.needs(v).entrySet()) {
                String p = n.getKey();
                if (Modrinth.there(p, got.keySet()) || Modrinth.there(p, have)) continue;
                Object x = null;
                try {
                    x = n.getValue() != null ? Modrinth.version(n.getValue()) : Modrinth.best(Modrinth.versions(p, s.loader, s.game.id));
                } catch (IOException ignored) { }
                if (x == null) got.remove(Kit.Json.str(v, "project_id"));
                else {
                    got.put(p, x);
                    todo.add(x);
                }
            }
        }
        got.keySet().removeIf(p -> Modrinth.inside(p, got.keySet()));
    }

    /** What the player switched off stays off, and whatever can't do without it goes, too: Iris without Sodium would keep the game from starting. */
    private static void off(Map<String, Object> got, Setup s) {
        Set<String> all = new HashSet<>(got.keySet()), off = Prepare.off(s);
        got.forEach((p, v) -> {
            Modrinth.Need f = Modrinth.file(v);
            if (f != null && Files.exists(s.mods().resolve(f.name() + ".disabled"))) off.add(p);
        });
        for (boolean more = !off.isEmpty(); more; ) {
            Set<String> there = new HashSet<>(got.keySet());
            there.removeAll(off);
            more = got.entrySet().removeIf(e -> !off.contains(e.getKey()) && Modrinth.needs(e.getValue()).keySet().stream().anyMatch(n -> all.contains(n) && !Modrinth.there(n, there)));
        }
    }

    // ------------------------------------------------------------------ Java

    /** How much memory this computer has, in GB. */
    static int total() {
        try {
            return (int) Math.max(1, Math.round(((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getTotalMemorySize() / 1073741824.0));
        } catch (Throwable t) {
            return 8;
        }
    }

    /** What a modpack of this size runs well with, in GB. */
    static int wants(int mods) { return mods > 250 ? 10 : mods > 120 ? 8 : mods > 50 ? 6 : 4; }

    /** How much memory the game gets when nobody chose it. 0: Minecraft knows best. */
    static int memory(Setup s, boolean boost) throws InterruptedException {
        Path folder = s.mods();
        int mods = Math.max(s.pack == null ? 0 : s.pack.mods, folder == null ? 0 : Pack.jars(folder)), most = Math.max(2, total() / 2);
        if (s.pack != null || mods > 40) return Math.min(wants(mods), most);
        if (!boost || !usual(s.game).isEmpty()) return 0; // since 26.1 it takes what fits the computer
        return total() >= 12 ? 4 : total() >= 8 ? 3 : 2; // before, always 2
    }

    /** What Java is told, or null for what the Minecraft Launcher says anyway. That leaves all of its own out once an entry says anything, so the good parts are repeated here. */
    static String java(Setup s, boolean boost, int chosen) throws InterruptedException {
        int gb = chosen > 0 ? chosen : memory(s, boost);
        if (gb == 0) return null;
        List<String> out = new ArrayList<>(List.of("-Xmx" + gb + "G")), usual = usual(s.game);
        int java = Kit.Json.get(s.game.game(), "javaVersion", "majorVersion") instanceof Number n ? n.intValue() : 8;
        if (!usual.isEmpty()) out.addAll(usual);
        // The way Mojang does it since 26.1: memory gets cleaned up while the game goes on, without small freezes. It needs some room, and a processor that has time for it.
        else if (boost && java >= 21 && gb >= 4 && total() >= 12 && Runtime.getRuntime().availableProcessors() >= 8 && !oldWindows()) out.addAll(List.of("-XX:+UseZGC", "-XX:+ZGenerational", "-XX:+UseStringDeduplication"));
        else {
            out.addAll(List.of("-XX:+UnlockExperimentalVMOptions", "-XX:+UseG1GC", "-XX:G1NewSizePercent=20", "-XX:G1ReservePercent=20", "-XX:MaxGCPauseMillis=50", "-XX:G1HeapRegionSize=32M"));
            if (boost) out.addAll(List.of("-XX:+ParallelRefProcEnabled", "-XX:+ExplicitGCInvokesConcurrent", "-XX:+PerfDisableSharedMem")); // fewer and shorter stops
        }
        return String.join(" ", out);
    }

    /** What Mojang's own file about a version tells Java, without the amount of memory. */
    private static List<String> usual(Catalog.Version v) throws InterruptedException {
        return Game.given(Kit.Json.list(v.game(), "arguments", "default-user-jvm")).stream().filter(a -> !aboutMemory(a) && !a.isBlank() && !a.contains(" ")).toList();
    }

    static boolean aboutMemory(String s) { return s.matches("-Xm.*|.*RAMPercentage=.*|.*HeapSizeLimit=.*"); }

    private static Boolean old;

    /** Before Windows 10 of 2018 that way of cleaning up doesn't work. */
    private static synchronized boolean oldWindows() {
        if (old != null) return old;
        old = false;
        if (!Kit.WINDOWS) return old;
        try {
            Process p = new ProcessBuilder("cmd", "/c", "ver").redirectErrorStream(true).start();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)").matcher(new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1));
            old = !m.find() || Integer.parseInt(m.group(1)) < 10 || Integer.parseInt(m.group(3)) < 17134;
        } catch (IOException e) {
            old = true;
        }
        return old;
    }
}
