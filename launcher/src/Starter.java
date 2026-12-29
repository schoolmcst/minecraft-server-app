// OXYGEN launcher. Everything it does is in this folder, in plain sight:
//   Catalog   which Minecraft versions exist and what OXYGEN can do for them (Mojang, Fabric and Modrinth lists)
//   Prepare   puts the mods for one version in .minecraft/oxygen/<version>/mods, every file checked against its checksum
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
        int i = a.indexOf("--prepare");
        if (i >= 0) { // without a window, for the automatic tests:  --prepare 26.4.1
            Catalog c = Catalog.load();
            Catalog.Version v = c.find(a.get(i + 1));
            if (v == null) throw new IOException("No Minecraft version " + a.get(i + 1));
            String id = Prepare.run(c, v, !a.contains("--no-boost"), (s, d) -> System.out.printf("%3d%%  %s%n", Math.round(d * 100), s));
            if (Official.everOpened()) Official.addProfile(id, v, Integer.getInteger("oxygen.memory", 0), new byte[0]);
            System.out.println("start " + id);
            return;
        }
        i = a.indexOf("--play");
        if (i >= 0) { // the same for the direct start:  --play 26.4.1
            Catalog c = Catalog.load();
            Catalog.Version v = c.find(a.get(i + 1));
            if (v == null) throw new IOException("No Minecraft version " + a.get(i + 1));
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
            String[] before = {""};
            java.util.function.BiConsumer<String, Double> tell = (s, d) -> {
                synchronized (before) {
                    if (!s.equals(before[0])) System.out.printf("%3d%%  %s%n", Math.round(d * 100), s);
                    before[0] = s;
                }
            };
            Process p = Game.start(v, Prepare.run(c, v, !a.contains("--no-boost"), tell), who, Integer.getInteger("oxygen.memory", 0), tell);
            Game.Ear ear = new Game.Ear(p, who);
            System.out.println("started " + p.pid());
            int code = p.waitFor();
            ear.join(3000);
            ear.heard().forEach(System.out::println);
            System.out.println("ended with " + code);
            System.exit(code);
        }
        SwingUtilities.invokeLater(() -> {
            Window w = new Window();
            w.setVisible(true);
            w.load();
        });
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
            var g = Look.smooth(img.getGraphics());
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
