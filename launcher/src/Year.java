// A year of playing, from what Minecraft wrote down on this computer: its logs know when it was open, on which server or in which world, and
// how you died; the worlds count what was done in them. Nothing of it leaves the computer.

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.*;
import java.util.*;
import java.util.function.DoubleConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

final class Year {
    /** Where somebody played. {@code icon} is a picture for {@link Pictures}. */
    record Place(String name, boolean server, String icon, long seconds) { }

    final int year;
    String player;
    long seconds, walked, mined; // walked in meters
    int days, streak, deaths, advancements, pictures;
    final long[] months = new long[12], hours = new long[24]; // in seconds
    LocalDate best; // the day with the most
    long most;
    String killer, block; // what got you most often, and what you mined most; null when there is nothing
    int kills;
    List<Place> places = List.of();

    private Year(int year) { this.year = year; }

    private static final Pattern NAMED = Pattern.compile("(\\d{4}-\\d\\d-\\d\\d)-\\d+\\.log\\.gz"), TIME = Pattern.compile("(\\d\\d):(\\d\\d):(\\d\\d)");
    private static final long NOTHING = 4 * 3600, REST = 1800; // a computer that slept all night with the game open didn't play

    private static List<Path> logs() {
        List<Path> out = new ArrayList<>();
        for (Path p : PhotoPage.places().keySet()) out.add(p.resolve("logs"));
        Path home = Path.of(System.getProperty("oxygen.user", System.getProperty("user.home"))); // other clients keep them apart from Minecraft's
        for (String s : List.of(".lunarclient/offline/multiver/logs", ".lunarclient/logs/game", ".lunarclient/profiles/logs")) out.add(home.resolve(s));
        return out;
    }

    /** Whether there is something to tell about a year, without reading it all. */
    static boolean any(int year) {
        int n = 0;
        for (Path p : logs()) try (Stream<Path> l = Files.list(p)) {
            n += (int) l.filter(f -> f.getFileName().toString().startsWith(year + "-")).limit(50).count();
        } catch (IOException ignored) { }
        return n >= 3;
    }

    static Year look(int year, DoubleConsumer share) {
        Year y = new Year(year);
        List<Path> files = new ArrayList<>();
        for (Path p : logs()) try (Stream<Path> l = Files.list(p)) {
            files.addAll(l.filter(f -> f.getFileName().toString().equals("latest.log") || f.getFileName().toString().startsWith(year + "-") && NAMED.matcher(f.getFileName().toString()).matches()).sorted().toList());
        } catch (IOException ignored) { }
        List<long[]> open = new ArrayList<>(); // from when to when, in seconds
        Map<String, Long> where = new HashMap<>();
        Map<String, Integer> how = new HashMap<>();
        Set<String> seen = new HashSet<>();
        int n = 0;
        for (Path f : files) {
            share.accept(0.9 * n++ / files.size());
            try {
                Log g = new Log(f);
                if (g.last < 0) continue;
                long from = g.start + g.first, to = g.start + g.last;
                if (!seen.add(from + " " + to)) continue; // the same one twice
                if (g.player != null) y.player = g.player;
                long a = LocalDate.of(year, 1, 1).toEpochDay() * 86400, b = LocalDate.of(year + 1, 1, 1).toEpochDay() * 86400;
                for (long[] q : g.open) if (Math.min(b, g.start + q[1]) > Math.max(a, g.start + q[0])) open.add(new long[]{Math.max(a, g.start + q[0]), Math.min(b, g.start + q[1])});
                for (Stay q : g.stays) {
                    long s = Math.min(b, g.start + q.to) - Math.max(a, g.start + q.from);
                    if (s > 0) where.merge(q.place, s, Long::sum);
                }
                if (from < a || from >= b) continue;
                g.how.forEach((k, v) -> how.merge(k, v, Integer::sum));
                y.deaths += g.deaths;
                y.advancements += g.advancements;
            } catch (IOException | RuntimeException ignored) { } // a damaged one
        }
        y.count(open);
        y.names(where);
        how.entrySet().stream().max(Map.Entry.comparingByValue()).ifPresent(e -> {
            y.killer = e.getKey();
            y.kills = e.getValue();
        });
        y.worlds();
        y.pictures();
        share.accept(1);
        return y;
    }

    /** Adds the times up. Two games at once count only once. */
    private void count(List<long[]> open) {
        open.sort(Comparator.comparingLong(q -> q[0]));
        Map<Long, Long> perDay = new TreeMap<>();
        long end = Long.MIN_VALUE;
        for (long[] q : open) {
            for (long t = Math.max(q[0], end); t < q[1]; ) { // hour by hour
                long to = Math.min(q[1], (Math.floorDiv(t, 3600L) + 1) * 3600), day = Math.floorDiv(t, 86400L);
                seconds += to - t;
                perDay.merge(day, to - t, Long::sum);
                months[LocalDate.ofEpochDay(day).getMonthValue() - 1] += to - t;
                hours[(int) (Math.floorMod(t, 86400L) / 3600)] += to - t;
                t = to;
            }
            end = Math.max(end, q[1]);
        }
        long before = Long.MIN_VALUE;
        int row = 0;
        for (Map.Entry<Long, Long> e : perDay.entrySet()) {
            if (e.getValue() < 120) continue; // opened by accident
            days++;
            row = e.getKey() == before + 1 ? row + 1 : 1;
            before = e.getKey();
            streak = Math.max(streak, row);
            if (e.getValue() > most) {
                most = e.getValue();
                best = LocalDate.ofEpochDay(e.getKey());
            }
        }
    }

    /** Gives the places the names that the player knows them by. */
    private void names(Map<String, Long> where) {
        Map<String, Servers.Server> known = new HashMap<>();
        Map<String, String> icons = new HashMap<>();
        for (Path p : PhotoPage.places().keySet()) {
            for (Servers.Server v : Servers.all(p)) {
                Ping.Place at = Ping.Place.of(v.ip);
                known.putIfAbsent(at.host().toLowerCase(Locale.ROOT) + " " + at.port(), v);
                known.putIfAbsent(at.host().toLowerCase(Locale.ROOT), v);
            }
            for (Worlds.World w : Worlds.all(p)) icons.putIfAbsent(w.name, w.icon());
        }
        Map<String, Place> all = new HashMap<>();
        where.forEach((k, v) -> {
            Place p;
            if (k.startsWith("world ")) p = new Place(k.substring(6), false, icons.get(k.substring(6)), v);
            else {
                String at = k.substring(7).toLowerCase(Locale.ROOT), host = at.replaceFirst("\\.? \\d+$", "");
                Servers.Server s = known.getOrDefault(at, known.get(host));
                String name = s != null ? s.name : host.matches("localhost|127\\..*|192\\.168\\..*|10\\..*|172\\.(1[6-9]|2\\d|3[01])\\..*|0\\.0\\.0\\.0") ? "Your own server" : host.replaceFirst("^(play|mc|www|join|hub)\\.", "");
                p = new Place(name, true, s == null || s.icon == null ? null : "base64:" + s.icon, v);
            }
            all.merge((p.server ? "s" : "w") + p.name, p, (x, z) -> new Place(x.name, x.server, x.icon != null ? x.icon : z.icon, x.seconds + z.seconds));
        });
        places = all.values().stream().sorted(Comparator.comparingLong(p -> -p.seconds())).toList();
    }

    // ------------------------------------------------------------------ one log

    private static final Pattern CONNECT = Pattern.compile("Connecting to (\\S+?),? (\\d+)"), LEVEL = Pattern.compile("ServerLevel\\[(.+?)]"), USER = Pattern.compile("Setting user: (\\w+)");
    private static final Pattern DONE = Pattern.compile(" has (made the advancement|completed the challenge|reached the goal|just earned the achievement) \\[");
    private static final Pattern DIED = Pattern.compile("(was slain by|was shot by|was killed|was blown up by|blew up|drowned|died|hit the ground too hard|fell |was doomed to fall|burned to death|went up in flames|walked into|was burn|tried to swim in lava|discovered the floor was lava|"
            + "suffocated in a wall|was squi|was squashed|starved to death|was pricked to death|was poked to death|froze to death|was frozen to death|withered away|was impaled|was skewered|was stung to death|was fireballed|was pummeled|was struck by lightning|went off with a bang|"
            + "experienced kinetic energy|didn't want to live|left the confines of this world|was obliterated|was roasted|was smashed by|was speared by)(.*)");

    /** On one server or in one world, from when to when. */
    private record Stay(String place, long from, long to) { }

    /** What stands in one file, in seconds from the first midnight in it. */
    private static final class Log {
        final List<long[]> open = new ArrayList<>();
        final List<Stay> stays = new ArrayList<>();
        final Map<String, Integer> how = new HashMap<>();
        String player;
        long start, first = -1, last = -1;
        int deaths, advancements;

        Log(Path f) throws IOException {
            Matcher named = NAMED.matcher(f.getFileName().toString());
            boolean dated = named.matches();
            String place = null;
            long since = 0, from = 0;
            try (InputStream raw = Files.newInputStream(f); BufferedReader in = new BufferedReader(new InputStreamReader(dated ? new GZIPInputStream(raw, 1 << 15) : raw, StandardCharsets.UTF_8), 1 << 15)) {
                for (String l; (l = in.readLine()) != null; ) {
                    if (l.length() < 12 || l.charAt(0) != '[') continue;
                    Matcher m = TIME.matcher(l).region(1, Math.min(l.length(), 28));
                    if (!m.find()) continue;
                    long t = Integer.parseInt(m.group(1)) * 3600L + Integer.parseInt(m.group(2)) * 60 + Integer.parseInt(m.group(3));
                    if (first < 0) first = last = from = t;
                    t += Math.floorDiv(last, 86400L) * 86400;
                    if (t < last - 7200) t += 86400; // midnight; a smaller step back is the clock being changed, or two games writing into one file
                    t = Math.max(t, last);
                    if (t - last > NOTHING) {
                        open.add(new long[]{from, last + REST});
                        if (place != null) stays.add(new Stay(place, since, last + REST));
                        from = since = t;
                    }
                    last = t;
                    int said = l.indexOf("[CHAT] ");
                    if (said >= 0) {
                        if (player != null) chat(l.substring(said + 7).replaceAll("§.", ""));
                        continue;
                    }
                    String next = place;
                    if (l.contains("Connecting to ") && (m = CONNECT.matcher(l)).find()) next = "server " + m.group(1) + " " + m.group(2);
                    else if (l.contains("Starting integrated minecraft server")) next = "world ?";
                    else if (l.contains("ServerLevel[") && "world ?".equals(place) && (m = LEVEL.matcher(l)).find()) {
                        place = next = "world " + m.group(1); // its name comes a moment later
                    } else if (l.contains("Stopping singleplayer server") || l.contains("]: Stopping server")) next = null;
                    else if (player == null && (m = USER.matcher(l)).find()) player = m.group(1);
                    if (Objects.equals(next, place)) continue;
                    if (place != null) stays.add(new Stay(place, since, t));
                    place = next;
                    since = t;
                }
            }
            if (first < 0) return;
            if (place != null) stays.add(new Stay(place, since, last));
            stays.removeIf(q -> q.place.equals("world ?"));
            open.add(new long[]{from, last});
            start = dated ? LocalDate.parse(named.group(1)).toEpochDay() * 86400
                    : LocalDateTime.ofInstant(Files.getLastModifiedTime(f).toInstant(), ZoneId.systemDefault()).toEpochSecond(ZoneOffset.UTC) - last;
        }

        private void chat(String s) {
            if (!s.startsWith(player + " ")) return;
            String what = s.substring(player.length() + 1);
            if (DONE.matcher(s).find()) advancements++;
            Matcher m = DIED.matcher(what);
            if (!m.lookingAt()) return;
            deaths++;
            how.merge(cause(what), 1, Integer::sum);
        }
    }

    /** What it was, as a short word: "Zombie", "falling", "lava". */
    static String cause(String s) {
        if (s.contains("lava")) return "lava";
        if (s.matches("(hit the ground|fell |was doomed to fall|experienced kinetic).*") && !s.contains("out of the world")) return "falling";
        if (s.contains("out of the world") || s.contains("confines of this world")) return "the void";
        if (s.startsWith("drowned")) return "water";
        if (s.contains("flames") || s.contains("burn") || s.contains("fire")) return s.contains("fireballed by ") ? who(s) : "fire";
        if (s.startsWith("starved")) return "hunger";
        if (s.contains("suffocated")) return "walls";
        if (s.contains(" by ")) return who(s);
        if (s.startsWith("blew up")) return "explosions";
        if (s.contains("pricked")) return "cactuses";
        return "bad luck";
    }

    private static String who(String s) { return s.substring(s.indexOf(" by ") + 4).replaceFirst("( using | with | while | whilst ).*$", "").replaceFirst("^(an?|the) ", "").trim(); }

    // ------------------------------------------------------------------ the worlds and the pictures

    /** What was done in worlds that were made in this year: those numbers can't be split by date. */
    private void worlds() {
        Map<String, Long> blocks = new HashMap<>();
        for (Path p : PhotoPage.places().keySet()) try (Stream<Path> l = Files.list(p.resolve("saves"))) {
            for (Path w : l.filter(Files::isDirectory).toList()) {
                if (Files.readAttributes(w, BasicFileAttributes.class).creationTime().toInstant().atZone(ZoneId.systemDefault()).getYear() != year) continue;
                Object best = null;
                long much = -1;
                for (String s : List.of("stats", "players/stats")) try (Stream<Path> all = Files.list(w.resolve(s))) {
                    for (Path f : all.filter(x -> x.toString().endsWith(".json")).toList()) { // in a world for friends the one who was there longest is you
                        Object o = Kit.Json.get(Kit.Json.parse(Files.readString(f)), "stats");
                        long t = number(o, "minecraft:custom", "minecraft:play_time") + number(o, "minecraft:custom", "minecraft:play_one_minute");
                        if (t <= much) continue;
                        much = t;
                        best = o;
                    }
                } catch (IOException ignored) { }
                if (best == null) continue;
                long cm = 0;
                if (Kit.Json.get(best, "minecraft:custom") instanceof Map<?, ?> m) for (Map.Entry<?, ?> e : m.entrySet()) if (e.getKey().toString().endsWith("_one_cm") && !e.getKey().toString().contains("fall") && e.getValue() instanceof Number q) cm += q.longValue();
                walked += cm / 100;
                if (Kit.Json.get(best, "minecraft:mined") instanceof Map<?, ?> m) m.forEach((k, v) -> { if (v instanceof Number q) blocks.merge(k.toString(), q.longValue(), Long::sum); });
            }
        } catch (IOException ignored) { }
        for (long v : blocks.values()) mined += v;
        blocks.entrySet().stream().max(Map.Entry.comparingByValue()).ifPresent(e -> block = e.getKey().replaceFirst("^.*:", "").replace('_', ' '));
    }

    private static long number(Object o, String... path) { return Kit.Json.get(o, path) instanceof Number n ? n.longValue() : 0; }

    private void pictures() {
        for (Path p : PhotoPage.places().keySet()) try (Stream<Path> l = Files.list(p.resolve("screenshots"))) {
            pictures += (int) l.filter(f -> f.getFileName().toString().startsWith(year + "-") && f.toString().endsWith(".png")).count();
        } catch (IOException ignored) { }
    }

    /** "6 h 12 min", "214 hours", "45 minutes". */
    static String span(long s, boolean exact) {
        long h = s / 3600, m = s / 60 % 60;
        return h == 0 ? m + (m == 1 ? " minute" : " minutes") : exact && h < 10 ? h + " h" + (m > 0 ? " " + m + " min" : "") : Servers.grouped(Math.round(s / 3600.0)) + (Math.round(s / 3600.0) == 1 ? " hour" : " hours");
    }
}
