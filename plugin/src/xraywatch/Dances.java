// Dances of players with the OXYGEN client. Minecraft itself knows no dances, so a game that dances tells the server
// which one ("oxygen:dance", one word, empty = stopped) and the server passes it on to every OXYGEN game nearby, which
// then shows it on that player. Everybody else never gets such a message and sees the player standing as always.
//
//   game -> server   text: the dance's name, or empty when it's over
//   server -> game   UUID (16 bytes) of the dancer, text: the name or empty, int: milliseconds since it began
//   server -> game   "oxygen:server", once after joining. Text with lines "key=value": voice=<version of the voice chat>
//
// Running dances are repeated every two seconds: whoever walks up later sees them too, and a game that hears nothing
// for five seconds ends the dance by itself. Hidden players and spectators are never given away.

package xraywatch;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.messaging.Messenger;
import org.bukkit.plugin.messaging.PluginMessageListener;

final class Dances implements Listener, PluginMessageListener {
    static final String DANCE = "oxygen:dance", HELLO = "oxygen:server";
    /** How far away a dance is still passed on (players further away can't be seen anyway). */
    static final double REACH = 96;
    /** Ticks between two repeats of everything that's going on. */
    static final long AGAIN = 40;
    /** A game may say this many things at once, and then this many per second. */
    static final double BURST = 12, PER_SECOND = 4;

    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,24}");

    record Dancing(String name, long since) { }

    private static final class Talk {
        double left = BURST;
        long at;
    }

    private final XrayWatch plugin;
    private final Map<UUID, Talk> talk = new ConcurrentHashMap<>();
    final Map<UUID, Dancing> dancing = new ConcurrentHashMap<>();
    /** Version of the voice chat on this server, or empty (from the app). */
    final String voice;

    Dances(XrayWatch plugin, String voice) {
        this.plugin = plugin;
        this.voice = voice == null ? "" : voice.trim();
    }

    /** Opens the channels. */
    void on() {
        Messenger m = plugin.getServer().getMessenger();
        m.registerOutgoingPluginChannel(plugin, DANCE);
        m.registerOutgoingPluginChannel(plugin, HELLO);
        m.registerIncomingPluginChannel(plugin, DANCE, this);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, AGAIN, AGAIN);
    }

    /** True if this player's game is OXYGEN: it listens for dances. */
    static boolean oxygen(Player p) {
        try { return p.getListeningPluginChannels().contains(DANCE); } catch (Throwable t) { return false; }
    }

    // ------------------------------------------------------------------ from the games

    @Override public void onPluginMessageReceived(String channel, Player p, byte[] message) {
        if (!DANCE.equals(channel) || p == null || message == null) return;
        String name = text(message);
        if (name == null) return;
        if (plugin.getServer().isPrimaryThread()) take(p, name);
        else plugin.getServer().getScheduler().runTask(plugin, () -> take(p, name));
    }

    void take(Player p, String name) {
        if (!name.isEmpty() && !NAME.matcher(name).matches()) return;
        long now = System.currentTimeMillis();
        boolean tell = allowed(p.getUniqueId(), now);
        Dancing d = new Dancing(name, now);
        if (!name.isEmpty()) dancing.put(p.getUniqueId(), d);
        else if (dancing.remove(p.getUniqueId()) == null) return;
        if (tell) pass(p, d, now); // a game that talks too much is heard at the next repeat
    }

    private boolean allowed(UUID id, long now) {
        Talk t = talk.computeIfAbsent(id, u -> new Talk());
        t.left = Math.min(BURST, t.left + (t.at == 0 ? 0 : (now - t.at) / 1000.0 * PER_SECOND));
        t.at = now;
        if (t.left < 1) return false;
        t.left--;
        return true;
    }

    // ------------------------------------------------------------------ to the games

    /** Tells every OXYGEN game around this player. */
    private void pass(Player p, Dancing d, long now) {
        if (String.valueOf(p.getGameMode()).equals("SPECTATOR")) return;
        Location at = p.getLocation();
        byte[] message = null;
        for (Player o : plugin.getServer().getOnlinePlayers()) {
            if (o.getUniqueId().equals(p.getUniqueId()) || !oxygen(o) || !near(at, o.getLocation()) || !o.canSee(p)) continue;
            if (message == null) message = dance(p.getUniqueId(), d.name(), (int) Math.min(Integer.MAX_VALUE, Math.max(0, now - d.since())));
            o.sendPluginMessage(plugin, DANCE, message);
        }
    }

    private static boolean near(Location a, Location b) {
        if (a == null || b == null || !Objects.equals(a.getWorld(), b.getWorld())) return false;
        double x = a.getX() - b.getX(), z = a.getZ() - b.getZ();
        return x * x + z * z <= REACH * REACH;
    }

    void tick() {
        if (dancing.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Dancing> e : dancing.entrySet()) {
            Player p = plugin.getServer().getPlayer(e.getKey());
            if (p == null || !p.isOnline()) { dancing.remove(e.getKey()); continue; }
            pass(p, e.getValue(), now);
        }
    }

    // ------------------------------------------------------------------ coming and going

    /** An OXYGEN game says that it listens: tell it what this server has. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onListen(PlayerRegisterChannelEvent e) {
        if (HELLO.equals(e.getChannel()) && e.getPlayer() != null)
            e.getPlayer().sendPluginMessage(plugin, HELLO, write(hello()));
    }

    String hello() { return voice.isEmpty() ? "" : "voice=" + voice + "\n"; }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        if (e.getPlayer() == null) return;
        dancing.remove(e.getPlayer().getUniqueId());
        talk.remove(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ how it's written (the way Minecraft writes texts)

    static byte[] dance(UUID who, String name, int age) {
        ByteArrayOutputStream b = new ByteArrayOutputStream(48);
        DataOutputStream o = new DataOutputStream(b);
        try {
            o.writeLong(who.getMostSignificantBits());
            o.writeLong(who.getLeastSignificantBits());
            o.write(write(name));
            o.writeInt(age);
        } catch (IOException e) {
            throw new UncheckedIOException(e); // can't happen in memory
        }
        return b.toByteArray();
    }

    /** Length (in Minecraft's short form) and the text itself. */
    static byte[] write(String s) {
        byte[] t = s.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream b = new ByteArrayOutputStream(t.length + 2);
        int n = t.length;
        while ((n & ~0x7F) != 0) { b.write(n & 0x7F | 0x80); n >>>= 7; }
        b.write(n);
        b.write(t, 0, t.length);
        return b.toByteArray();
    }

    /** The text at the start of a message, or null if it's none or too long for a dance. */
    static String text(byte[] m) {
        int n = 0, i = 0;
        for (int shift = 0; ; shift += 7) {
            if (i >= m.length || shift > 14) return null;
            byte b = m[i++];
            n |= (b & 0x7F) << shift;
            if (b >= 0) break;
        }
        return n > 96 || n > m.length - i ? null : new String(m, i, n, StandardCharsets.UTF_8);
    }
}
