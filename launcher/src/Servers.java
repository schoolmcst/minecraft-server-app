// The player's servers: the same list that Minecraft shows under Multiplayer (servers.dat), who is playing there right now, and which
// Minecraft version each of them wants.

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Servers {
    private Servers() { }

    static final class Server {
        String name, ip, icon; // the picture as Base64, from the last time somebody asked
        volatile Ping.Status now;  // null: not reached, or nobody asked yet
        volatile boolean asked;    // there was an answer, or none came

        /** "Alex and Sam are on", "3 playing", "Nobody is playing", "Can't be reached"; an empty text while nobody knows. */
        String who() {
            Ping.Status s = now;
            if (s == null) return asked ? "Can't be reached" : "";
            if (s.online() == 0) return "Nobody is playing";
            List<String> n = s.names();
            if (n.size() < s.online() || n.size() > 3) return grouped(s.online()) + " playing";
            return switch (n.size()) {
                case 1 -> n.get(0) + " is on";
                case 2 -> n.get(0) + " and " + n.get(1) + " are on";
                default -> n.get(0) + ", " + n.get(1) + " and " + n.get(2) + " are on";
            };
        }
    }

    static String grouped(long n) { return String.format(Locale.ENGLISH, "%,d", n); }

    private static Path file(Setup s) { return s.place().resolve("servers.dat"); }

    static List<Server> all(Setup s) { return all(s.place()); }

    /** What was found out about an address stays for all lists it is in. */
    private static final Map<String, Server> SEEN = Collections.synchronizedMap(new HashMap<>());

    static List<Server> all(Path game) {
        List<Server> out = new ArrayList<>();
        try {
            if (!(Nbt.read(game.resolve("servers.dat")).get("servers") instanceof List<?> l)) return out;
            for (Object o : l) {
                if (!(o instanceof Map<?, ?> m) || !(m.get("ip") instanceof String ip) || ip.isBlank() || Byte.valueOf((byte) 1).equals(m.get("hidden"))) continue;
                Server v = new Server();
                v.ip = ip.trim();
                v.name = m.get("name") instanceof String n && !n.isBlank() ? n.replaceAll("§.", "").trim() : v.ip;
                if (m.get("icon") instanceof String i && !i.isBlank()) v.icon = i.replaceAll("\\s", "");
                Server before = SEEN.get(v.ip.toLowerCase(Locale.ROOT));
                if (before != null) {
                    v.now = before.now;
                    v.asked = before.asked;
                    if (before.now != null && before.now.icon() != null) v.icon = before.now.icon();
                }
                out.add(v);
            }
        } catch (IOException | RuntimeException ignored) { } // no list yet
        return out;
    }

    /** Asks a server how it is. Takes up to some seconds. */
    static void ask(Server v, String mc) {
        try {
            v.now = Ping.ask(v.ip, protocol(mc));
            if (v.now.icon() != null) v.icon = v.now.icon();
        } catch (IOException e) {
            v.now = null;
        }
        v.asked = true;
        SEEN.put(v.ip.toLowerCase(Locale.ROOT), v);
    }

    // ------------------------------------------------------------------ changing the list

    static void add(Setup s, String name, String ip) throws IOException {
        Map<String, Object> root = root(s);
        Nbt.Row l = (Nbt.Row) root.get("servers");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("ip", ip);
        l.add(m);
        keep(s, root);
    }

    static void remove(Setup s, Server v) throws IOException {
        Map<String, Object> root = root(s);
        ((Nbt.Row) root.get("servers")).removeIf(o -> o instanceof Map<?, ?> m && m.get("ip") instanceof String ip && ip.trim().equals(v.ip) && !Byte.valueOf((byte) 1).equals(m.get("hidden")));
        keep(s, root);
    }

    private static Map<String, Object> root(Setup s) throws IOException {
        Map<String, Object> root = Files.exists(file(s)) ? Nbt.read(file(s)) : new LinkedHashMap<>();
        if (!(root.get("servers") instanceof Nbt.Row r) || r.isEmpty()) root.put("servers", new Nbt.Row(10));
        return root;
    }

    /** Minecraft keeps the list from before, too, under this name. */
    private static void keep(Setup s, Map<String, Object> root) throws IOException {
        Path f = file(s);
        if (Files.exists(f)) Files.copy(f, f.resolveSibling("servers.dat_old"), StandardCopyOption.REPLACE_EXISTING);
        Nbt.write(f, root, false);
    }

    /** The one that was played on last, or else the first; null without any. */
    static Server last(Setup s, List<Server> all) {
        if (all.isEmpty()) return null;
        String mine = Kit.get("server", ""), game = "";
        long when = Long.parseLong(Kit.get("server.when", "0"));
        try { // OXYGEN's menu in the game remembers it, too
            Object o = Kit.Json.parse(Files.readString(Kit.MINECRAFT.resolve("config").resolve("oxygen.json")));
            game = Objects.requireNonNullElse(Kit.Json.str(o, "last.server.ip"), "");
            if (Kit.Json.get(o, "last.server.when") instanceof Number n && n.longValue() > when && all.stream().map(v -> v.ip).toList().contains(game)) mine = game;
        } catch (IOException | RuntimeException ignored) { }
        for (Server v : all) if (v.ip.equalsIgnoreCase(mine)) return v;
        return all.get(0);
    }

    static void played(Server v) {
        Kit.set("server", v.ip);
        Kit.set("server.when", String.valueOf(System.currentTimeMillis()));
    }

    // ------------------------------------------------------------------ which version it wants

    private static final Map<String, Integer> NUMBERS = new HashMap<>();

    /** The number that a Minecraft version tells a server; two versions with the same one can play together. -1 when it isn't known. */
    static synchronized int protocol(String mc) {
        if (NUMBERS.isEmpty()) try (InputStream in = Servers.class.getResourceAsStream("/protocols.txt")) {
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                String[] p = l.trim().split("\\s+");
                if (p.length >= 2 && p[1].matches("\\d+")) NUMBERS.put(p[0], Integer.parseInt(p[1]));
            }
        } catch (IOException | RuntimeException ignored) { }
        return NUMBERS.computeIfAbsent(mc, m -> { // newer than this OXYGEN: the game itself knows
            Path jar = Kit.MINECRAFT.resolve("versions").resolve(m).resolve(m + ".jar");
            if (!Files.exists(jar)) return -1;
            try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(jar.toFile()); InputStream in = z.getInputStream(z.getEntry("version.json"))) {
                return Kit.Json.get(Kit.Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)), "protocol_version") instanceof Number n ? n.intValue() : -1;
            } catch (IOException | RuntimeException e) {
                return -1;
            }
        });
    }

    private static final Pattern NUMBER = Pattern.compile("(?<![\\d.])(1\\.\\d{1,2}|[2-9]\\d\\.\\d{1,2})(\\.(\\d{1,2}|[xX]))?(?![\\d.])"), TO = Pattern.compile("\\s*(-|–|to|->|→)\\s*");

    /** Whether the server's own words ("Paper 1.21.11", "1.8.x-26.4") have this version in them. */
    static boolean says(String words, String mc) {
        Matcher m = NUMBER.matcher(words);
        String from = null;
        int end = 0;
        while (m.find()) {
            String low = m.group(1) + (m.group(3) == null ? "" : m.group(3).equalsIgnoreCase("x") ? ".0" : "." + m.group(3)), high = m.group(3) != null && m.group(3).equalsIgnoreCase("x") ? m.group(1) + ".99" : low;
            if (mc.equals(low) || Kit.compare(mc, low) >= 0 && Kit.compare(mc, high) <= 0) return true;
            if (from != null && TO.matcher(words.substring(end, m.start())).matches() && Kit.compare(mc, from) >= 0 && Kit.compare(mc, high) <= 0) return true;
            from = low;
            end = m.end();
        }
        return false;
    }

    /** The version to join with: the chosen one if the server takes it or nobody knows, otherwise the newest one that it does take. */
    static Catalog.Version fit(Catalog c, Catalog.Version now, Ping.Status s) {
        if (s == null) return now;
        int mine = protocol(now.id);
        if (mine > 0 && s.protocol() == mine || says(s.version(), now.id)) return now;
        if (mine < 0 && s.protocol() <= 0) return now;
        for (Catalog.Version v : c.versions) if (v.kind == Catalog.Kind.RELEASE && s.protocol() > 0 && protocol(v.id) == s.protocol()) return v;
        for (Catalog.Version v : c.versions) if (v.kind == Catalog.Kind.RELEASE && says(s.version(), v.id)) return v;
        return now;
    }

    /** What to join a server with. A modpack stays what it is; everything else changes to the version that the server wants, if that is another one. */
    static Setup fit(Catalog c, Setup now, Ping.Status s) {
        if (now.pack != null) return now;
        Catalog.Version v = fit(c, now.game, s);
        if (v == now.game) return now;
        boolean forge = now.loader == Loader.FORGE || now.loader == Loader.NEOFORGE;
        for (Loader l : now.loader == Loader.VANILLA ? List.of(Loader.VANILLA) : List.of(forge && !s.modded() ? Loader.OXYGEN : now.loader, Loader.OXYGEN, Loader.FABRIC, Loader.VANILLA)) if (v.with(l)) return new Setup(v, l);
        return now;
    }
}
