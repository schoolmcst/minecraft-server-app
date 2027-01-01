// Modrinth, the place where mods and modpacks come from: searching, and which file fits which version. Needs no account.

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

final class Modrinth {
    private Modrinth() { }

    /** A mod or a modpack as the search shows it. {@code picture} is a large one, if there is any. */
    record Hit(String id, String slug, String title, String author, String text, long downloads, String icon, List<String> loaders, List<String> versions, String picture) { }

    record Found(List<Hit> hits, int all) { }

    /** A file to download, and how to know that it is the right one. */
    record Need(String project, String name, String url, String kind, String sum, long size) { }

    /** {@code type} is "mod", "modpack", "shader" or "resourcepack". Without a loader or a version it looks through everything. */
    static Found search(String type, String q, String category, Loader l, String mc, int from) throws IOException, InterruptedException {
        StringBuilder f = new StringBuilder("[[\"project_type:" + type + "\"]");
        if (l != null) f.append(",[\"categories:").append(l.mods()).append(l == Loader.QUILT ? "\",\"categories:fabric" : "").append("\"]");
        if (mc != null) f.append(",[\"versions:").append(mc).append("\"]");
        if (category != null) f.append(",[\"categories:").append(category).append("\"]");
        f.append(",[\"client_side:required\",\"client_side:optional\",\"client_side:unknown\"]");
        if (type.equals("mod") && category == null && q.isBlank()) f.append(",[\"categories!=library\"]"); // those come by themselves when a mod needs them
        if (type.equals("shader")) f.append(",[\"categories:iris\"]");
        if (type.equals("resourcepack") && q.isBlank()) f.append(",[\"categories!=locale\"]"); // translations
        Object r = Kit.Json.parse(Kit.text(Catalog.MODRINTH + "/search?limit=30&offset=" + from + "&index=" + (q.isBlank() ? "downloads" : "relevance") + "&query=" + Kit.enc(q) + "&facets=" + Kit.enc(f + "]")));
        List<Hit> out = hits(r);
        return new Found(out, Kit.Json.get(r, "total_hits") instanceof Number n ? n.intValue() : out.size());
    }

    private static List<Hit> hits(Object r) {
        List<Hit> out = new ArrayList<>();
        for (Object h : Kit.Json.list(r, "hits")) {
            List<String> loaders = new ArrayList<>(), versions = new ArrayList<>();
            for (Object c : Kit.Json.list(h, "categories")) if (Loader.of(c.toString(), null) != null) loaders.add(c.toString());
            for (Object v : Kit.Json.list(h, "versions")) versions.add(v.toString());
            out.add(new Hit(Kit.Json.str(h, "project_id"), Kit.Json.str(h, "slug"), Kit.Json.str(h, "title"), Kit.Json.str(h, "author"), Kit.Json.str(h, "description"),
                    Kit.Json.get(h, "downloads") instanceof Number n ? n.longValue() : 0, Kit.Json.str(h, "icon_url"), loaders, versions,
                    Kit.Json.str(h, "featured_gallery") != null ? Kit.Json.str(h, "featured_gallery") : Kit.Json.list(h, "gallery").isEmpty() ? null : Kit.Json.list(h, "gallery").get(0).toString()));
        }
        return out;
    }

    /** These mods, as far as there are any for this loader and this Minecraft, in no order. */
    static List<Hit> these(List<String> ids, Loader l, String mc) throws IOException, InterruptedException {
        StringBuilder f = new StringBuilder("[[");
        for (String id : ids) f.append(f.length() > 2 ? "," : "").append("\"project_id:").append(id).append('"');
        f.append("],[\"categories:").append(l.mods()).append(l == Loader.QUILT ? "\",\"categories:fabric" : "").append("\"],[\"versions:").append(mc).append("\"]]");
        return hits(Kit.Json.parse(Kit.text(Catalog.MODRINTH + "/search?limit=100&facets=" + Kit.enc(f.toString()))));
    }

    /** Some mods have another one inside, and the game doesn't start when that is there twice: Embeddium has Rubidium, UniMixins has GTNHMixins. */
    private static final Map<String, String> INSIDE = Map.of("4ZqxOvjD", "sk9rgfiA", "8nh1ehhB", "ghjoiQAl");

    /** Whether one of these has the mod inside. */
    static boolean inside(String project, Collection<String> have) { return INSIDE.containsKey(project) && have.contains(INSIDE.get(project)); }

    /** Whether a mod is among these, or inside one of them. */
    static boolean there(String project, Collection<String> have) { return have.contains(project) || inside(project, have); }

    /** All versions of a mod for this loader and this Minecraft, the newest first. */
    static List<?> versions(String project, Loader l, String mc) throws IOException, InterruptedException { return versions(project, l.mods(), mc); }

    /** The same for shaders ("iris") and texture packs ("minecraft"). */
    static List<?> versions(String project, String loader, String mc) throws IOException, InterruptedException {
        String kinds = loader.equals("quilt") ? "[\"quilt\",\"fabric\"]" : "[\"" + loader + "\"]";
        return Kit.Json.list(Kit.cached("files-" + project + "-" + loader + "-" + mc, Catalog.MODRINTH + "/project/" + Kit.enc(project) + "/version?loaders=" + Kit.enc(kinds) + "&game_versions=" + Kit.enc("[\"" + mc + "\"]")));
    }

    /** All versions of a modpack, the newest first. */
    static List<?> all(String project) throws IOException, InterruptedException { return Kit.Json.list(Kit.cached("files-" + project, Catalog.MODRINTH + "/project/" + Kit.enc(project) + "/version")); }

    /** The newest finished one, or the newest at all; null when there is none. */
    static Object best(List<?> versions) {
        for (Object o : versions) if ("release".equals(Kit.Json.str(o, "version_type"))) return o;
        return versions.isEmpty() ? null : versions.get(0);
    }

    static Object version(String id) throws IOException, InterruptedException { return Kit.cached("exact-" + id, Catalog.MODRINTH + "/version/" + Kit.enc(id)); }

    /** What a mod needs to run: the project, and the exact version if it says so. */
    static Map<String, String> needs(Object version) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Object d : Kit.Json.list(version, "dependencies")) if ("required".equals(Kit.Json.str(d, "dependency_type")) && Kit.Json.str(d, "project_id") != null) out.put(Kit.Json.str(d, "project_id"), Kit.Json.str(d, "version_id"));
        return out;
    }

    /** The file of a version; null for none. */
    static Need file(Object version) {
        Object best = null;
        for (Object f : Kit.Json.list(version, "files")) if (best == null || Boolean.TRUE.equals(Kit.Json.get(f, "primary"))) best = f;
        if (best == null) return null;
        String name = Path.of(Kit.Json.str(best, "filename").replace('\\', '/')).getFileName().toString();
        return new Need(Kit.Json.str(version, "project_id"), name, Kit.Json.str(best, "url"), "SHA-512", Kit.Json.str(best, "hashes", "sha512"), Kit.Json.get(best, "size") instanceof Number n ? n.longValue() : 1);
    }

    /** Which versions these files are, by their SHA-1 checksums. What Modrinth doesn't know is left out. */
    static Map<String, Object> known(Collection<String> sums) throws IOException, InterruptedException {
        Map<String, Object> out = new HashMap<>();
        if (sums.isEmpty()) return out;
        Object r = Kit.post(Catalog.MODRINTH + "/version_files", Map.of("hashes", List.copyOf(sums), "algorithm", "sha1"));
        if (r instanceof Map<?, ?> m) m.forEach((k, v) -> out.put(k.toString(), v));
        return out;
    }

    /** The newest versions of these files for this loader and this Minecraft. */
    static Map<String, Object> newer(Collection<String> sums, Loader l, String mc) throws IOException, InterruptedException {
        Map<String, Object> out = new HashMap<>();
        if (sums.isEmpty()) return out;
        Object r = Kit.post(Catalog.MODRINTH + "/version_files/update", Map.of("hashes", List.copyOf(sums), "algorithm", "sha1", "loaders", l == Loader.QUILT ? List.of("quilt", "fabric") : List.of(l.mods()), "game_versions", List.of(mc)));
        if (r instanceof Map<?, ?> m) m.forEach((k, v) -> out.put(k.toString(), v));
        return out;
    }

    /** Several projects at once, by their ids. */
    static Map<String, Object> projects(Collection<String> ids) throws IOException, InterruptedException {
        Map<String, Object> out = new HashMap<>();
        if (ids.isEmpty()) return out;
        for (Object p : Kit.Json.parse(Kit.text(Catalog.MODRINTH + "/projects?ids=" + Kit.enc(Kit.Json.write(List.copyOf(ids), "").replaceAll("\\s", "")))) instanceof List<?> l ? l : List.of()) out.put(Kit.Json.str(p, "id"), p);
        return out;
    }

    /** 12.3M, 450K. */
    static String count(long n) {
        return n >= 10_000_000 ? n / 1_000_000 + "M" : n >= 1_000_000 ? Math.round(n / 100_000.0) / 10.0 + "M" : n >= 1000 ? n / 1000 + "K" : String.valueOf(n);
    }
}
