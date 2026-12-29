// OXYGEN's own Microsoft sign-in. It happens on Microsoft's page in the player's browser, so no password is ever typed
// here. Afterwards Minecraft's own servers say who it is and whether that account owns the game; without a yes nothing starts.
// It works once Mojang has put OXYGEN's app ID on its list (help.minecraft.net, "Java Edition Game Service API Review").

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.*;

final class SignIn {
    private SignIn() { }

    private static final String MICROSOFT = System.getProperty("oxygen.microsoft", "https://login.microsoftonline.com/consumers/oauth2/v2.0/");
    private static final String XBOX = System.getProperty("oxygen.xbox", "https://user.auth.xboxlive.com/user/authenticate");
    private static final String XSTS = System.getProperty("oxygen.xsts", "https://xsts.auth.xboxlive.com/xsts/authorize");
    private static final String GAME = System.getProperty("oxygen.services", "https://api.minecraftservices.com/");
    private static final String SCOPE = "XboxLive.signin offline_access";
    private static final Path FILE = Kit.HOME.resolve("account");

    /** Somebody who owns the game. {@code token} lets the game play as them until {@code until} (seconds since 1970). */
    record Account(String name, String uuid, String token, long until, String again) {
        boolean fresh() { return until - System.currentTimeMillis() / 1000 > 1800; }
    }

    /** What the player has to do in the browser. */
    record Code(String code, String page, String device, int every, long until) { }

    enum Why { AGAIN, NOT_LISTED, NO_GAME, OTHER }

    /** A no that the player should read. */
    static final class Refused extends IOException {
        private static final long serialVersionUID = 1;
        final Why why;

        Refused(Why why, String text) {
            super(text);
            this.why = why;
        }
    }

    private static String app = "";
    private static Account now;
    private static boolean read;

    /** The app ID comes with the list of versions, so that it can be switched on for everybody at once. */
    static void use(String id) { app = System.getProperty("oxygen.app", id == null ? "" : id); }

    static String app() { return app; }

    static boolean possible() { return !app.isEmpty() && Game.possible(); }

    // ------------------------------------------------------------------ who it is

    /** Who signed in last time, or null. Doesn't ask anybody. */
    static synchronized Account last() {
        if (!read) {
            read = true;
            try {
                if (Files.exists(FILE)) {
                    Object o = Kit.Json.parse(new String(open(Files.readAllBytes(FILE)), StandardCharsets.UTF_8));
                    now = new Account(Kit.Json.str(o, "name"), Kit.Json.str(o, "uuid"), Kit.Json.str(o, "token"), Long.parseLong(Kit.Json.str(o, "until")), Kit.Json.str(o, "again"));
                }
            } catch (Exception e) {
                System.err.println("The saved sign-in can't be read: " + e); // from another computer or person, or damaged
            }
        }
        return now;
    }

    private static synchronized void keep(Account a) throws IOException {
        now = a;
        read = true;
        if (a == null) {
            Files.deleteIfExists(FILE);
            return;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", a.name);
        m.put("uuid", a.uuid);
        m.put("token", a.token);
        m.put("until", a.until);
        m.put("again", a.again);
        Files.createDirectories(FILE.getParent());
        Path tmp = FILE.resolveSibling("account.tmp");
        Files.deleteIfExists(tmp);
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) Files.createFile(tmp, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        Files.write(tmp, close(Kit.Json.write(m, "").getBytes(StandardCharsets.UTF_8)));
        Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
    }

    static void out() throws IOException { keep(null); }

    /** On Windows only this person on this computer can open the file; elsewhere only their user can read it. */
    private static byte[] close(byte[] b) {
        byte[] c = Sys.lock(b);
        if (c == null) return b;
        byte[] out = Arrays.copyOf(new byte[]{'O', 'X', 'Y', 1}, c.length + 4);
        System.arraycopy(c, 0, out, 4, c.length);
        return out;
    }

    private static byte[] open(byte[] b) throws IOException {
        if (b.length < 4 || b[0] != 'O' || b[1] != 'X' || b[2] != 'Y' || b[3] != 1) return b;
        byte[] c = Sys.unlock(Arrays.copyOfRange(b, 4, b.length));
        if (c == null) throw new IOException("Windows doesn't open it");
        return c;
    }

    /** Somebody the game can start with right now. Asks Microsoft again when the last answer is too old. */
    static Account ready() throws IOException, InterruptedException {
        Account a = last();
        if (a == null) throw new Refused(Why.AGAIN, "Sign in first.");
        if (a.fresh()) return a;
        Answer r = form("token", Map.of("client_id", app, "grant_type", "refresh_token", "refresh_token", a.again, "scope", SCOPE));
        if (r.status != 200) {
            if (r.status >= 500 || r.status == 429) throw new IOException("Microsoft's sign-in has trouble right now. Try again in a few minutes.");
            throw new Refused(Why.AGAIN, "Microsoft wants you to sign in again.");
        }
        return game(r.text("access_token"), r.text("refresh_token") == null ? a.again : r.text("refresh_token"));
    }

    // ------------------------------------------------------------------ the first time

    static Code ask() throws IOException, InterruptedException {
        Answer r = form("devicecode", Map.of("client_id", app, "scope", SCOPE));
        if (r.status != 200) throw new IOException("Microsoft's sign-in didn't start (" + r.status + ": " + r.text("error") + ").");
        String page = r.text("verification_uri");
        if (page == null || !page.startsWith("https://") && !MICROSOFT.startsWith("http://localhost")) throw new IOException("Microsoft's sign-in gave an odd answer.");
        return new Code(r.text("user_code"), page, r.text("device_code"), Math.max(1, (int) r.number("interval", 5)), System.currentTimeMillis() + 1000 * r.number("expires_in", 900));
    }

    /** Waits until it is done in the browser. {@code stop} says when the player gave up. */
    static Account wait(Code c, java.util.function.BooleanSupplier stop) throws IOException, InterruptedException {
        int every = c.every;
        while (System.currentTimeMillis() < c.until) {
            for (int i = 0; i < every * 5; i++) {
                if (stop.getAsBoolean()) return null;
                Thread.sleep(200);
            }
            Answer r;
            try {
                r = form("token", Map.of("client_id", app, "grant_type", "urn:ietf:params:oauth:grant-type:device_code", "device_code", c.device));
            } catch (IOException e) {
                continue; // the internet was away for a moment
            }
            if (r.status == 200) return game(r.text("access_token"), r.text("refresh_token"));
            switch (String.valueOf(r.text("error"))) {
                case "authorization_pending" -> { }
                case "slow_down" -> every += 5;
                case "authorization_declined" -> throw new Refused(Why.OTHER, "The sign-in was turned down in the browser.");
                case "expired_token" -> throw new Refused(Why.OTHER, "That took too long. Press Play to try again.");
                default -> {
                    if (r.status < 500) throw new IOException("Microsoft's sign-in didn't work (" + r.text("error") + ").");
                }
            }
        }
        throw new Refused(Why.OTHER, "That took too long. Press Play to try again.");
    }

    // ------------------------------------------------------------------ from Microsoft to the game

    private static Account game(String microsoft, String again) throws IOException, InterruptedException {
        Answer x = json(XBOX, Map.of("Properties", Map.of("AuthMethod", "RPS", "SiteName", "user.auth.xboxlive.com", "RpsTicket", "d=" + microsoft), "RelyingParty", "http://auth.xboxlive.com", "TokenType", "JWT"));
        if (x.status != 200) throw new IOException("Xbox didn't answer the sign-in (" + x.status + "). Try again in a few minutes.");
        Answer s = json(XSTS, Map.of("Properties", Map.of("SandboxId", "RETAIL", "UserTokens", List.of(x.text("Token"))), "RelyingParty", "rp://api.minecraftservices.com/", "TokenType", "JWT"));
        if (s.status != 200) {
            long e = s.number("XErr", 0);
            throw new Refused(Why.OTHER, e == 2148916233L ? "This Microsoft account has no Xbox profile yet. Make one at xbox.com, then try again."
                    : e == 2148916235L ? "Xbox isn't available in the country of this account, so it can't sign in."
                    : e == 2148916236L || e == 2148916237L ? "Xbox wants this account to confirm its age at xbox.com first."
                    : e == 2148916238L ? "This is a child's account. An adult has to add it to their Microsoft family first."
                    : "Xbox turned this account down (" + (e == 0 ? s.status : e) + ").");
        }
        Object who = Kit.Json.list(s.body, "DisplayClaims", "xui").stream().findFirst().orElse(null);
        Answer m = json(GAME + "authentication/login_with_xbox", Map.of("identityToken", "XBL3.0 x=" + Kit.Json.str(who, "uhs") + ";" + s.text("Token")));
        if (m.status == 403) throw new Refused(Why.NOT_LISTED, "Mojang hasn't put OXYGEN on its list yet, so the Minecraft Launcher still has to start the game.");
        if (m.status != 200) throw new IOException("Minecraft's servers didn't answer the sign-in (" + m.status + "). Try again in a few minutes.");
        String token = m.text("access_token");
        long until = System.currentTimeMillis() / 1000 + m.number("expires_in", 3600);

        // The game has to belong to this account, by purchase or by Game Pass, and it needs a player name.
        Answer has = get(GAME + "entitlements/mcstore", token), p = get(GAME + "minecraft/profile", token);
        if (p.status >= 500 || p.status == 429 || has.status >= 500 || has.status == 429) throw new IOException("Minecraft's servers have trouble right now. Try again in a few minutes.");
        if (p.status == 404 || p.text("id") == null) {
            throw new Refused(Why.NO_GAME, Kit.Json.list(has.body, "items").isEmpty() ? "This Microsoft account doesn't own Minecraft: Java Edition."
                    : "This account has no player name yet. Start the game once with the Minecraft Launcher and choose one.");
        }
        Account a = new Account(p.text("name"), p.text("id"), token, until, again);
        keep(a);
        return a;
    }

    // ------------------------------------------------------------------ asking

    private record Answer(int status, Object body) {
        String text(String k) { return Kit.Json.str(body, k); }

        long number(String k, long or) { return Kit.Json.get(body, k) instanceof Number n ? n.longValue() : or; }
    }

    private static Answer send(HttpRequest.Builder r) throws IOException, InterruptedException {
        HttpRequest q = r.header("Accept", "application/json").build();
        HttpResponse<String> a;
        try {
            a = Kit.HTTP.send(q, HttpResponse.BodyHandlers.ofString());
        } catch (java.net.ConnectException | java.net.http.HttpTimeoutException e) {
            throw e;
        } catch (IOException e) { // the other side had closed a connection that was kept open; asking again opens a new one
            Thread.sleep(300);
            a = Kit.HTTP.send(q, HttpResponse.BodyHandlers.ofString());
        }
        Object o = null;
        try {
            o = Kit.Json.parse(a.body());
        } catch (IOException ignored) { } // an error page
        return new Answer(a.statusCode(), o);
    }

    private static HttpRequest.Builder to(String url) { return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).header("User-Agent", "OXYGEN/" + Kit.VERSION + " (github.com/schoolmcst/minecraft-server-app)"); }

    private static Answer form(String what, Map<String, String> with) throws IOException, InterruptedException {
        StringJoiner b = new StringJoiner("&");
        with.forEach((k, v) -> b.add(k + "=" + Kit.enc(v)));
        return send(to(MICROSOFT + what).header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(b.toString())));
    }

    private static Answer json(String url, Object body) throws IOException, InterruptedException {
        return send(to(url).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(Kit.Json.write(body, ""))));
    }

    private static Answer get(String url, String token) throws IOException, InterruptedException { return send(to(url).header("Authorization", "Bearer " + token)); }
}
