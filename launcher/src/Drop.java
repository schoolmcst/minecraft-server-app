// A file that somebody drops onto the window. What it is can be seen inside of it, and then it goes to where Minecraft looks for it.

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class Drop {
    private Drop() { }

    /** A modpack to play, or what happened to the file. */
    record Found(Pack pack, String said) { }

    static Found take(Path f, Setup s) throws IOException {
        String name = f.getFileName().toString(), low = name.toLowerCase(Locale.ROOT);
        if (Files.isDirectory(f)) throw new IOException("That's a folder. Drop the file itself: a mod, a modpack, a resource pack, a shader or a world.");
        if (!low.endsWith(".jar") && !low.endsWith(".zip") && !low.endsWith(".mrpack")) throw new IOException("I don't know what to do with this one. I take mods, modpacks, resource packs, shaders and worlds.");
        Set<String> in = new HashSet<>();
        String world = null;
        try (ZipFile z = new ZipFile(f.toFile())) {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                String n = e.nextElement().getName().replace('\\', '/');
                in.add(n);
                if (n.startsWith("shaders/")) in.add("shaders/");
                if (n.equals("level.dat") || n.endsWith("/level.dat")) world = n;
            }
            if (in.contains("modrinth.index.json")) {
                try (InputStream i = z.getInputStream(z.getEntry("modrinth.index.json"))) {
                    return new Found(Pack.local(f, Kit.Json.parse(new String(i.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))), null);
                }
            }
        } catch (java.util.zip.ZipException e) {
            throw new IOException(name + " is damaged. Try to download it again.");
        }
        if (low.endsWith(".jar")) {
            if (s.mods() == null) throw new IOException("Vanilla can't load mods. Take OXYGEN, Fabric, Forge or NeoForge first, then drop it again.");
            boolean fabric = in.contains("fabric.mod.json") || in.contains("quilt.mod.json"), neo = in.contains("META-INF/neoforge.mods.toml"), forge = in.contains("META-INF/mods.toml") || in.contains("mcmod.info");
            boolean fits = s.loader.fabric() ? fabric : s.loader == Loader.NEOFORGE ? neo || forge : forge;
            if ((fabric || neo || forge) && !fits) throw new IOException("This mod is made for " + (fabric ? "Fabric" : neo ? "NeoForge" : "Forge") + ", and " + s.loader.label + " can't load it.");
            Mods.add(s, f);
            return new Found(null, "Got it. The mod is in, and loads the next time you play.");
        }
        if (in.contains("manifest.json") && (in.contains("modlist.html") || in.stream().anyMatch(n -> n.startsWith("overrides/"))))
            throw new IOException("This is a pack from CurseForge. Only its own app can get the mods for it. Open it in the CurseForge app, and it shows up here under Modpacks.");
        if (in.contains("shaders/")) return put(f, s, "shaderpacks", "Got it. The shader is in. You find it in the shader settings of the game.");
        if (in.contains("pack.mcmeta")) return put(f, s, "resourcepacks", "Got it. The resource pack is in. Turn it on under Options, Resource Packs.");
        if (world != null) {
            Worlds.World w = new Worlds.World();
            w.at = f;
            w.name = name.replaceFirst("(?i)\\.zip$", "");
            w.played = System.currentTimeMillis();
            return new Found(null, "Got it. The world " + Worlds.back(s, w, d -> { }).getFileName() + " is in.");
        }
        throw new IOException("I don't know what to do with this one. I take mods, modpacks, resource packs, shaders and worlds.");
    }

    private static Found put(Path f, Setup s, String folder, String said) throws IOException {
        Path to = s.place().resolve(folder);
        Files.createDirectories(to);
        Files.copy(f, to.resolve(f.getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
        return new Found(null, said);
    }
}
