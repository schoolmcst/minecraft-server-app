// Which Minecraft versions exist, and what each of them can be played with.

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class Catalog {
    static final String BASE = System.getProperty("oxygen.release", "https://raw.githubusercontent.com/schoolmcst/minecraft-server-app/oxygen/release/");
    static final String MOJANG = System.getProperty("oxygen.mojang", "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json");
    static final String FABRIC = System.getProperty("oxygen.fabric", "https://meta.fabricmc.net/v2/versions");
    static final String FORGE = System.getProperty("oxygen.forge", "https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json");
    static final String NEOFORGE = System.getProperty("oxygen.neoforge", "https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge");
    static final String MODRINTH = System.getProperty("oxygen.modrinth", "https://api.modrinth.com/v2");

    enum Kind { RELEASE, SNAPSHOT, OLD }

    static final class Version {
        String id, date, url, sha1;
        Kind kind;
        boolean menu;      // OXYGEN's own menus, cosmetics and modded worlds
        boolean fabric;    // Fabric is out for it
        String forge, neo; // the build of Forge and of NeoForge to use, null where there is none

        /** Whether it can be played with this. */
        boolean with(Loader l) {
            return switch (l) {
                case OXYGEN -> menu;
                case VANILLA -> true;
                case FABRIC, QUILT -> fabric;
                case FORGE -> forge != null;
                case NEOFORGE -> neo != null;
            };
        }

        /** Mojang's own file about this version: what it needs and how to start it. Null when it can't be had. */
        Object game() throws InterruptedException {
            try {
                if (url == null) return null;
                if (sha1 == null) return Kit.cached("game-" + id, url);
                java.nio.file.Path f = Kit.HOME.resolve("cache").resolve("game-" + id + ".json");
                Kit.download(url, f, "SHA-1", sha1, null);
                return Kit.Json.parse(java.nio.file.Files.readString(f));
            } catch (IOException e) {
                return null;
            }
        }
    }

    record Client(String file, String sha256, String version) { }

    final List<Version> versions = new ArrayList<>();
    final Map<String, Client> clients = new LinkedHashMap<>();
    final List<String> notes = new ArrayList<>();
    String news = ""; // changes with every update
    boolean reached;  // OXYGEN's own list was there

    static Catalog load() throws IOException, InterruptedException {
        Catalog c = new Catalog();
        // all lists at once: the window waits for this
        Future<Object> own = ask("release", BASE + "version.json?t=" + System.currentTimeMillis() / 60000), game = ask("mojang", MOJANG),
                fabric = ask("fabric", FABRIC + "/game"), forge = ask("forge", FORGE), neo = ask("neoforge", NEOFORGE);
        Object rel = got(own, "release"); // without it the versions still start, only without OXYGEN's own menus
        if (Kit.Json.get(rel, "clients") instanceof Map<?, ?> m)
            m.forEach((k, v) -> c.clients.put(k.toString(), new Client(Kit.Json.str(v, "file"), Kit.Json.str(v, "sha256"), Kit.Json.str(v, "version"))));
        for (Object n : Kit.Json.list(rel, "notes")) c.notes.add(n.toString());
        c.reached = !c.clients.isEmpty();
        SignIn.use(Kit.Json.str(rel, "signin"));
        c.news = Kit.Json.str(rel, "launcher", "version") + " " + c.clients.values().stream().map(Client::version).toList();

        Set<String> loads = new HashSet<>();
        for (Object o : Kit.Json.list(got(fabric, "fabric"))) loads.add(Kit.Json.str(o, "version"));
        Object promos = Kit.Json.get(got(forge, "forge"), "promos");
        Map<String, String> neos = neoforge(Kit.Json.list(got(neo, "neoforge"), "versions"));
        Object all;
        try {
            all = game.get();
        } catch (ExecutionException e) {
            throw e.getCause() instanceof IOException io ? io : new IOException(e.getCause());
        }
        for (Object o : Kit.Json.list(all, "versions")) {
            Version v = new Version();
            v.id = Kit.Json.str(o, "id");
            String type = Kit.Json.str(o, "type"), t = Kit.Json.str(o, "releaseTime");
            v.date = t == null ? "" : t.substring(0, Math.min(10, t.length()));
            v.url = Kit.Json.str(o, "url");
            v.sha1 = Kit.Json.str(o, "sha1");
            v.kind = "release".equals(type) ? Kind.RELEASE : "snapshot".equals(type) ? Kind.SNAPSHOT : Kind.OLD;
            v.fabric = loads.contains(v.id);
            v.menu = v.fabric && c.clients.containsKey(v.id);
            if (v.kind == Kind.RELEASE && Kit.compare(v.id, OLDEST_FORGE) >= 0) {
                v.forge = Kit.Json.str(promos, v.id + "-recommended");
                if (v.forge == null) v.forge = Kit.Json.str(promos, v.id + "-latest");
            }
            v.neo = neos.get(v.id);
            c.versions.add(v);
        }
        return c;
    }

    /** Older ones can't start with the Java that the Minecraft Launcher uses for them today. */
    private static final String OLDEST_FORGE = "1.7.10";

    private static Future<Object> ask(String name, String url) {
        FutureTask<Object> f = new FutureTask<>(() -> Kit.cached(name, url));
        Thread.ofVirtual().start(f);
        return f;
    }

    /** One slow server doesn't hold up the rest: after a while the list from last time will do. Null when there is none at all. */
    private static Object got(Future<Object> f, String name) throws InterruptedException {
        try {
            return f.get(9, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            return Kit.last(name);
        }
    }

    /**
     * NeoForge's own numbers say which Minecraft they are for: 21.1.90 is for 1.21.1, 21.0.5 for 1.21, 26.4.1.4 for 26.4.1 and 26.4.0.15
     * for 26.4. The newest finished build wins; one that is still a beta only counts when there is nothing else.
     */
    static Map<String, String> neoforge(List<?> builds) {
        Map<String, String> best = new HashMap<>();
        for (Object o : builds) {
            String b = o.toString();
            if (!b.matches("\\d+\\.\\d+\\.\\d+(\\.\\d+)?(-beta)?")) continue;
            String[] p = b.replace("-beta", "").split("\\.");
            boolean old = Integer.parseInt(p[0]) < 26;
            if (p.length != (old ? 3 : 4)) continue;
            String mc = old ? "1." + p[0] + (p[1].equals("0") ? "" : "." + p[1]) : p[0] + "." + p[1] + (p[2].equals("0") ? "" : "." + p[2]);
            best.merge(mc, b, (x, y) -> x.contains("beta") != y.contains("beta") ? x.contains("beta") ? y : x : Kit.compare(x, y) >= 0 ? x : y);
        }
        return best;
    }

    Version find(String id) {
        for (Version v : versions) if (v.id.equals(id)) return v;
        return null;
    }

    /** The newest version that can be played with this: a finished one, if there is any. */
    Version best(Loader l) {
        for (Version v : versions) if (v.with(l) && v.kind == Kind.RELEASE) return v;
        for (Version v : versions) if (v.with(l)) return v;
        return null;
    }
}
