// Straight into a world or onto a server, as soon as Minecraft is there. The game hears it on its start: since 1.20 that is called "Quick
// Play"; before that it only knew servers.

import java.util.List;

/** {@code to} is the server's address, or the folder of the world. {@code name} is what the player calls it. */
record Jump(boolean server, String to, String name) {
    /** Whether a version can go into a world by itself. */
    static boolean worlds(String mc) { return Kit.compare(mc, "1.20") >= 0; }

    /** What the game has to be told. */
    List<String> args(String mc) {
        if (worlds(mc)) return List.of(server ? "--quickPlayMultiplayer" : "--quickPlaySingleplayer", to);
        if (!server) return List.of();
        Ping.Place p = Ping.Place.of(to);
        return List.of("--server", p.host(), "--port", String.valueOf(p.port()));
    }
}
