// The Minecraft Launcher itself. It keeps the Microsoft sign-in and starts the game, so OXYGEN never sees a password:
// we add an "OXYGEN" entry to its list of installations and open it.

import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

final class Official {
    private Official() { }

    private static final List<String> FILES = List.of("launcher_profiles.json", "launcher_profiles_microsoft_store.json");

    static boolean everOpened() {
        for (String f : FILES) if (Files.exists(Kit.MINECRAFT.resolve(f))) return true;
        return false;
    }

    /** {@code java} is what Java should be told, or null for what the Minecraft Launcher says to it anyway. */
    @SuppressWarnings("unchecked")
    static void addProfile(Setup s, String java, byte[] icon) throws IOException {
        boolean any = false;
        for (String n : FILES) {
            Path f = Kit.MINECRAFT.resolve(n);
            if (!Files.exists(f)) continue;
            Object o = Kit.Json.parse(Files.readString(f));
            if (!(o instanceof Map<?, ?>)) throw new IOException(n + " can't be read");
            Map<String, Object> root = (Map<String, Object>) o;
            Map<String, Object> all = root.get("profiles") instanceof Map<?, ?> m ? (Map<String, Object>) m : new LinkedHashMap<>();
            String now = Instant.now().truncatedTo(ChronoUnit.MILLIS).toString(), key = "oxygen-" + s.key(), before = "oxygen-" + s.game.id;
            if (!s.game.menu && all.get(before) instanceof Map<?, ?> old && before.equals(old.get("lastVersionId"))) all.remove(before); // what 0.4 called Fabric without OXYGEN's menus
            Map<String, Object> p = all.get(key) instanceof Map<?, ?> m ? (Map<String, Object>) m : new LinkedHashMap<>();
            p.putIfAbsent("created", now);
            p.put("icon", "data:image/png;base64," + Base64.getEncoder().encodeToString(icon));
            p.put("lastUsed", now); // the newest one is the one already chosen when the Minecraft Launcher opens
            p.put("lastVersionId", s.file());
            p.put("name", s.entry());
            p.put("type", "custom");
            if (s.apart()) p.put("gameDir", s.place().toString());
            else p.remove("gameDir");
            if (java != null) p.put("javaArgs", java);
            else p.remove("javaArgs");
            all.put(key, p);
            root.put("profiles", all);
            Path safe = f.resolveSibling(n + ".before-oxygen");
            if (!Files.exists(safe)) Files.copy(f, safe);
            Path tmp = f.resolveSibling(n + ".oxygen.tmp");
            Files.writeString(tmp, Kit.Json.write(root, ""));
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
            any = true;
        }
        if (!any) throw new IOException("Open the Minecraft Launcher once and sign in, then come back here.");
    }

    /** The launcher reads its list only when it starts, and writes it back when it closes. */
    static List<ProcessHandle> running() {
        List<ProcessHandle> out = new ArrayList<>();
        ProcessHandle.allProcesses().forEach(p -> p.info().command().ifPresent(c -> {
            String l = c.toLowerCase(Locale.ROOT).replace('\\', '/');
            String file = l.substring(l.lastIndexOf('/') + 1);
            if (file.equals("minecraftlauncher.exe") || file.equals("minecraft-launcher") || (file.equals("minecraft.exe") && (l.contains("minecraft launcher") || l.contains("4297127d64ec6")))) out.add(p);
        }));
        return out;
    }

    static boolean close(List<ProcessHandle> all) throws InterruptedException {
        for (ProcessHandle p : all) p.destroy();
        for (int i = 0; i < 40 && all.stream().anyMatch(ProcessHandle::isAlive); i++) Thread.sleep(250);
        return all.stream().noneMatch(ProcessHandle::isAlive);
    }

    private static final String STORE = "Microsoft.4297127D64EC6_8wekyb3d8bbwe";

    private static long changed(String file) {
        try {
            return Files.getLastModifiedTime(Kit.MINECRAFT.resolve(file)).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    /** Opens it, wherever it is installed. */
    static boolean open() {
        List<List<String>> ways = new ArrayList<>();
        if (System.getProperty("oxygen.opener") != null) ways.add(List.of(System.getProperty("oxygen.opener").split("\\|"))); // for the automatic tests
        else if (Kit.WINDOWS) {
            String data = System.getenv("LOCALAPPDATA");
            if (data != null && Files.exists(Paths.get(data, "Packages", STORE))) ways.add(List.of("explorer.exe", "shell:AppsFolder\\" + STORE + "!Minecraft"));
            for (char d = 'C'; d <= 'F'; d++) ways.add(List.of(d + ":\\XboxGames\\Minecraft Launcher\\Content\\Minecraft.exe"));
            int store = ways.size();
            for (String base : new String[]{System.getenv("ProgramFiles(x86)"), System.getenv("ProgramFiles")})
                if (base != null) ways.add(List.of(Paths.get(base, "Minecraft Launcher", "MinecraftLauncher.exe").toString()));
            // With both kinds installed, the one that was used last goes first. Only the files' dates are looked at.
            if (changed("launcher_accounts.json") > changed("launcher_accounts_microsoft_store.json")) Collections.rotate(ways, -store);
            ways.removeIf(w -> w.size() == 1 && !Files.exists(Paths.get(w.get(0))));
        } else if (Kit.MAC) ways.add(List.of("open", "-a", "Minecraft"));
        else ways.add(List.of("minecraft-launcher"));
        for (List<String> w : ways) {
            try {
                new ProcessBuilder(w).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
                return true;
            } catch (IOException ignored) { }
        }
        return false;
    }
}
