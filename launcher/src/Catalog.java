// Which Minecraft versions exist, and what OXYGEN can do for each of them.

import java.io.IOException;
import java.util.*;

final class Catalog {
    static final String BASE = System.getProperty("oxygen.release", "https://raw.githubusercontent.com/schoolmcst/minecraft-server-app/oxygen/release/");
    static final String MOJANG = System.getProperty("oxygen.mojang", "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json");
    static final String FABRIC = System.getProperty("oxygen.fabric", "https://meta.fabricmc.net/v2/versions");
    static final String MODRINTH = System.getProperty("oxygen.modrinth", "https://api.modrinth.com/v2");

    enum Kind { RELEASE, SNAPSHOT, OLD }

    static final class Version {
        String id, date, url, sha1;
        Kind kind;
        boolean menu;    // OXYGEN's own menus, cosmetics and modded worlds
        boolean fabric;  // can load mods at all
        boolean boost;   // Sodium is out for it
        boolean shaders; // Iris is out for it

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
        Object rel = null;
        try {
            rel = Kit.cached("release", BASE + "version.json?t=" + System.currentTimeMillis() / 60000);
        } catch (IOException ignored) { } // the versions still start, only without OXYGEN's own menus
        if (Kit.Json.get(rel, "clients") instanceof Map<?, ?> m)
            m.forEach((k, v) -> c.clients.put(k.toString(), new Client(Kit.Json.str(v, "file"), Kit.Json.str(v, "sha256"), Kit.Json.str(v, "version"))));
        for (Object n : Kit.Json.list(rel, "notes")) c.notes.add(n.toString());
        c.reached = !c.clients.isEmpty();
        SignIn.use(Kit.Json.str(rel, "signin"));
        c.news = Kit.Json.str(rel, "launcher", "version") + " " + c.clients.values().stream().map(Client::version).toList();

        Set<String> fabric = new HashSet<>(), sodium = games("sodium"), iris = games("iris");
        try {
            for (Object o : Kit.Json.list(Kit.cached("fabric", FABRIC + "/game"))) fabric.add(Kit.Json.str(o, "version"));
        } catch (IOException ignored) { } // without it every version still starts, just plain
        for (Object o : Kit.Json.list(Kit.cached("mojang", MOJANG), "versions")) {
            Version v = new Version();
            v.id = Kit.Json.str(o, "id");
            String type = Kit.Json.str(o, "type"), t = Kit.Json.str(o, "releaseTime");
            v.date = t == null ? "" : t.substring(0, Math.min(10, t.length()));
            v.url = Kit.Json.str(o, "url");
            v.sha1 = Kit.Json.str(o, "sha1");
            v.kind = "release".equals(type) ? Kind.RELEASE : "snapshot".equals(type) ? Kind.SNAPSHOT : Kind.OLD;
            v.fabric = fabric.contains(v.id);
            v.menu = v.fabric && c.clients.containsKey(v.id);
            v.boost = v.fabric && sodium.contains(v.id);
            v.shaders = v.boost && iris.contains(v.id);
            c.versions.add(v);
        }
        return c;
    }

    private static Set<String> games(String project) throws InterruptedException {
        Set<String> s = new HashSet<>();
        try {
            for (Object o : Kit.Json.list(Kit.cached("modrinth-" + project, MODRINTH + "/project/" + project), "game_versions")) s.add(o.toString());
        } catch (IOException ignored) { }
        return s;
    }

    Version find(String id) {
        for (Version v : versions) if (v.id.equals(id)) return v;
        return null;
    }

    /** The newest version that has OXYGEN's own menus. */
    Version best() {
        for (Version v : versions) if (v.menu) return v;
        return versions.isEmpty() ? null : versions.get(0);
    }
}
