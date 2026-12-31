// Sets up what Play starts: the modpack if it is one, the program that loads mods, OXYGEN itself, and the speed mods.
// With OXYGEN and Fabric the mods go into .minecraft/oxygen/<version>/mods, away from the player's own mods folder, and worlds, settings,
// servers and resource packs stay the normal ones. Forge, NeoForge and modpacks have a folder of their own for all of that, because
// their mods change worlds.

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

final class Prepare {
    private Prepare() { }

    static Path folder(String name) { return Kit.MINECRAFT.resolve("oxygen").resolve(name); }

    /** Gets everything and returns what to start, which can be a little different from {@code s}: a pack says itself which Minecraft it is for. {@code tell} gets a line of text and a share from 0 to 1. */
    static Setup run(Catalog cat, Setup s, boolean boost, BiConsumer<String, Double> tell) throws IOException, InterruptedException {
        double from = 0;
        if (s.pack != null) {
            s.pack.install((t, d) -> tell.accept(t, d * 0.6));
            Catalog.Version v = cat.find(s.pack.mc);
            if (v == null) throw new IOException(s.pack.name + " is for Minecraft " + s.pack.mc + ", and Mojang's list doesn't have that.");
            s = new Setup(v, s.pack.loader, s.pack).to(s.jump);
            from = 0.6;
        }
        double start = from, rest = 1 - from;
        BiConsumer<String, Double> now = (t, d) -> tell.accept(t, start + rest * d);
        if (s.loader == Loader.VANILLA) {
            now.accept("Plain Minecraft " + s.game.id, 1.0);
            if (s.jump != null) write(s, vanilla(s));
            return s;
        }
        Files.createDirectories(s.place().resolve("config")); // some mods write their settings into it before anything has made it
        Map<String, Object> version = s.loader.fabric() ? fabric(s, now) : Loaders.get(s.game, s.loader, s.build(), (t, d) -> now.accept(t, 0.7 * d));
        double most = s.loader.fabric() ? 0.05 : 0.7;

        List<Modrinth.Need> needs = new ArrayList<>();
        Catalog.Client client = s.loader == Loader.OXYGEN ? cat.clients.get(s.game.id) : null;
        if (client != null) needs.add(new Modrinth.Need("oxygen", client.file(), Catalog.BASE + Kit.enc(client.file()).replace("+", "%20") + "?v=" + client.sha256().substring(0, 12), "SHA-256", client.sha256(), 900_000));
        if (s.pack == null || s.pack.from == null) {
            now.accept("Looking up what " + s.said() + " needs", most);
            needs.addAll(Speed.mods(s, boost));
        }
        Path mods = s.mods();
        long all = Math.max(1, needs.stream().mapToLong(Modrinth.Need::size).sum());
        long[] got = {0};
        Map<String, String> keep = new LinkedHashMap<>(); // files, and which mod each of them is
        Set<String> unwanted = off(s);
        for (Modrinth.Need n : needs) {
            keep.put(n.name(), n.project());
            if (Files.exists(mods.resolve(n.name() + ".disabled"))) continue; // the player doesn't want this one
            now.accept("Getting " + nice(n.name()), most + (0.92 - most) * got[0] / all);
            Kit.download(n.url(), mods.resolve(n.name() + (unwanted.contains(n.project()) ? ".disabled" : "")), n.kind(), n.sum(), b -> now.accept("Getting " + nice(n.name()), most + (0.92 - most) * Math.min(1, (got[0] += b) / (double) all)));
        }
        if (s.pack == null || s.pack.from == null) tidy(s, keep);
        if (s.apart() && s.pack == null) borrow(s.place(), s.game.id);
        if (s.loader == Loader.FORGE && Kit.compare(s.game.id, "1.19") < 0 && keep.keySet().stream().anyMatch(n -> n.startsWith("modernfix"))) {
            Path f = s.place().resolve("config").resolve("modernfix-mixins.properties"); // otherwise a page complains at every start that there is no LazyDFU, which Forge doesn't have
            Files.createDirectories(f.getParent());
            if (!Files.exists(f)) Files.writeString(f, "mixin.feature.warn_missing_perf_mods=false\n");
        }
        now.accept("Adding it to Minecraft", 0.95);
        write(s, version);
        now.accept("Ready", 1.0);
        return s;
    }

    private static String nice(String file) { return file.replaceAll("\\.jar$", "").replaceAll("[-_ ](fabric|neoforge|forge|mc)?[-_ ]?v?\\d.*$", "").replaceAll("[-_]", " "); }

    // ------------------------------------------------------------------ our own files between the player's

    /** Which files OXYGEN put into the mods folder itself, and which mod each of them is (an empty text where 0.4 didn't write that down). */
    private static Map<String, String> put(Setup s) {
        Map<String, String> out = new LinkedHashMap<>();
        try {
            for (String l : Files.readAllLines(list(s))) out.put(l.split("\t")[0], l.contains("\t") ? l.split("\t")[1] : "");
        } catch (IOException ignored) { } // the first time
        return out;
    }

    static Set<String> ours(Setup s) { return put(s).keySet(); }

    /** The mods among them that the player switched off. They stay off, also when a newer version comes. One that only had to go because it crashed gets another try then. */
    static Set<String> off(Setup s) {
        Set<String> out = new HashSet<>();
        List<String> crashed = List.of(Kit.get("crashed." + s.key(), "").split("\\|"));
        put(s).forEach((file, mod) -> { if (!mod.isEmpty() && !crashed.contains(file) && Files.exists(s.mods().resolve(file + ".disabled"))) out.add(mod); });
        return out;
    }

    private static Path list(Setup s) { return s.pack != null ? s.pack.folder.resolve("oxygen-ours.txt") : folder(s.apart() ? s.key() : s.game.id).resolve("ours.txt"); }

    /** Old versions of files we put there go; anything the player added themselves stays. */
    private static void tidy(Setup s, Map<String, String> keep) throws IOException {
        for (String n : ours(s)) if (!keep.containsKey(n)) {
            Files.deleteIfExists(s.mods().resolve(n));
            Files.deleteIfExists(s.mods().resolve(n + ".disabled"));
        }
        Files.createDirectories(s.mods());
        Files.write(list(s), keep.entrySet().stream().map(e -> e.getKey() + "\t" + e.getValue()).toList());
    }

    /** A new folder gets the player's own keys, volume and servers once, as far as that Minecraft understands them. */
    static void borrow(Path to, String mc) throws IOException {
        Path mark = to.resolve("oxygen-settings.txt");
        if (Files.exists(mark)) return;
        Files.createDirectories(to);
        Path options = Kit.MINECRAFT.resolve("options.txt"), servers = Kit.MINECRAFT.resolve("servers.dat");
        // 1.13 gave all keys new names
        if (Files.exists(options) && !Files.exists(to.resolve("options.txt")) && Kit.compare(mc, "1.13") >= 0 == Files.readString(options).contains("key.keyboard.")) {
            List<String> lines = new ArrayList<>(Files.readAllLines(options));
            lines.removeIf(l -> l.startsWith("resourcePacks:") || l.startsWith("incompatibleResourcePacks:") || l.startsWith("lastServer:")); // those files aren't there
            Files.write(to.resolve("options.txt"), lines);
        }
        if (Files.exists(servers) && !Files.exists(to.resolve("servers.dat"))) Files.copy(servers, to.resolve("servers.dat"));
        Files.writeString(mark, "OXYGEN copied your settings and servers here once. From now on this folder has its own.\n");
    }

    // ------------------------------------------------------------------ the version file

    @SuppressWarnings("unchecked")
    private static Map<String, Object> fabric(Setup s, BiConsumer<String, Double> tell) throws IOException, InterruptedException {
        tell.accept("Looking up what " + s.said() + " needs", 0.02);
        String meta = s.loader == Loader.QUILT ? QUILT : Catalog.FABRIC, build = loader(s);
        Object o = Kit.cached("profile-" + s.loader.mods() + "-" + s.game.id + "-" + build, meta + "/loader/" + Kit.enc(s.game.id) + "/" + Kit.enc(build) + "/profile/json");
        if (o instanceof Map<?, ?> m) return (Map<String, Object>) m;
        throw new IOException("Fabric's answer made no sense");
    }

    /** The build of Fabric (or Quilt) for it: the one it asks for, or the newest finished one. */
    static String loader(Setup s) throws IOException, InterruptedException {
        String build = s.build();
        if (build != null) return build;
        for (Object o : Kit.Json.list(Kit.cached("loader-" + s.game.id, (s.loader == Loader.QUILT ? QUILT : Catalog.FABRIC) + "/loader/" + Kit.enc(s.game.id)))) {
            if (build == null) build = Kit.Json.str(o, "loader", "version");
            if (Boolean.TRUE.equals(Kit.Json.get(o, "loader", "stable"))) return Kit.Json.str(o, "loader", "version");
        }
        if (build == null) throw new IOException("Fabric has no loader for " + s.game.id);
        return build;
    }

    private static final String QUILT = System.getProperty("oxygen.quilt", "https://meta.quiltmc.org/v3/versions");

    /** Mojang's own version under another name, with nothing changed in it. */
    private static Map<String, Object> vanilla(Setup s) throws IOException, InterruptedException {
        Object game = s.game.game();
        if (game == null) throw new IOException("Mojang's file about " + s.game.id + " can't be read right now. Try again in a minute.");
        Map<String, Object> p = new LinkedHashMap<>();
        for (String k : List.of("type", "time", "releaseTime", "mainClass")) if (Kit.Json.str(game, k) != null) p.put(k, Kit.Json.str(game, k));
        p.put("libraries", new ArrayList<>());
        return p;
    }

    /** What to say on its start goes behind everything else that is in the version file. */
    @SuppressWarnings("unchecked")
    private static void jump(Setup s, Map<String, Object> p) throws InterruptedException {
        List<String> say = s.jump.args(s.game.id);
        String old = Kit.Json.str(p, "minecraftArguments"); // up to 1.12 it was one long line, and the last file that has it counts
        if (old == null) old = Kit.Json.str(s.game.game(), "minecraftArguments");
        if (old != null) {
            p.put("minecraftArguments", old + " " + String.join(" ", say));
            return;
        }
        Map<String, Object> args = p.get("arguments") instanceof Map<?, ?> m ? new LinkedHashMap<>((Map<String, Object>) m) : new LinkedHashMap<>();
        List<Object> game = new ArrayList<>(args.get("game") instanceof List<?> l ? l : List.of());
        game.addAll(say);
        args.put("game", game);
        p.put("arguments", args);
    }

    /** Once the game is there the version file forgets where it went, so that it starts normally from the Minecraft Launcher, too. */
    @SuppressWarnings("unchecked")
    static void forget(Setup s) {
        if (s.jump == null) return;
        Path f = Kit.MINECRAFT.resolve("versions").resolve(s.file()).resolve(s.file() + ".json");
        List<String> said = s.jump.args(s.game.id);
        try {
            if (!(Kit.Json.parse(Files.readString(f)) instanceof Map<?, ?> m)) return;
            Map<String, Object> p = (Map<String, Object>) m;
            String old = Kit.Json.str(p, "minecraftArguments"), line = " " + String.join(" ", said);
            if (old != null && old.endsWith(line)) p.put("minecraftArguments", old.substring(0, old.length() - line.length()));
            if (Kit.Json.get(p, "arguments", "game") instanceof List<?> l && l.size() >= said.size() && l.subList(l.size() - said.size(), l.size()).equals(said))
                ((Map<String, Object>) p.get("arguments")).put("game", new ArrayList<>(l.subList(0, l.size() - said.size())));
            Files.writeString(f, Kit.Json.write(p, ""));
        } catch (IOException ignored) { } // then the next start from OXYGEN writes it anew
    }

    /** The version file the Minecraft Launcher reads: the one of the mod loader under our name, plus the place of the mods. */
    @SuppressWarnings("unchecked")
    private static void write(Setup s, Map<String, Object> version) throws IOException, InterruptedException {
        String id = s.file();
        Map<String, Object> p = new LinkedHashMap<>(version);
        p.put("id", id);
        p.putIfAbsent("inheritsFrom", s.game.id);
        p.keySet().removeIf(k -> k.startsWith("_comment"));
        if (s.loader.fabric() && !s.apart()) {
            Map<String, Object> args = p.get("arguments") instanceof Map<?, ?> m ? new LinkedHashMap<>((Map<String, Object>) m) : new LinkedHashMap<>();
            List<Object> jvm = new ArrayList<>(args.get("jvm") instanceof List<?> l ? l : List.of());
            jvm.add("-Dfabric.modsFolder=" + s.mods());
            args.put("jvm", jvm);
            args.putIfAbsent("game", new ArrayList<>());
            p.put("arguments", args);
        }
        if (s.jump != null) jump(s, p);
        Path dir = Kit.MINECRAFT.resolve("versions").resolve(id);
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(id + ".json"), Kit.Json.write(p, ""));
        // The Minecraft Launcher wants a file of this name to exist, and puts the real game there. Old Forge can't start without that one.
        Path jar = dir.resolve(id + ".jar");
        if (s.loader.fabric() || s.loader == Loader.VANILLA) {
            if (!Files.exists(jar)) Files.createFile(jar);
        } else {
            Path client = Game.client(s.game);
            if (!Files.exists(jar) || Files.size(jar) != Files.size(client)) Files.copy(client, jar, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
