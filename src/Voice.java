// Voice chat: Simple Voice Chat (free, from Modrinth) on the server, with its own internet address from playit.gg so
// that friends far away can talk too. Java players need the mod in their own game (OXYGEN gets it with one click);
// everybody else, consoles and phones included, just plays as before. Setting "voice.enabled", on by default.

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.*;

final class Voice {
    private Voice() { }

    static final Addon ADDON = new Addon("simple-voice-chat", "voice", "voice chat", "voicechat-bukkit",
            "(simple-)?voicechat-(bukkit|paper|spigot|fabric)-.*\\.jar", false);
    static final String MOD_PAGE = "https://modrinth.com/mod/simple-voice-chat";
    static final int PORT = 24454;

    static boolean on() { return Kit.hasServer() && Kit.getBool("voice.enabled", true); }

    static void set(boolean on) { Kit.set("voice.enabled", on); }

    // ------------------------------------------------------------------ before a start

    /** Installs, updates or parks it. Returns a line for the activity feed, or null. */
    static String sync(Kit.Progress p) {
        if (!Kit.hasServer()) return null;
        started = false;
        talking.clear();
        Addon.Result r = ADDON.sync(on(), p);
        return switch (r.did()) {
            case ADDED -> "Voice chat is on. Java friends need the mod Simple Voice Chat" + (r.number() == null ? "" : " (" + r.number() + ")") + "; OXYGEN gets it with one click.";
            case UPDATED -> "Updated voice chat to " + r.number() + ".";
            case PARKED -> "Voice chat is off.";
            case UNSUPPORTED -> "Voice chat doesn't support Minecraft " + Kit.mcVersion() + " yet, so it's off for now.";
            case FAILED -> "Couldn't add voice chat: " + r.problem();
            default -> null;
        };
    }

    /** Right before the server launches: waits a moment for voice chat's own address if there's none yet, then writes it down. */
    static void prepare(Online online, Kit.Progress p) {
        if (!on() || !ADDON.installed()) return;
        if (online.sharing() && Online.voiceAddress() == null) {
            p.update("Getting an address for voice chat", -1);
            online.awaitVoice(20_000);
        }
        writeSettings(online.sharing() ? Online.voiceAddress() : null);
    }

    // ------------------------------------------------------------------ its settings file

    static Path settings() {
        return (Kit.isFabric() ? Kit.dir().resolve("config") : Kit.plugins()).resolve("voicechat").resolve("voicechat-server.properties");
    }

    /** The port voice chat listens on: the owner's own choice, if there is one in the file. */
    static int port() {
        Matcher m = Pattern.compile("(?m)^\\s*port\\s*[=:]\\s*(-?\\d+)\\s*$").matcher(text());
        int n = PORT;
        if (m.find()) try { n = Integer.parseInt(m.group(1)); } catch (NumberFormatException ignored) { }
        if (n == -1) { // "the same as the server's"
            try { n = Integer.parseInt(Setup.readProps().getOrDefault("server-port", "25565").trim()); } catch (NumberFormatException e) { n = 25565; }
        }
        return n > 0 && n < 65536 ? n : PORT;
    }

    private static String text() {
        try { return Files.readString(settings(), StandardCharsets.UTF_8).replace("\r\n", "\n"); } catch (IOException e) { return ""; }
    }

    /** The address players' games were told at the last start, "" if none; and whether the owner typed it in by hand. */
    static volatile String written = "";
    static volatile boolean byHand;

    /**
     * Tells voice chat its public address ("host:port"), or that it has none: then games use the address they joined
     * with, which is right on the same Wi-Fi. An address the owner typed in by hand stays. The rest of the file, which
     * voice chat makes and completes by itself, isn't touched.
     */
    static void writeSettings(String host) {
        String t = text(), before = value(t, "voice_host");
        byHand = !before.isEmpty() && !before.equals(Kit.get("voice.host", "")) && !before.equals(host);
        String now = byHand ? before : host != null ? host : "";
        written = now;
        if (byHand) return;
        if (!t.isEmpty() && before.equals(now)) { Kit.set("voice.host", host); return; }
        if (t.isEmpty()) t = "port=" + PORT + "\n";
        t = with(t, "voice_host", now);
        try {
            Files.createDirectories(settings().getParent());
            Files.writeString(settings(), t, StandardCharsets.UTF_8);
            Kit.set("voice.host", host);
        } catch (IOException ignored) { }
    }

    /** The value of a key in a settings file, "" if it isn't there. */
    static String value(String t, String key) {
        Matcher m = Pattern.compile("(?m)^[ \\t]*" + Pattern.quote(key) + "[ \\t]*[=:][ \\t]*(.*?)[ \\t]*$").matcher(t);
        return m.find() ? m.group(1).replace("\\:", ":").replace("\\=", "=") : "";
    }

    static String with(String t, String key, String value) {
        Matcher m = Pattern.compile("(?m)^[ \\t]*" + Pattern.quote(key) + "[ \\t]*[=:].*$").matcher(t);
        if (m.find()) return t.substring(0, m.start()) + key + "=" + value + t.substring(m.end());
        return t + (t.isEmpty() || t.endsWith("\n") ? "" : "\n") + key + "=" + value + "\n";
    }

    // ------------------------------------------------------------------ while the server runs

    /** True once voice chat said that it's listening. */
    static volatile boolean started;

    /** Players whose game is connected to voice chat right now (lower case, without the Bedrock dot). */
    static final Set<String> talking = ConcurrentHashMap.newKeySet();

    static boolean talks(String name) { return name != null && talking.contains(name.toLowerCase(Locale.ROOT)); }

    private static final Map<String, Long> warned = new ConcurrentHashMap<>();

    private static final Pattern LINE = Pattern.compile("^(?:\\(voicechat\\) )?(?:\\[voicechat\\] )?(.*)$");
    private static final Pattern CONNECTED = Pattern.compile("^Player (\\S+) \\([0-9a-fA-F-]{36}\\) successfully connected to voice chat");
    private static final Pattern WRONG = Pattern.compile("^Connected client (\\S+) has incompatible voice chat version");

    /** Reads voice chat's own lines. Returns true for every one of them: none goes into the activity feed as it is. */
    static boolean line(String msg, Server s) {
        if (!msg.startsWith("[voicechat] ") && !msg.startsWith("(voicechat) ")) return false;
        Matcher l = LINE.matcher(msg);
        String t = l.matches() ? l.group(1) : msg;
        if (t.startsWith("Voice chat server started")) {
            started = true;
            s.fireChange();
            return true;
        }
        Matcher c = CONNECTED.matcher(t);
        if (c.find()) {
            if (talking.add(c.group(1).toLowerCase(Locale.ROOT))) s.event(Server.Kind.INFO, Server.nice(c.group(1)) + " is in voice chat.");
            s.fireChange();
            return true;
        }
        Matcher w = WRONG.matcher(t);
        if (w.find()) {
            long now = System.currentTimeMillis();
            Long last = warned.put(w.group(1), now);
            String number = ADDON.number();
            if (last == null || now - last > 10 * 60_000) s.event(Server.Kind.WARN, Server.nice(w.group(1)) + " can't use voice chat yet: they need Simple Voice Chat"
                    + (number == null ? " in the server's version." : " " + number + "."));
            return true;
        }
        if (t.startsWith("Voice chat server error") || t.startsWith("Failed to bind")) {
            started = false;
            Long last = warned.put("", System.currentTimeMillis());
            if (last == null || System.currentTimeMillis() - last > 10 * 60_000)
                s.event(Server.Kind.WARN, "Voice chat couldn't start. Is something else on this PC using port " + port() + "?");
            s.fireChange();
        }
        return true;
    }

    static void left(String name) { talking.remove(name.toLowerCase(Locale.ROOT)); }

    // ------------------------------------------------------------------ in words, for the Play online page

    enum Light { OFF, READY, ON, PARTLY, TROUBLE }

    record Status(Light light, String text) { }

    static Status status(Online online, Server server) {
        if (!on()) return new Status(Light.OFF, "");
        boolean running = server.isRunning(), shared = online.sharing();
        String address = Online.voiceAddress();
        if (running && !started) return new Status(Light.TROUBLE, ADDON.installed() ? "Restart the server to turn it on." : "Gets added when you restart the server.");
        if (running && byHand) return new Status(Light.ON, "On, at the address you typed in yourself (" + written + ").");
        if (shared && online.voiceProblem() != null) return new Status(Light.PARTLY, online.voiceProblem());
        if (running) {
            if (!shared) return new Status(Light.PARTLY, "On for people on your Wi-Fi. Friends far away can talk once online play is on.");
            if (address == null) return new Status(Light.PARTLY, "On for people on your Wi-Fi. Getting an address for friends far away...");
            if (!address.equals(written)) return new Status(Light.PARTLY, "Restart the server once, then friends far away can talk, too.");
            return new Status(Light.ON, "On. Friends anywhere can talk.");
        }
        if (!ADDON.installed()) return new Status(Light.READY, "Gets added the next time the server starts.");
        return new Status(Light.READY, shared ? "Ready. Goes live when the server runs." : "Ready for people on your Wi-Fi. Friends far away can talk once online play is on.");
    }
}
