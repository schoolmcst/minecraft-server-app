// OXYGEN launcher. Everything it does is in this folder, in plain sight:
//   Catalog   which Minecraft versions exist and what OXYGEN can do for them (Mojang, Fabric and Modrinth lists)
//   Setup     what Play starts: a version with OXYGEN, plain, with Fabric, Forge or NeoForge, or a modpack
//   Prepare   puts its mods into their folder, every file checked against its checksum
//   Loaders   sets Forge and NeoForge up with their own installers
//   Speed     the FPS boost: which mods, and what Java is told
//   Crash     why Minecraft closed, in plain words, and which mods to switch off
//   Pack      modpacks from Modrinth, and those of the CurseForge app and Prism Launcher
//   SignIn    signs in on Microsoft's own page and asks Minecraft's servers whether the account owns the game
//   Game      starts the game like the Minecraft Launcher does, with files from Mojang
//   Official  the other way: adds "OXYGEN" to the Minecraft Launcher's list and opens it; used when SignIn can't be
//
// Updates: this jar is a small starter. If a newer launcher was published it is downloaded, checked, and run instead.

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;
import javax.swing.*;

public class Starter {
    private static final Path NEWER = Kit.HOME.resolve("launcher").resolve("oxygen-launcher.jar");

    public static void main(String[] args) throws Exception {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        List<String> a = List.of(args);
        Kit.loadSettings();
        if (!"1".equals(System.getProperty("oxygen.inner"))) {
            if (a.contains("--shortcut")) {
                shortcut();
                return;
            }
            if (!Boolean.getBoolean("oxygen.noupdate")) update();
            String v = version(NEWER);
            if (v != null && Kit.compare(v, Kit.VERSION) > 0) {
                try {
                    URLClassLoader l = new URLClassLoader(new URL[]{NEWER.toUri().toURL()}, ClassLoader.getPlatformClassLoader());
                    System.setProperty("oxygen.inner", "1");
                    Thread.currentThread().setContextClassLoader(l);
                    l.loadClass("Starter").getMethod("main", String[].class).invoke(null, (Object) args);
                    return;
                } catch (Throwable t) { // a broken update must never keep OXYGEN from opening
                    t.printStackTrace();
                    System.clearProperty("oxygen.inner");
                    Files.deleteIfExists(NEWER);
                }
            }
        }
        int i = Math.max(a.indexOf("--prepare"), a.indexOf("--play"));
        if (i >= 0) { // without a window, for the automatic tests:  --prepare 26.4.1 [--with forge | --pack <name at Modrinth>] [--on <server> | --into <world>] [--shader <name at Modrinth>] [--texture ...] [--no-boost]
            hand(a, a.get(i + 1), a.contains("--play"));
            return;
        }
        SwingUtilities.invokeLater(() -> {
            Window w = new Window();
            Tell.watch(w);
            w.setVisible(true);
            w.load();
        });
    }

    /** Gets a version or a modpack ready the way the window does it, and with {@code play} starts it directly. */
    private static void hand(List<String> a, String mc, boolean play) throws IOException, InterruptedException {
        Catalog c = Catalog.load();
        boolean boost = !a.contains("--no-boost");
        int memory = Integer.getInteger("oxygen.memory", 0), with = a.indexOf("--with"), in = a.indexOf("--pack");
        Setup s;
        if (in >= 0) {
            Modrinth.Hit h = Modrinth.search("modpack", a.get(in + 1).replace('-', ' '), null, null, null, 0).hits().stream().filter(x -> x.slug().equals(a.get(in + 1))).findFirst().orElseThrow();
            Pack p = Pack.of(h, Modrinth.best(Modrinth.all(h.id()).stream().filter(v -> mc.equals("any") || Kit.Json.list(v, "game_versions").contains(mc)).toList()));
            s = new Setup(c.find(p.mc), p.loader, p);
        } else {
            Catalog.Version v = c.find(mc);
            if (v == null) throw new IOException("No Minecraft version " + mc);
            Loader l = with >= 0 ? Loader.of(a.get(with + 1), null) : v.menu ? Loader.OXYGEN : v.fabric ? Loader.FABRIC : Loader.VANILLA;
            if (!v.with(l)) throw new IOException(l.label + " isn't out for " + mc);
            s = new Setup(v, l);
        }
        String[] before = {""};
        java.util.function.BiConsumer<String, Double> tell = (t, d) -> {
            synchronized (before) {
                if (!t.equals(before[0])) System.out.printf("%3d%%  %s%n", Math.round(d * 100), t);
                before[0] = t;
            }
        };
        if (a.contains("--on")) s = s.to(new Jump(true, a.get(a.indexOf("--on") + 1), "a server"));
        if (a.contains("--into")) s = s.to(new Jump(false, a.get(a.indexOf("--into") + 1), "a world"));
        for (Looks.Kind k : Looks.Kind.values()) {
            int at = a.indexOf(k == Looks.Kind.SHADER ? "--shader" : "--texture");
            if (at < 0) continue;
            String slug = a.get(at + 1);
            Looks.get(s, k, Modrinth.search(k.type, slug.replace('-', ' '), null, null, mc, 0).hits().stream().filter(x -> x.slug().equals(slug)).findFirst().orElseThrow(), d -> { });
            for (Looks.Item x : Looks.in(s, k)) System.out.println("look " + x.name + " | " + x.file.getFileName() + " | " + (x.on ? "on" : "off") + " | " + x.picture);
        }
        if (a.contains("--ask")) { // what a server says about itself
            String to = a.get(a.indexOf("--ask") + 1);
            System.out.println("service " + Ping.service("_minecraft._tcp." + Ping.Place.of(to).host()));
            Ping.Status x = Ping.ask(to, Numbers.protocol(mc));
            System.out.println("status " + x.online() + " of " + x.max() + " " + x.names() + " | " + x.version() + " | " + x.protocol() + " | " + x.said() + " | " + (x.icon() == null ? "no picture" : "a picture") + " | " + x.ms() + " ms | starts " + Servers.fit(c, s, x).key());
            return;
        }
        if (a.contains("--year")) { // what the logs and worlds on this computer say
            Year y = Year.look(Integer.parseInt(a.get(a.indexOf("--year") + 1)), d -> { });
            System.out.println("year " + y.player + " | " + y.seconds + " s | " + y.days + " days | best " + y.best + " | " + y.places.stream().map(q -> q.name() + " " + q.seconds()).toList() + " | deaths " + y.deaths + " " + y.killer + " | advancements " + y.advancements + " | walked " + y.walked + " | mined " + y.mined + " " + y.block + " | pictures " + y.pictures);
            for (Worlds.World w : Worlds.all(s)) System.out.println("world " + w.at.getFileName() + " | " + w.name + " | " + w.mode + " | " + w.game + " | " + Window.ago(w.played));
            return;
        }
        if (a.contains("--why")) { // what the crash helper says about a start since that moment
            Crash.Found f = Crash.look(s, Long.parseLong(a.get(a.indexOf("--why") + 1)), Crash.Sure.CLOSED);
            for (Mods.Mod m : Mods.in(s)) System.out.println("mod " + m.plain() + " " + m.ids + (m.on ? "" : " off"));
            System.out.println("why " + (f == null ? "nothing" : f.said() + " | " + f.off().stream().map(m -> m.plain()).toList() + " | " + f.missing() + " | " + f.memory()));
            return;
        }
        if (!play) {
            Setup ready = Prepare.run(c, s, boost, tell);
            String java = Speed.java(ready, boost, memory);
            if (Official.everOpened()) Official.addProfile(ready, java, new byte[0]);
            System.out.println("java " + java);
            System.out.println("start " + ready.file() + " in " + ready.place());
            return;
        }
        SignIn.Account who;
        try {
            who = SignIn.ready();
        } catch (SignIn.Refused e) {
            if (e.why != SignIn.Why.AGAIN) throw e;
            SignIn.Code code = SignIn.ask();
            System.out.println("open " + code.page() + " and type " + code.code());
            who = SignIn.wait(code, () -> false);
        }
        System.out.println("signed in as " + who.name());
        Process p = Game.start(Prepare.run(c, s, boost, tell), who, boost, memory, tell);
        Game.Ear ear = new Game.Ear(p, who);
        System.out.println("started " + p.pid());
        int code = p.waitFor();
        ear.join(3000);
        ear.heard().forEach(System.out::println);
        System.out.println("ended with " + code);
        System.exit(code);
    }

    private static String version(Path jar) {
        if (!Files.exists(jar)) return null;
        try (JarFile f = new JarFile(jar.toFile())) {
            return f.getManifest().getMainAttributes().getValue("Implementation-Version");
        } catch (Exception e) {
            return null;
        }
    }

    /** Quiet and quick: no internet just means the launcher we already have. */
    private static void update() {
        Thread t = new Thread(() -> {
            try {
                Object r = Kit.Json.parse(Kit.text(Catalog.BASE + "version.json?t=" + System.currentTimeMillis()));
                String v = Kit.Json.str(r, "launcher", "version"), have = version(NEWER);
                if (v == null || Kit.compare(v, Kit.VERSION) <= 0 || (have != null && Kit.compare(have, v) >= 0)) return;
                Kit.download(Catalog.BASE + Kit.Json.str(r, "launcher", "file") + "?v=" + v, NEWER, "SHA-256", Kit.Json.str(r, "launcher", "sha256"), null);
            } catch (Exception ignored) { }
        }, "update");
        t.setDaemon(true);
        t.start();
        try { t.join(5000); } catch (InterruptedException ignored) { }
    }

    /** Windows: "OXYGEN" on the desktop and in the Start menu, for when this runs as a plain jar. */
    private static void shortcut() throws Exception {
        Path me = Paths.get(Starter.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toAbsolutePath(), ico = Kit.HOME.resolve("oxygen.ico");
        Files.createDirectories(Kit.HOME);
        ico(ico);
        String java = ProcessHandle.current().info().command().orElse("javaw.exe").replaceAll("(?i)java\\.exe$", "javaw.exe");
        String one = "$s=$w.CreateShortcut((Join-Path $d 'OXYGEN.lnk'));$s.TargetPath=" + quote(java) + ";$s.Arguments=" + quote("-jar \"" + me + "\"")
                + ";$s.WorkingDirectory=" + quote(me.getParent().toString()) + ";$s.IconLocation=" + quote(ico + ",0") + ";$s.Description='OXYGEN';$s.Save();";
        String ps = "$w=New-Object -ComObject WScript.Shell;$d=[Environment]::GetFolderPath('Desktop');" + one + "$d=[Environment]::GetFolderPath('Programs');" + one;
        Process p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-EncodedCommand", Base64.getEncoder().encodeToString(ps.getBytes(StandardCharsets.UTF_16LE))).inheritIO().start();
        if (p.waitFor() != 0) throw new IOException("The shortcut wasn't made");
        System.out.println("shortcut made");
    }

    private static String quote(String s) { return "'" + s.replace("'", "''") + "'"; }

    static void ico(Path to) throws IOException {
        int[] sizes = {16, 32, 48, 256};
        List<byte[]> pngs = new ArrayList<>();
        for (int s : sizes) {
            var img = new java.awt.image.BufferedImage(s, s, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            var g = img.createGraphics();
            g.drawImage(Look.ICON.getScaledInstance(s, s, java.awt.Image.SCALE_SMOOTH), 0, 0, null);
            g.dispose();
            var b = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(img, "png", b);
            pngs.add(b.toByteArray());
        }
        var b = java.nio.ByteBuffer.allocate(6 + 16 * sizes.length + pngs.stream().mapToInt(x -> x.length).sum()).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.putShort((short) 0).putShort((short) 1).putShort((short) sizes.length);
        int at = 6 + 16 * sizes.length;
        for (int i = 0; i < sizes.length; i++) {
            b.put((byte) (sizes[i] % 256)).put((byte) (sizes[i] % 256)).put((byte) 0).put((byte) 0).putShort((short) 1).putShort((short) 32).putInt(pngs.get(i).length).putInt(at);
            at += pngs.get(i).length;
        }
        pngs.forEach(b::put);
        Files.write(to, b.array());
    }
}
