// The pictures of mods and modpacks. Modrinth sends most of them as WebP, which Java can't read by itself: the first time one comes,
// a small reader for them (TwelveMonkeys, from Maven Central, checked by its checksum) is fetched into OXYGEN's own folder.

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.spi.IIORegistry;
import javax.imageio.spi.ImageReaderSpi;
import javax.imageio.stream.ImageInputStream;
import javax.swing.SwingUtilities;

final class Pictures {
    private Pictures() { }

    private static final String MAVEN = System.getProperty("oxygen.central", "https://repo1.maven.org/maven2/") + "com/twelvemonkeys/", BUILD = "3.15.3";
    private static final String[][] READER = {{"common", "common-lang", "cc3cb2ae7cce198d2abcd7980d4260eeae2424b6"}, {"common", "common-io", "10659a682276e7fa32330383913e5eacde0e02d0"},
            {"common", "common-image", "80c79a6ec6b8fd1e2384c0506cee94fa6aa21746"}, {"imageio", "imageio-core", "894902c2c8fa073c7fa57e4392c841364233fd3c"},
            {"imageio", "imageio-metadata", "1a7b75d18f504d008f8d0c13ab6b04ff212b9cee"}, {"imageio", "imageio-webp", "58c3d9b704460c6afb8f496eb86435d164a84006"}};
    private static final BufferedImage NONE = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);

    private static final ExecutorService POOL = Executors.newFixedThreadPool(5, r -> {
        Thread t = new Thread(r, "pictures");
        t.setDaemon(true);
        return t;
    });
    private static final Map<String, BufferedImage> HAVE = new LinkedHashMap<>(64, 0.75f, true); // the ones used last are at the end
    private static final int MOST = 14_000_000; // pixels of all of them together, 56 MB
    private static int all;
    private static final Set<String> COMING = new HashSet<>();
    private static Boolean reader;

    /**
     * A picture from the internet or from a file, already made to be drawn that large in real pixels, with round corners. Null while it is
     * on its way ({@code then} runs when it is there) and when it can't be had. Only for the window's own thread.
     */
    static BufferedImage get(String from, int size, Runnable then) { return get(from, size, size, size * 0.22, then); }

    static BufferedImage get(String from, int w, int h, double round, Runnable then) { return get(w + "x" + h, from, then, () -> fit(read(from, w), w, h, round)); }

    /** For those that have nothing but a small icon: it lies on a blur of itself. */
    static BufferedImage soft(String from, int w, int h, double round, Runnable then) {
        return get("soft " + w + "x" + h, from, then, () -> {
            BufferedImage i = read(from, h), tiny = fit(i, 9, 5, 0), out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setColor(new Color(40, 44, 84));
            g.fillRect(0, 0, w, h);
            g.drawImage(tiny, -w / 9, -h / 5, w + w / 9, h + h / 5, 0, 0, 9, 5, null);
            g.setPaint(new GradientPaint(0, 0, new Color(8, 10, 26, 70), 0, h, new Color(8, 10, 26, 150)));
            g.fillRect(0, 0, w, h);
            int size = (int) Math.round(h * 0.6);
            g.drawImage(fit(i, size, size, size * 0.2), (w - size) / 2, (h - size) / 2, null);
            g.dispose();
            return fit(out, w, h, round);
        });
    }

    private interface Make { BufferedImage now() throws Exception; }

    private static BufferedImage get(String as, String from, Runnable then, Make make) {
        if (from == null || from.isBlank()) return null;
        String key = as + " " + from;
        BufferedImage i = HAVE.get(key);
        if (i != null) return i == NONE ? null : i;
        if (!COMING.add(key)) return null;
        POOL.submit(() -> {
            BufferedImage out = NONE;
            try {
                out = make.now();
            } catch (Exception | LinkageError e) {
                System.err.println("picture " + from.substring(0, Math.min(200, from.length())) + ": " + e);
            }
            BufferedImage done = out;
            SwingUtilities.invokeLater(() -> {
                HAVE.put(key, done);
                all += done.getWidth() * done.getHeight();
                for (Iterator<BufferedImage> old = HAVE.values().iterator(); all > MOST && old.hasNext(); old.remove()) {
                    BufferedImage o = old.next();
                    all -= o.getWidth() * o.getHeight();
                }
                COMING.remove(key);
                then.run();
            });
        });
        return null;
    }

    private static byte[] bytes(String from) throws IOException, InterruptedException {
        byte[] b;
        if (from.startsWith("jar:")) { // jar:<file>!<name inside>
            int cut = from.lastIndexOf('!');
            try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(from.substring(4, cut)); var in = z.getInputStream(Objects.requireNonNull(z.getEntry(from.substring(cut + 1))))) {
                b = in.readNBytes(8 << 20);
            }
        } else if (from.startsWith("res:")) { // one of our own
            try (var in = Objects.requireNonNull(Pictures.class.getResourceAsStream("/" + from.substring(4)))) {
                b = in.readAllBytes();
            }
        } else if (from.startsWith("base64:")) b = Base64.getDecoder().decode(from.substring(7));
        else if (!from.startsWith("http")) b = Files.readAllBytes(Path.of(from));
        else {
            Path f = Kit.HOME.resolve("cache").resolve("pictures").resolve(HexFormat.of().formatHex(sha(from)).substring(0, 32));
            if (Files.exists(f)) b = Files.readAllBytes(f);
            else {
                b = Kit.bytes(from);
                Files.createDirectories(f.getParent());
                Files.write(f, b);
            }
        }
        if (b.length > 12 && new String(b, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) reader();
        return b;
    }

    private static byte[] sha(String s) throws IOException {
        try {
            return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    /** Large screenshots are read coarsely, which is much quicker. */
    private static BufferedImage read(String from, int w) throws IOException, InterruptedException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes(from)))) {
            Iterator<ImageReader> all = ImageIO.getImageReaders(in);
            if (!all.hasNext()) throw new IOException("not a picture");
            ImageReader r = all.next();
            try {
                r.setInput(in, true, true);
                ImageReadParam p = r.getDefaultReadParam();
                int every = Math.max(1, r.getWidth(0) / (2 * w));
                if (every > 1) p.setSourceSubsampling(every, every, 0, 0);
                return r.read(0, p);
            } finally {
                r.dispose();
            }
        }
    }

    /** As much of it as fits, smaller in steps, so that nothing flickers, and with round corners. */
    private static BufferedImage fit(BufferedImage i, int w, int h, double round) {
        double part = Math.min(i.getWidth() / (double) w, i.getHeight() / (double) h);
        int cw = Math.max(1, (int) Math.round(w * part)), ch = Math.max(1, (int) Math.round(h * part));
        BufferedImage now = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = now.createGraphics();
        g.drawImage(i, (cw - i.getWidth()) / 2, (ch - i.getHeight()) / 2, null);
        g.dispose();
        boolean pixels = cw <= 64 && w > cw; // small pixel pictures stay sharp
        while (cw != w || ch != h) {
            boolean half = cw > 2 * w;
            cw = half ? cw / 2 : w;
            ch = half ? ch / 2 : h;
            BufferedImage n = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB);
            g = n.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, pixels ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(now, 0, 0, cw, ch, null);
            g.dispose();
            now = n;
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new TexturePaint(now, new Rectangle(0, 0, w, h)));
        g.fill(new java.awt.geom.RoundRectangle2D.Double(0, 0, w, h, 2 * round, 2 * round));
        g.dispose();
        return out;
    }

    private static synchronized void reader() throws IOException, InterruptedException {
        if (Boolean.TRUE.equals(reader)) return;
        if (reader != null) throw new IOException("no reader for WebP");
        reader = false;
        List<URL> jars = new ArrayList<>();
        for (String[] r : READER) {
            Path f = Kit.HOME.resolve("reader").resolve(r[1] + "-" + BUILD + ".jar");
            Kit.download(MAVEN + r[0] + "/" + r[1] + "/" + BUILD + "/" + r[1] + "-" + BUILD + ".jar", f, "SHA-1", r[2], null);
            jars.add(f.toUri().toURL());
        }
        URLClassLoader l = new URLClassLoader(jars.toArray(new URL[0]), Pictures.class.getClassLoader()); // stays open for as long as OXYGEN is
        for (ImageReaderSpi s : ServiceLoader.load(ImageReaderSpi.class, l))
            if (s.getClass().getName().startsWith("com.twelvemonkeys.imageio.plugins.webp")) IIORegistry.getDefaultInstance().registerServiceProvider(s, ImageReaderSpi.class);
        reader = ImageIO.getImageReadersByFormatName("webp").hasNext();
    }
}
