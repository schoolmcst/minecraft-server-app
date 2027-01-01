// Shared basics of the OXYGEN launcher: folders, downloads, checksums and JSON. No outside libraries.

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.function.LongConsumer;

final class Kit {
    private Kit() { }

    static final String VERSION = "0.8.0";
    static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    static final boolean MAC = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");

    /** Where the launcher keeps its own things. */
    static final Path HOME = home();
    /** The player's normal Minecraft folder. */
    static final Path MINECRAFT = minecraft();

    static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(25)).build();

    private static Path home() {
        String t = System.getProperty("oxygen.home");
        if (t != null) return Paths.get(t).toAbsolutePath();
        String ad = System.getenv("APPDATA"); // next to .minecraft; the installer puts the program itself in LOCALAPPDATA\OXYGEN
        return ad != null ? Paths.get(ad, "OXYGEN") : Paths.get(System.getProperty("user.home"), MAC ? "Library/Application Support/OXYGEN" : ".oxygen");
    }

    private static Path minecraft() {
        String t = System.getProperty("oxygen.minecraft");
        if (t != null) return Paths.get(t).toAbsolutePath();
        String ad = System.getenv("APPDATA");
        if (WINDOWS && ad != null) return Paths.get(ad, ".minecraft");
        return Paths.get(System.getProperty("user.home"), MAC ? "Library/Application Support/minecraft" : ".minecraft");
    }

    // ------------------------------------------------------------------ settings

    private static final Properties SETTINGS = new Properties();

    static synchronized void loadSettings() {
        Path f = HOME.resolve("launcher.properties");
        if (Files.exists(f)) try (InputStream in = Files.newInputStream(f)) { SETTINGS.load(in); } catch (IOException ignored) { }
    }

    static synchronized String get(String k, String def) { return SETTINGS.getProperty(k, def); }

    static synchronized void set(String k, String v) {
        if (v == null) SETTINGS.remove(k);
        else SETTINGS.setProperty(k, v);
        try {
            Files.createDirectories(HOME);
            try (OutputStream out = Files.newOutputStream(HOME.resolve("launcher.properties"))) { SETTINGS.store(out, "OXYGEN launcher"); }
        } catch (IOException ignored) { }
    }

    // ------------------------------------------------------------------ internet

    static HttpRequest.Builder ask(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(40)).header("User-Agent", "schoolmcst/oxygen-launcher/" + VERSION + " (github.com/schoolmcst/minecraft-server-app)");
    }

    private static final int TRIES = 3;

    /** Sends it, and once more when the other side only had a hiccup: a connection that broke off, or a server that was too busy for a moment. */
    private static <T> HttpResponse<T> send(HttpRequest.Builder ask, HttpResponse.BodyHandler<T> as) throws IOException, InterruptedException {
        for (int n = 1; ; n++) {
            if (n > 1) ask.version(HttpClient.Version.HTTP_1_1); // some of that trouble is only with the newer way to talk
            try {
                HttpResponse<T> r = HTTP.send(ask.build(), as);
                if (n == TRIES || r.statusCode() != 429 && r.statusCode() < 500) return r;
                if (r.body() instanceof InputStream in) in.close();
            } catch (java.net.ConnectException | java.net.http.HttpTimeoutException e) {
                throw e; // there is no internet, or nobody there
            } catch (IOException e) {
                if (n == TRIES) throw e;
            }
            Thread.sleep(700L * n);
        }
    }

    static String text(String url) throws IOException, InterruptedException {
        HttpResponse<String> r = send(ask(url), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IOException(URI.create(url).getHost() + " answered " + r.statusCode());
        return r.body();
    }

    static byte[] bytes(String url) throws IOException, InterruptedException {
        HttpResponse<byte[]> r = send(ask(url), HttpResponse.BodyHandlers.ofByteArray());
        if (r.statusCode() != 200) throw new IOException(URI.create(url).getHost() + " answered " + r.statusCode());
        return r.body();
    }

    /** Asks with a longer question than fits into an address. */
    static Object post(String url, Object question) throws IOException, InterruptedException {
        HttpResponse<String> r = send(ask(url).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(Json.write(question, ""))), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IOException(URI.create(url).getHost() + " answered " + r.statusCode());
        return Json.parse(r.body());
    }

    /** The newest answer, or the last one we got when there is no internet. */
    static Object cached(String name, String url) throws IOException, InterruptedException {
        try {
            String s = text(url);
            Object j = Json.parse(s);
            Path f = HOME.resolve("cache").resolve(name + ".json");
            Files.createDirectories(f.getParent());
            Files.writeString(f, s);
            return j;
        } catch (IOException e) {
            Object old = last(name);
            if (old != null) return old;
            throw e;
        }
    }

    /** The last answer we got, or null. */
    static Object last(String name) {
        try {
            return Json.parse(Files.readString(HOME.resolve("cache").resolve(name + ".json")));
        } catch (IOException e) {
            return null;
        }
    }

    static String hash(Path p, String kind) throws IOException {
        try (InputStream in = Files.newInputStream(p)) {
            MessageDigest d = MessageDigest.getInstance(kind);
            byte[] b = new byte[1 << 16];
            for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n);
            return HexFormat.of().formatHex(d.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    /**
     * Downloads beside the final place, checks the file, then moves it there. A file that is already right is left alone.
     * Without a checksum (only some old libraries have none) any file that is there counts.
     */
    static void download(String url, Path to, String kind, String sum, LongConsumer progress) throws IOException, InterruptedException {
        for (int n = 1; ; n++) {
            long[] had = {0};
            try {
                once(url, to, kind, sum, progress == null ? null : b -> {
                    had[0] += b;
                    progress.accept(b);
                });
                return;
            } catch (java.net.ConnectException | java.net.http.HttpTimeoutException e) {
                throw e;
            } catch (IOException e) {
                if (n == TRIES) throw e;
                if (progress != null) progress.accept(-had[0]); // it starts from the beginning
                Thread.sleep(700L * n);
            }
        }
    }

    private static void once(String url, Path to, String kind, String sum, LongConsumer progress) throws IOException, InterruptedException {
        if (Files.exists(to) && (sum == null || hash(to, kind).equalsIgnoreCase(sum))) return;
        Files.createDirectories(to.getParent());
        Path tmp = Files.createTempFile(to.getParent(), "oxygen", ".tmp");
        try {
            HttpResponse<InputStream> r = send(ask(url).timeout(Duration.ofMinutes(5)), HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() != 200) throw new IOException(to.getFileName() + ": the download answered " + r.statusCode());
            try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(tmp)) {
                byte[] b = new byte[1 << 16];
                for (int n; (n = in.read(b)) > 0; ) {
                    out.write(b, 0, n);
                    if (progress != null) progress.accept(n);
                }
            }
            if (sum != null && !hash(tmp, kind).equalsIgnoreCase(sum)) throw new IOException(to.getFileName() + " was damaged on the way");
            Files.move(tmp, to, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** One file to have, and how to know that it is the right one. */
    record Get(String url, Path to, String kind, String sum, long size) { }

    /** Gets many files at the same time. {@code share} hears how much of it is there, from 0 to 1. */
    static void fetch(List<Get> all, int atOnce, java.util.function.DoubleConsumer share) throws IOException, InterruptedException {
        double total = Math.max(1, all.stream().mapToLong(g -> Math.max(20_000, g.size)).sum());
        java.util.concurrent.atomic.AtomicLong have = new java.util.concurrent.atomic.AtomicLong();
        java.util.concurrent.Semaphore room = new java.util.concurrent.Semaphore(atOnce);
        try (java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            List<java.util.concurrent.Future<?>> jobs = new ArrayList<>();
            for (Get g : all) jobs.add(pool.submit(() -> {
                room.acquire();
                try {
                    for (int n = 1; ; n++) {
                        try {
                            once(g.url, g.to, g.kind, g.sum, null);
                            break;
                        } catch (IOException e) {
                            if (n == 4) throw e;
                            Thread.sleep(700L * n);
                        }
                    }
                } finally {
                    room.release();
                }
                share.accept(have.addAndGet(Math.max(20_000, g.size)) / total);
                return null;
            }));
            for (java.util.concurrent.Future<?> j : jobs) {
                try {
                    j.get();
                } catch (java.util.concurrent.ExecutionException e) {
                    pool.shutdownNow();
                    throw e.getCause() instanceof IOException io ? io : new IOException(e.getCause());
                }
            }
        }
    }

    static String enc(String s) { return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8); }

    static int compare(String a, String b) {
        String[] x = a.split("[.\\-+]"), y = b.split("[.\\-+]");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }

    private static int num(String s) {
        try { return Integer.parseInt(s.replaceAll("\\D", "")); } catch (NumberFormatException e) { return 0; }
    }

    static final class Json {
        private final String s;
        private int i;

        private Json(String s) { this.s = s; }

        static Object parse(String text) throws IOException {
            Json j = new Json(text);
            try {
                j.ws();
                Object v = j.value();
                j.ws();
                if (j.i == j.s.length()) return v;
            } catch (RuntimeException ignored) { } // cut off, or a Wi-Fi sign-in page instead of the answer
            throw new IOException("unexpected data in a reply from the internet");
        }

        /** Only some texts from a file that can be huge: "name", or "baseModLoader.name" one level deeper. Goes through it once without keeping it. */
        static Map<String, String> pick(Path f, Set<String> want) throws IOException {
            Map<String, String> out = new HashMap<>();
            String[] keys = new String[3]; // the names of the first two levels
            BitSet object = new BitSet();
            int depth = 0;
            boolean key = false;
            char[] b = new char[1 << 16];
            StringBuilder s = null; // the text it is in right now, if that matters
            boolean in = false, escaped = false;
            try (java.io.Reader r = new java.io.InputStreamReader(Files.newInputStream(f), StandardCharsets.UTF_8)) {
                for (int n; (n = r.read(b)) > 0; ) for (int i = 0; i < n; i++) {
                    char c = b[i];
                    if (in) {
                        if (escaped) {
                            escaped = false;
                            if (s != null) s.append('\\').append(c);
                        } else if (c == '\\') escaped = true;
                        else if (c != '"') {
                            if (s != null) s.append(c);
                        } else {
                            in = false;
                            if (s == null) continue;
                            String text = String.valueOf(parse("\"" + s + "\""));
                            if (key) keys[depth] = text;
                            else out.put(depth == 1 ? keys[1] : keys[1] + "." + keys[2], text);
                        }
                        continue;
                    }
                    switch (c) {
                        case '"' -> {
                            in = true;
                            s = depth > 0 && depth < 3 && object.get(1) && object.get(depth) && (key || want.contains(depth == 1 ? keys[1] : keys[1] + "." + keys[2])) ? new StringBuilder() : null;
                        }
                        case '{', '[' -> {
                            object.set(++depth, c == '{');
                            key = c == '{';
                        }
                        case '}', ']' -> {
                            depth--;
                            key = false;
                        }
                        case ',' -> key = object.get(Math.max(0, depth));
                        case ':' -> key = false;
                        default -> { }
                    }
                }
            }
            return out;
        }

        /** Walks nested objects by key; returns null if any step is missing. */
        static Object get(Object node, String... path) {
            Object cur = node;
            for (String k : path) {
                if (!(cur instanceof Map<?, ?> m)) return null;
                cur = m.get(k);
            }
            return cur;
        }

        static String str(Object node, String... path) {
            Object v = get(node, path);
            return v == null ? null : String.valueOf(v);
        }

        static List<?> list(Object node, String... path) {
            Object v = get(node, path);
            return v instanceof List<?> l ? l : List.of();
        }

        /** JSON string literal. */
        static String q(String v) {
            if (v == null) return "null";
            StringBuilder b = new StringBuilder("\"");
            for (char c : v.toCharArray()) {
                switch (c) {
                    case '"' -> b.append("\\\"");
                    case '\\' -> b.append("\\\\");
                    case '\n' -> b.append("\\n");
                    case '\r' -> b.append("\\r");
                    case '\t' -> b.append("\\t");
                    default -> {
                        if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                        else b.append(c);
                    }
                }
            }
            return b.append('"').toString();
        }

        /** Writes maps, lists, text, numbers and true/false back out, keeping the order. */
        static String write(Object v, String pad) {
            if (v instanceof Map<?, ?> m) {
                if (m.isEmpty()) return "{}";
                StringBuilder b = new StringBuilder("{\n");
                int n = 0;
                for (Map.Entry<?, ?> e : m.entrySet())
                    b.append(pad).append("  ").append(q(String.valueOf(e.getKey()))).append(": ").append(write(e.getValue(), pad + "  ")).append(++n < m.size() ? ",\n" : "\n");
                return b.append(pad).append('}').toString();
            }
            if (v instanceof List<?> l) {
                if (l.isEmpty()) return "[]";
                StringBuilder b = new StringBuilder("[\n");
                for (int i = 0; i < l.size(); i++) b.append(pad).append("  ").append(write(l.get(i), pad + "  ")).append(i + 1 < l.size() ? ",\n" : "\n");
                return b.append(pad).append(']').toString();
            }
            return v == null || v instanceof Number || v instanceof Boolean ? String.valueOf(v) : q(v.toString());
        }

        private Object value() throws IOException {
            if (i >= s.length()) throw err();
            char c = s.charAt(i);
            switch (c) {
                case '{': return object();
                case '[': return array();
                case '"': return string();
                case 't': expect("true"); return Boolean.TRUE;
                case 'f': expect("false"); return Boolean.FALSE;
                case 'n': expect("null"); return null;
                default: return number();
            }
        }

        private Map<String, Object> object() throws IOException {
            Map<String, Object> m = new LinkedHashMap<>();
            i++; ws();
            if (peek() == '}') { i++; return m; }
            while (true) {
                ws();
                String k = string();
                ws();
                if (s.charAt(i++) != ':') throw err();
                ws();
                m.put(k, value());
                ws();
                char c = s.charAt(i++);
                if (c == '}') return m;
                if (c != ',') throw err();
            }
        }

        private List<Object> array() throws IOException {
            List<Object> l = new ArrayList<>();
            i++; ws();
            if (peek() == ']') { i++; return l; }
            while (true) {
                ws();
                l.add(value());
                ws();
                char c = s.charAt(i++);
                if (c == ']') return l;
                if (c != ',') throw err();
            }
        }

        private String string() throws IOException {
            if (s.charAt(i) != '"') throw err();
            i++;
            StringBuilder b = new StringBuilder();
            while (true) {
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c == '\\') {
                    char e = s.charAt(i++);
                    switch (e) {
                        case 'n': b.append('\n'); break;
                        case 't': b.append('\t'); break;
                        case 'r': b.append('\r'); break;
                        case 'b': b.append('\b'); break;
                        case 'f': b.append('\f'); break;
                        case 'u': b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
                        default: b.append(e);
                    }
                } else {
                    b.append(c);
                }
            }
        }

        private Object number() throws IOException {
            int start = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            String n = s.substring(start, i);
            if (n.isEmpty()) throw err();
            if (n.contains(".") || n.contains("e") || n.contains("E")) return Double.parseDouble(n);
            return Long.parseLong(n);
        }

        private void expect(String word) throws IOException {
            if (!s.startsWith(word, i)) throw err();
            i += word.length();
        }

        private char peek() { return i < s.length() ? s.charAt(i) : '\0'; }

        private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

        private IOException err() { return new IOException("couldn't read a reply from the internet"); }
    }
}
