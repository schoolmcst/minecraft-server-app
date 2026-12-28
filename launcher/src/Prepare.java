// Sets one Minecraft version up: the Fabric loader, OXYGEN itself, and Sodium and Iris for speed and shaders.
// Everything goes into .minecraft/oxygen/<version>/mods, away from the player's own mods folder. Worlds, settings,
// servers and resource packs stay the normal ones.

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

final class Prepare {
    private Prepare() { }

    private record Need(String name, String url, String kind, String sum, long size) { }

    static Path folder(String mc) { return Kit.MINECRAFT.resolve("oxygen").resolve(mc); }

    static Path mods(String mc) { return folder(mc).resolve("mods"); }

    /** Returns the version name to start in the Minecraft Launcher. {@code tell} gets a line of text and a share from 0 to 1. */
    static String run(Catalog cat, Catalog.Version v, boolean boost, BiConsumer<String, Double> tell) throws IOException, InterruptedException {
        if (!v.fabric) {
            tell.accept("Plain Minecraft " + v.id, 1.0);
            return v.id;
        }
        tell.accept("Looking up what " + v.id + " needs", 0.02);
        List<?> loaders = Kit.Json.list(Kit.cached("loader-" + v.id, Catalog.FABRIC + "/loader/" + Kit.enc(v.id)));
        String loader = null;
        for (Object o : loaders) {
            if (loader == null) loader = Kit.Json.str(o, "loader", "version");
            if (Boolean.TRUE.equals(Kit.Json.get(o, "loader", "stable"))) {
                loader = Kit.Json.str(o, "loader", "version");
                break;
            }
        }
        if (loader == null) throw new IOException("Fabric has no loader for " + v.id);

        List<Need> needs = new ArrayList<>();
        Catalog.Client client = cat.clients.get(v.id);
        if (client != null) needs.add(new Need(client.file(), Catalog.BASE + Kit.enc(client.file()).replace("+", "%20"), "SHA-256", client.sha256(), 900_000));
        needs.add(newest("fabric-api", v.id, null));
        if (boost && v.boost) {
            Object iris = v.shaders ? version("iris", v.id) : null;
            String wants = null; // the exact Sodium this Iris was made for, when it says so
            for (Object d : Kit.Json.list(iris, "dependencies")) if ("AANobbMI".equals(Kit.Json.str(d, "project_id"))) wants = Kit.Json.str(d, "version_id");
            needs.add(newest("sodium", v.id, wants));
            if (iris != null) needs.add(file(iris));
        }
        needs.removeIf(Objects::isNull);

        long all = Math.max(1, needs.stream().mapToLong(Need::size).sum());
        long[] got = {0};
        Set<String> keep = new LinkedHashSet<>();
        for (Need n : needs) {
            keep.add(n.name);
            tell.accept("Getting " + nice(n.name), 0.05 + 0.85 * got[0] / all);
            Kit.download(n.url, mods(v.id).resolve(n.name), n.kind, n.sum, b -> {
                got[0] += b;
                tell.accept("Getting " + nice(n.name), 0.05 + 0.85 * Math.min(1, got[0] / (double) all));
            });
        }
        tidy(v.id, keep);
        tell.accept("Adding it to Minecraft", 0.93);
        String id = "oxygen-" + v.id;
        profile(id, v.id, loader);
        tell.accept("Ready", 1.0);
        return id;
    }

    private static String nice(String file) { return file.replaceAll("\\.jar$", "").replaceAll("[-_](fabric|mc)?[\\d.+\\-]+.*$", "").replace('-', ' '); }

    /** Old versions of files we put there go; anything the player added themselves stays. */
    private static void tidy(String mc, Set<String> keep) throws IOException {
        Path list = folder(mc).resolve("ours.txt");
        Set<String> before = Files.exists(list) ? new HashSet<>(Files.readAllLines(list)) : Set.of();
        try (Stream<Path> s = Files.list(mods(mc))) {
            for (Path p : s.toList()) {
                String n = p.getFileName().toString();
                if (before.contains(n) && !keep.contains(n)) Files.deleteIfExists(p);
            }
        }
        Files.write(list, keep);
    }

    private static Object version(String project, String mc) throws IOException, InterruptedException {
        List<?> l = Kit.Json.list(Kit.cached("files-" + project + "-" + mc, Catalog.MODRINTH + "/project/" + project + "/version?loaders=" + Kit.enc("[\"fabric\"]") + "&game_versions=" + Kit.enc("[\"" + mc + "\"]")));
        for (Object o : l) if ("release".equals(Kit.Json.str(o, "version_type"))) return o;
        return l.isEmpty() ? null : l.get(0);
    }

    private static Need newest(String project, String mc, String exact) throws IOException, InterruptedException {
        if (exact != null) {
            try {
                return file(Kit.cached("exact-" + exact, Catalog.MODRINTH + "/version/" + exact));
            } catch (IOException ignored) { } // then the newest one will do
        }
        return file(version(project, mc));
    }

    private static Need file(Object version) {
        Object best = null;
        for (Object f : Kit.Json.list(version, "files")) if (best == null || Boolean.TRUE.equals(Kit.Json.get(f, "primary"))) best = f;
        if (best == null) return null;
        String name = Paths.get(Kit.Json.str(best, "filename").replace('\\', '/')).getFileName().toString();
        return new Need(name, Kit.Json.str(best, "url"), "SHA-512", Kit.Json.str(best, "hashes", "sha512"), Kit.Json.get(best, "size") instanceof Number n ? n.longValue() : 1);
    }

    /** The version file the Minecraft Launcher reads: Fabric's own, plus the place of OXYGEN's mods. */
    @SuppressWarnings("unchecked")
    private static void profile(String id, String mc, String loader) throws IOException, InterruptedException {
        Object o = Kit.cached("profile-" + mc + "-" + loader, Catalog.FABRIC + "/loader/" + Kit.enc(mc) + "/" + Kit.enc(loader) + "/profile/json");
        if (!(o instanceof Map<?, ?>)) throw new IOException("Fabric's answer made no sense");
        Map<String, Object> p = (Map<String, Object>) o;
        p.put("id", id);
        Map<String, Object> args = p.get("arguments") instanceof Map<?, ?> m ? (Map<String, Object>) m : new LinkedHashMap<>();
        List<Object> jvm = new ArrayList<>(args.get("jvm") instanceof List<?> l ? l : List.of());
        jvm.add("-Dfabric.modsFolder=" + mods(mc));
        args.put("jvm", jvm);
        args.putIfAbsent("game", new ArrayList<>());
        p.put("arguments", args);
        Path dir = Kit.MINECRAFT.resolve("versions").resolve(id);
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(id + ".json"), Kit.Json.write(p, ""));
        Path jar = dir.resolve(id + ".jar"); // the Minecraft Launcher wants a file of this name to exist; it uses the real game's
        if (!Files.exists(jar)) Files.createFile(jar);
    }
}
