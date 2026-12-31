// Two numbers that every Minecraft version has: what it tells a server, and which texture packs are made for it (res/versions.txt).

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

final class Numbers {
    private Numbers() { }

    private static final Map<String, int[]> KNOWN = new HashMap<>();

    /** Two versions with the same one can play together. -1 when it isn't known. */
    static int protocol(String mc) { return of(mc)[0]; }

    static int textures(String mc) { return of(mc)[1]; }

    private static synchronized int[] of(String mc) {
        if (KNOWN.isEmpty()) try (InputStream in = Numbers.class.getResourceAsStream("/versions.txt")) {
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                String[] p = l.trim().split("\\s+");
                if (p.length >= 3 && p[1].matches("\\d+") && p[2].matches("\\d+")) KNOWN.put(p[0], new int[]{Integer.parseInt(p[1]), Integer.parseInt(p[2])});
            }
        } catch (IOException | RuntimeException ignored) { }
        int[] n = KNOWN.get(mc);
        if (n != null) return n;
        Path jar = Kit.MINECRAFT.resolve("versions").resolve(mc).resolve(mc + ".jar"); // newer than this OXYGEN: the game itself knows
        if (Files.exists(jar)) try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(jar.toFile()); InputStream in = z.getInputStream(z.getEntry("version.json"))) {
            Object o = Kit.Json.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)), t = Kit.Json.get(o, "pack_version", "resource_major");
            if (t == null) t = Kit.Json.get(o, "pack_version", "resource");
            n = new int[]{Kit.Json.get(o, "protocol_version") instanceof Number p ? p.intValue() : -1, t instanceof Number r ? r.intValue() : -1};
            KNOWN.put(mc, n);
            return n;
        } catch (IOException | RuntimeException ignored) { }
        return new int[]{-1, -1};
    }
}
