// A free plugin (or, on modded servers, mod) from Modrinth that the app puts on the server and keeps current by
// itself: installed and updated before a start while it's switched on, parked in "disabled" while it's off.
// Used for voice chat (Voice.java) and for letting newer games join (ViaVersion, below).

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.*;

final class Addon {
    /** What happened at a start. "number" is the version in people's words, "games" the newest Minecraft it knows. */
    record Result(Did did, String number, String games, String problem) { }

    enum Did { NOTHING, ADDED, UPDATED, PARKED, UNSUPPORTED, FAILED }

    private final String project, key, label, name;
    private final Pattern file;
    private final boolean newest;

    /**
     * @param project its name on Modrinth
     * @param key     where its settings are kept ("voice" keeps voice.version, voice.number)
     * @param name    what its jar is called here if its maker ever calls it something else
     * @param file    how its jar is called, also when the owner put it there by hand
     * @param newest  true if it has to know the newest Minecraft there is, even as a beta; otherwise finished versions first
     */
    Addon(String project, String key, String label, String name, String file, boolean newest) {
        this.project = project;
        this.key = key;
        this.label = label;
        this.name = name;
        this.file = Pattern.compile(file, Pattern.CASE_INSENSITIVE);
        this.newest = newest;
    }

    static Path folder() { return Kit.isFabric() ? Kit.mods() : Kit.plugins(); }

    List<Path> jars() { return jars(folder()); }

    boolean installed() { return !jars().isEmpty(); }

    /** The installed version, e.g. "2.6.25", or null. */
    String number() { return installed() ? Kit.get(key + ".number", null) : null; }

    private List<Path> jars(Path dir) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> file.matcher(p.getFileName().toString()).matches()).sorted().collect(Collectors.toList());
        } catch (IOException e) {
            return List.of();
        }
    }

    /** Before a start: makes the folder match the switch. Never throws; offline keeps what's there. */
    Result sync(boolean on, Kit.Progress p) {
        Path parked = folder().resolve("disabled");
        try {
            if (!on) {
                List<Path> have = jars();
                if (have.isEmpty()) return new Result(Did.NOTHING, null, null, null);
                Files.createDirectories(parked);
                for (Path j : have) Files.move(j, parked.resolve(j.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                return new Result(Did.PARKED, null, null, null);
            }
            Files.createDirectories(folder());
            // bring a parked copy back first, so it also works without internet
            boolean back = false;
            for (Path j : jars(parked)) {
                if (jars().isEmpty()) { Files.move(j, folder().resolve(j.getFileName()), StandardCopyOption.REPLACE_EXISTING); back = true; }
                else Files.deleteIfExists(j);
            }
            try {
                Result r = update(p);
                return r.did() == Did.NOTHING && back ? new Result(Did.ADDED, number(), Kit.get(key + ".games", null), null) : r;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return new Result(installed() ? Did.NOTHING : Did.FAILED, null, null, "cancelled");
            } catch (Exception e) {
                return new Result(installed() ? Did.NOTHING : Did.FAILED, null, null, Kit.describe(e));
            }
        } catch (IOException e) {
            return new Result(Did.FAILED, null, null, Kit.describe(e));
        }
    }

    private Result update(Kit.Progress p) throws IOException, InterruptedException {
        p.update("Checking " + label, -1);
        String loaders = Kit.isFabric() ? "[\"fabric\"]" : "[\"paper\",\"spigot\",\"bukkit\"]";
        List<?> versions = (List<?>) Kit.Json.parse(Kit.getString(Mods.API + "/project/" + project + "/version?include_changelog=false&loaders="
                + ModSource.enc(loaders) + "&game_versions=" + ModSource.enc("[\"" + Kit.mcVersion() + "\"]")));
        Object v = pick(versions, newest);
        List<Path> have = jars();
        if (v == null) return new Result(have.isEmpty() ? Did.UNSUPPORTED : Did.NOTHING, null, null, null);

        String id = Kit.Json.str(v, "id"), number = plain(Kit.Json.str(v, "version_number")), games = newestGame(v);
        if (!have.isEmpty() && id != null && id.equals(Kit.get(key + ".version", ""))) {
            for (int i = 1; i < have.size(); i++) Files.deleteIfExists(have.get(i));
            return new Result(Did.NOTHING, number, games, null);
        }
        Object f = null;
        for (Object o : Kit.Json.list(v, "files")) if (f == null || Boolean.TRUE.equals(Kit.Json.get(o, "primary"))) f = o;
        String called = f == null ? null : Kit.Json.str(f, "filename");
        if (called == null || !called.endsWith(".jar")) throw new IOException("no file to download");
        if (!file.matcher(called).matches() || called.contains("/") || called.contains("\\")) called = name + "-" + number + ".jar";

        Path target = folder().resolve(called);
        Path tmp = Kit.download(Kit.Json.str(f, "url"), target, "Downloading " + label, p);
        String sum = Kit.Json.str(f, "hashes", "sha1");
        if (sum == null || !sum.equalsIgnoreCase(Images.sha1(Files.readAllBytes(tmp)))) {
            Files.deleteIfExists(tmp);
            throw new IOException("the download was damaged");
        }
        for (Path old : have) if (!old.equals(target)) {
            Files.deleteIfExists(old);
            if (Kit.isFabric()) Kit.set("mod." + old.getFileName(), null);
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        Kit.set(key + ".version", id);
        Kit.set(key + ".number", number);
        Kit.set(key + ".games", games);
        if (Kit.isFabric()) Kit.set("mod." + called, Kit.Json.str(v, "project_id")); // so the Mods page knows it
        return new Result(have.isEmpty() ? Did.ADDED : Did.UPDATED, number, games, null);
    }

    /** Which version to take (the list is newest first): see the constructor. */
    static Object pick(List<?> versions, boolean newest) {
        String top = null;
        if (newest) for (Object v : versions) {
            String g = newestGame(v);
            if (g != null && (top == null || Updater.compare(g, top) > 0)) top = g;
        }
        Object first = null;
        for (Object v : versions) {
            if (top != null && !top.equals(newestGame(v))) continue;
            if ("release".equals(Kit.Json.str(v, "version_type"))) return v;
            if (first == null) first = v;
        }
        return first;
    }

    /** The newest finished Minecraft a version is made for. */
    static String newestGame(Object v) {
        String best = null;
        for (Object o : Kit.Json.list(v, "game_versions")) {
            String g = String.valueOf(o);
            if (g.matches("\\d+(\\.\\d+)+") && (best == null || Updater.compare(g, best) > 0)) best = g;
        }
        return best;
    }

    /** "bukkit-2.6.25" or "fabric-2.6.28+26.4.1" -> "2.6.25", "2.6.28" */
    static String plain(String number) {
        return number == null ? "" : number.replaceFirst("^(?i)(bukkit|paper|spigot|fabric)-", "").replaceFirst("\\+.*$", "").replaceFirst("(?i)-SNAPSHOT$", "");
    }

    // ------------------------------------------------------------------ newer games (ViaVersion)

    /** Lets Java games newer than the server join. Bedrock support (Geyser) plays as the newest Java game, so it needs this too. */
    static final Addon NEWER = new Addon("viaversion", "newer", "support for newer games", "ViaVersion", "ViaVersion.*\\.jar", true);

    static boolean newerApplies() { return Kit.hasServer() && !Kit.isFabric(); }

    static boolean newerOn() { return newerApplies() && Kit.getBool("newer.enabled", true); }

    /** Before a start. Returns a line for the activity feed, or null. */
    static String syncNewer(Kit.Progress p) {
        if (!newerApplies()) return null;
        Result r = NEWER.sync(newerOn(), p);
        return switch (r.did()) {
            case ADDED -> "Newer games can join now" + (r.games() == null ? "" : ", up to Minecraft " + r.games()) + ". Xbox, phone and console support needs this too.";
            case PARKED -> "Only games with the server's own Minecraft version can join now.";
            case FAILED -> "Couldn't add support for newer games: " + r.problem();
            default -> null;
        };
    }
}
