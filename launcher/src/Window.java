// The launcher's one window: you on the bank of the lake, Play below you, a button to pick another version, and the settings at the bottom.

import java.awt.*;
import java.awt.event.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import javax.swing.*;

final class Window extends JFrame {
    private Catalog catalog;
    private Catalog.Version chosen;
    private final Look.Air all = new Look.Air();
    private final Versions versions = new Versions(all, this::choose, this::back);
    private final Look.Btn play = new Look.Btn("Play", null, true, this::play);
    private final Look.Drop change = new Look.Drop("Change version", this::pick);
    private final Look.Btn account = new Look.Btn("Sign in", null, false, this::account);
    private final Look.Btn copy = new Look.Btn("Copy code", null, false, () -> copy(true)), page = new Look.Btn("Open page", null, false, () -> browse()), stop = new Look.Btn("Cancel", null, false, () -> stopped = true);
    private final Look.Btn less = new Look.Btn("", Look.Icon.MINUS, false, () -> memory(-1)), more = new Look.Btn("", Look.Icon.PLUS, false, () -> memory(1));
    private final Look.Cell boost = new Look.Cell(Look.Icon.BOLT, "FPS boost", true, !"no".equals(Kit.get("boost", "yes")), this::boost);
    private final Look.Cell folder = new Look.Cell(Look.Icon.FOLDER, "My mods", false, false, this::openFolder);
    private final Hero hero = new Hero();
    private String line = "Loading the version list…"; // what there is to say; null for nothing
    private double share = -1;
    private boolean busy, bad;
    private SignIn.Code code; // while the player signs in on Microsoft's page
    private volatile boolean stopped;
    private boolean unlisted; // Mojang doesn't know OXYGEN yet; asked once each time OXYGEN opens

    Window() {
        super("OXYGEN");
        setIconImage(Look.ICON);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        Rectangle free = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds(); // small laptops with large letters
        setMinimumSize(new Dimension(Math.min(960, free.width), Math.min(610, free.height)));
        setSize(Math.min(1020, free.width), Math.min(660, free.height));
        setLocationRelativeTo(null);
        all.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        all.add(hero, BorderLayout.CENTER);
        setContentPane(all);
        setGlassPane(versions);
        play.setEnabled(false);
        change.setEnabled(false);
        less.getAccessibleContext().setAccessibleName("Less memory");
        more.getAccessibleContext().setAccessibleName("More memory");
        folder.setToolTipText("Open the folder for mods of your own");
        getRootPane().setDefaultButton(play);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) { hero.requestFocusInWindow(); } // the Enter key is for Play, and nothing else lights up
        });
        settings();
    }

    // ------------------------------------------------------------------ the version

    /** Opens the page with all versions. */
    private void pick() {
        if (busy || catalog == null) return;
        getRootPane().setDefaultButton(null); // the Enter key belongs to that page now
        versions.open(catalog, chosen);
    }

    private void back() {
        getRootPane().setDefaultButton(play);
        hero.requestFocusInWindow();
    }

    /** What's new, once after an update. */
    private List<String> news = List.of();

    private void news(Catalog c) {
        String seen = Kit.get("news", null);
        if (!c.reached || c.news.equals(seen)) return;
        if (seen != null) news = c.notes.subList(0, Math.min(4, c.notes.size()));
        Kit.set("news", c.news);
    }

    private void choose(Catalog.Version v) {
        if (chosen != null && v != chosen) Kit.set("version", v.id); // picked by hand; without that it stays with the newest one
        chosen = v;
        play.below = "Minecraft " + v.id;
        play.repaint();
        change.cube = Versions.cube(v);
        change.repaint();
        if (!busy) {
            bad = false;
            share = -1;
            line = !catalog.reached && v.fabric ? "OXYGEN's own files can't be reached right now, so its menus are missing. Try again in a few minutes."
                    : v.menu ? null
                    : v.fabric ? "OXYGEN's menus aren't on this version yet. " + (v.boost ? "The FPS boost works." : "It starts with Fabric, for mods of your own.")
                    : "This version starts as plain Minecraft.";
            play.setEnabled(true);
            change.setEnabled(true);
        }
        settings();
    }

    // ------------------------------------------------------------------ the settings

    private static int gb() { return Integer.parseInt(Kit.get("memory", "0")); }

    private void memory(int d) {
        int most = 16, now = gb();
        try {
            most = (int) Math.max(3, ((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getTotalMemorySize() / (1L << 30) * 3 / 4);
        } catch (Throwable ignored) { }
        int next = d > 0 ? (now == 0 ? 3 : Math.min(most, now + 1)) : now <= 3 ? 0 : now - 1;
        Kit.set("memory", String.valueOf(next));
        settings();
    }

    private void boost() {
        Kit.set("boost", boost.isSelected() ? "yes" : "no");
        settings();
    }

    private void settings() {
        boolean can = chosen == null || chosen.boost, mods = chosen == null || chosen.fabric;
        boost.setEnabled(can);
        boost.value = !can ? "Not here yet" : !boost.isSelected() ? "Off" : chosen != null && !chosen.shaders ? "On" : "With shaders";
        folder.setEnabled(mods);
        folder.value = mods ? "Open folder" : "Not here yet";
        hero.arrange();
    }

    // ------------------------------------------------------------------ what is in the window

    /** You on the bank, Play and the version below, then what is going on, and the settings on a bar at the bottom. */
    private final class Hero extends JPanel {
        private static final int BAR = 64, MOST = 780, PLAY_W = 300, PLAY_H = 64, NEXT = 12, CARD_W = 484, CARD_H = 262, NEWS_W = 258, IN = 20;
        private static final float SAY = 14f;

        private List<String> said = List.of(), fresh = List.of();
        private final List<Integer> freshAt = new ArrayList<>(); // how far down each line of the news is
        private Rectangle memory = new Rectangle(), talk = new Rectangle(), card = new Rectangle(), notes = new Rectangle();
        private final List<Look.Air.Glass> glass = new ArrayList<>();

        Hero() {
            super(null);
            setOpaque(false);
            setFocusable(true);
            for (JComponent c : List.of(play, change, boost, less, more, folder)) add(c);
            for (JComponent c : List.of(copy, page, stop, account)) {
                c.setVisible(false);
                add(c);
            }
            MouseAdapter m = new MouseAdapter() {
                private boolean on(MouseEvent e) { return share < 0 && chosen != null && talk.contains(e.getPoint()); }

                @Override
                public void mousePressed(MouseEvent e) { // a click takes the message away
                    if (!on(e)) return;
                    line = null;
                    setCursor(null);
                    arrange();
                }

                @Override
                public void mouseMoved(MouseEvent e) { setCursor(on(e) ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : null); }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }

        private int bar() { return getHeight() - BAR; }

        /** The room for messages between the version and the bar; low windows have less, and then a long message takes the place of the version. */
        private int room() { return getHeight() >= 560 ? 84 : 44; }

        private int floor() { return bar() - NEXT - room() - NEXT - change.getPreferredSize().height - NEXT - PLAY_H - 14; }

        /** The size of the name: smaller on low screens, so that there is room for somebody under it, and larger in a large window. */
        private int logo() {
            int f = floor();
            return f >= 600 ? 6 : f >= 480 ? 5 : f >= 284 ? 4 : f >= 195 ? 3 : 2;
        }

        @Override
        public void doLayout() { arrange(); }

        /** Puts everything into its place, and the glass under it. */
        void arrange() {
            int all = getWidth(), mid = all / 2, w = Math.min(all, MOST), left = mid - w / 2, y = bar();
            if (all < 100) return;
            glass.clear();
            Dimension d = account.getPreferredSize();
            account.setBounds(all - d.width, 2, d.width, d.height);

            // the bar: three settings next to each other
            int one = w * 34 / 100, two = w * 37 / 100, three = w - one - two;
            boost.setBounds(left + 6, y + 6, one - 12, BAR - 12);
            memory = new Rectangle(left + one + 6, y + 6, two - 12, BAR - 12);
            more.setBounds(memory.x + memory.width - 8 - 32, y + (BAR - 32) / 2, 32, 32);
            less.setBounds(memory.x + memory.width - 8 - 32 - 6 - 32, y + (BAR - 32) / 2, 32, 32);
            folder.setBounds(left + one + two + 6, y + 6, three - 12, BAR - 12);
            pane(new Rectangle(left, y, w, BAR), 20);

            // Play, the version, and what there is to say
            y = floor() + 14;
            play.setBounds(mid - PLAY_W / 2, y, PLAY_W, PLAY_H);
            y += PLAY_H + NEXT;
            boolean works = share >= 0;
            said = line == null || code != null ? List.of() : works ? List.of(line) : wrap(line, SAY, Math.min(all, 620) - 72);
            int n = Math.min(3, said.size()), high = works ? 58 : n * 20 + 20;
            d = change.getPreferredSize();
            boolean both = code == null && !works && high <= room() + 4;
            change.setVisible(both || code == null && said.isEmpty());
            if (change.isVisible()) {
                change.setBounds(mid - d.width / 2, y, d.width, d.height);
                pane(change.getBounds(), d.height / 2);
                y += d.height + NEXT;
            }
            if (said.isEmpty()) talk = new Rectangle();
            else {
                int wide = 0;
                for (String s : said) wide = Math.max(wide, Look.wide(this, Look.BODY, SAY, s));
                wide = works ? 420 : wide + 72;
                talk = new Rectangle(mid - wide / 2, y, wide, high);
                pane(talk, Math.min(18, high / 2));
            }

            // news, or the code for Microsoft's page
            fresh = new ArrayList<>();
            freshAt.clear();
            int down = 53;
            for (String s : news) {
                for (String t : wrap(s, 13f, NEWS_W - 36)) {
                    fresh.add(t);
                    freshAt.add(down);
                    down += 18;
                }
                down += 6;
            }
            notes = new Rectangle(all - NEWS_W, account.isVisible() ? 50 : 2, NEWS_W, down - 7);
            if (code != null || news.isEmpty() || works || notes.y + notes.height > bar() - 20 || notes.x < mid + 48 * logo()) notes = new Rectangle();
            else pane(notes, 18);
            card = code == null ? new Rectangle() : new Rectangle(mid - CARD_W / 2, 20 * logo() + 22, CARD_W, CARD_H);
            if (code != null) pane(card, 20);
            int x = card.x + IN;
            for (Look.Btn b : List.of(copy, page, stop)) {
                d = b.getPreferredSize();
                b.setBounds(x, card.y + CARD_H - d.height - IN, d.width, d.height);
                x += d.width + 8;
            }

            Point at = SwingUtilities.convertPoint(this, mid, floor(), Window.this.all);
            Window.this.all.place(at.x, at.y, at.x - 165, code == null ? floor() - 20 * logo() - 6 : 0);
            Window.this.all.glass(glass);
            repaint();
        }

        private void pane(Rectangle r, int round) { glass.add(new Look.Air.Glass(SwingUtilities.convertRectangle(this, r, all), round)); }

        /** Instead of you and Play: the code for Microsoft's page. */
        private void signIn(Look.Pen p) {
            int x = card.x, y = card.y;
            p.text("Sign in with Microsoft", Look.BOLD, 18f, x + IN, y + 38, Look.TEXT, 0);
            int ty = y + 64;
            for (String s : wrap("Microsoft's page just opened in your browser. If it asks for a code, use this one:", SAY, CARD_W - 2 * IN)) {
                p.text(s, Look.BODY, SAY, x + IN, ty, Look.white(225), 0);
                ty += 20;
            }
            p.round(x + IN, y + 98, CARD_W - 2 * IN, 58, 14, Look.night(110));
            p.lit(x + IN, y + 98, CARD_W - 2 * IN, 58, 14, 0.16f, 1f);
            p.text(String.join(" ", code.code().split("")), Look.BOLD, 26f, x + CARD_W / 2.0, y + 136, Look.TEXT, 0.5);
            p.text("OXYGEN never sees your password.", Look.BODY, 13f, x + IN, y + 180, Look.MUTED, 0);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            p.picture(Look.WORDMARK, getWidth() / 2, -3.5 * logo(), logo());
            if (code != null) signIn(p);
            if (!notes.isEmpty()) {
                p.text("New", Look.BOLD, 17f, notes.x + 18, notes.y + 30, Look.TEXT, 0);
                for (int i = 0; i < fresh.size(); i++) p.text(fresh.get(i), Look.BODY, 13f, notes.x + 18, notes.y + freshAt.get(i), Look.white(215), 0);
            }
            if (!talk.isEmpty()) {
                double mid = talk.x + talk.width / 2.0;
                if (share >= 0) {
                    p.text(p.trim(line, Look.BODY, SAY, talk.width - 40), Look.BODY, SAY, mid, talk.y + 26, Look.TEXT, 0.5);
                    p.round(talk.x + 20, talk.y + 38, talk.width - 40, 6, 3, Look.white(44));
                    double full = (talk.width - 40) * Math.min(1, share);
                    if (full >= 6) p.round(talk.x + 20, talk.y + 38, full, 6, 3, p.sunrise(talk.x + 20, talk.width - 40, 1f));
                } else {
                    for (int i = 0; i < Math.min(3, said.size()); i++) p.text(said.get(i), Look.BODY, SAY, mid, talk.y + 25 + i * 20, bad ? Look.WARN : Look.white(236), 0.5);
                    if (chosen != null) p.icon(Look.Icon.CROSS, talk.x + talk.width - 18, talk.y + 20, 12, Look.white(130));
                }
            }
            for (int x : new int[]{boost.getX() + boost.getWidth() + 6, memory.x + memory.width + 6}) p.round(x, bar() + 16, 1, BAR - 32, 0, Look.white(30));
            p.g.translate(p.px(memory.x), p.px(memory.y));
            Look.face(p, Look.Icon.CHIP, "Memory", gb() == 0 ? "Automatic" : gb() + " GB", memory.width, memory.height, true, false, 84);
            p.done();
        }

        private List<String> wrap(String s, float size, int w) {
            List<String> out = new ArrayList<>();
            StringBuilder b = new StringBuilder();
            for (String word : s.split(" ")) {
                if (b.length() > 0 && Look.wide(this, Look.BODY, size, b + " " + word) > w) {
                    out.add(b.toString());
                    b.setLength(0);
                }
                b.append(b.length() == 0 ? "" : " ").append(word);
            }
            out.add(b.toString());
            return out;
        }
    }

    // ------------------------------------------------------------------ doing things

    void load() {
        new Thread(() -> {
            try {
                Catalog c = Catalog.load();
                SwingUtilities.invokeLater(() -> {
                    catalog = c;
                    news(c);
                    whoText();
                    Catalog.Version v = c.find(Kit.get("version", ""));
                    if (v == null) v = c.best();
                    Versions.colors(c);
                    if (v != null) choose(v);
                });
            } catch (Exception e) {
                e.printStackTrace();
                say("The version list can't be loaded. Check your internet, then open OXYGEN again.", -1, true);
            }
        }, "versions").start();
    }

    private void say(String s, double part, boolean wrong) {
        SwingUtilities.invokeLater(() -> {
            line = s;
            share = part;
            bad = wrong;
            hero.arrange();
        });
    }

    private void play() {
        if (busy || chosen == null) return;
        if (SignIn.possible() && !unlisted) direct();
        else official();
    }

    private void work(boolean on) {
        busy = on;
        all.calm(on);
        play.setEnabled(!on && chosen != null);
        change.setEnabled(!on && chosen != null);
        account.setEnabled(!on);
        whoText();
    }

    /** Starts the game itself, once the player is signed in. The Minecraft Launcher stays closed. */
    private void direct() {
        Catalog.Version v = chosen;
        boolean fast = boost.isSelected();
        work(true);
        new Thread(() -> {
            Runnable next = null;
            try {
                say("Checking your account", 0, false);
                SignIn.Account who = who();
                if (who == null) say("Press Play when you want to sign in.", -1, false);
                else {
                    String id = Prepare.run(catalog, v, fast, (s, d) -> say(s, d * 0.2, false));
                    Process p = Game.start(v, id, who, gb(), (s, d) -> say(s, 0.2 + d * 0.8, false));
                    watch(p, new Game.Ear(p, who), v);
                }
            } catch (SignIn.Refused e) {
                if (e.why == SignIn.Why.NOT_LISTED) {
                    unlisted = true;
                    next = this::official;
                } else say(e.getMessage(), -1, true);
            } catch (Exception e) {
                e.printStackTrace();
                if (offline(e)) next = this::official; // it can start games it already has without the internet
                else say(trouble(e), -1, true);
            }
            Runnable then = next;
            SwingUtilities.invokeLater(() -> {
                work(false);
                if (then != null) then.run();
            });
        }, "play").start();
    }

    private static boolean offline(Throwable e) {
        for (; e != null; e = e.getCause()) if (e instanceof java.net.ConnectException || e instanceof java.net.UnknownHostException || e instanceof java.nio.channels.UnresolvedAddressException) return true;
        return false;
    }

    private static String trouble(Exception e) {
        if (e instanceof java.nio.file.FileSystemException) return "Something still has OXYGEN's files open. Close Minecraft, then press Play again.";
        return e.getMessage() == null ? e.toString() : e.getMessage();
    }

    /** Somebody who may play, after signing in if that is needed; null when the player gave up. */
    private SignIn.Account who() throws java.io.IOException, InterruptedException {
        try {
            return SignIn.ready();
        } catch (SignIn.Refused e) {
            if (e.why != SignIn.Why.AGAIN) throw e;
        }
        SignIn.Code c = SignIn.ask();
        stopped = false;
        SwingUtilities.invokeLater(() -> {
            card(c);
            copy(false);
            browse();
        });
        try {
            return SignIn.wait(c, () -> stopped);
        } finally {
            SwingUtilities.invokeLater(() -> {
                card(null);
                toFront();
            });
        }
    }

    private void card(SignIn.Code c) {
        code = c;
        play.setVisible(c == null);
        for (JComponent x : List.of(copy, page, stop)) x.setVisible(c != null);
        copy.setText("Copy code");
        hero.arrange();
    }

    private void copy(boolean asked) {
        try {
            getToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(code.code()), null);
            if (asked) copy.setText("Copied");
        } catch (IllegalStateException ignored) { } // another program is using the clipboard
    }

    private void browse() {
        String at = code.page();
        if (at.equals("https://www.microsoft.com/link")) at += "?otc=" + code.code(); // then the code is already filled in
        try {
            Desktop.getDesktop().browse(java.net.URI.create(at));
        } catch (Exception e) {
            page.setText(code.page().replace("https://www.", "")); // to be typed by hand
            hero.arrange();
        }
    }

    private void whoText() {
        SignIn.Account a = SignIn.possible() ? SignIn.last() : null;
        account.setText(a == null ? "Sign in" : a.name());
        account.setVisible(SignIn.possible() && !unlisted);
        hero.arrange();
    }

    /** The button with the player's name. */
    private void account() {
        if (busy) return;
        if (SignIn.last() != null) {
            if (!Look.ask(this, "You're signed in as " + SignIn.last().name() + ".", "Sign out", "Stay signed in", false)) return;
            try {
                SignIn.out();
                say("Signed out. Press Play to sign in again.", -1, false);
            } catch (java.io.IOException e) {
                say("That didn't work. Try again.", -1, true);
            }
            whoText();
            return;
        }
        work(true);
        new Thread(() -> {
            try {
                SignIn.Account a = who();
                say(a == null ? "Press Play when you want to sign in." : "Hi " + a.name() + "! Press Play to start.", -1, false);
            } catch (SignIn.Refused e) {
                unlisted = e.why == SignIn.Why.NOT_LISTED;
                say(e.getMessage(), -1, !unlisted);
            } catch (Exception e) {
                e.printStackTrace();
                say(offline(e) ? "There's no internet right now." : trouble(e), -1, true);
            }
            SwingUtilities.invokeLater(() -> work(false));
        }, "sign-in").start();
    }

    /** Goes away once the game is there. If the game closes right away instead, this comes back and says so. */
    private void watch(Process p, Game.Ear ear, Catalog.Version v) throws InterruptedException {
        say("Minecraft " + v.id + " is opening", 1, false);
        boolean there = false;
        for (int i = 0, since = 0; i < 900 && since < 120; i++) { // looks 5 times a second, for up to 3 minutes
            if (p.waitFor(200, java.util.concurrent.TimeUnit.MILLISECONDS)) break;
            if (!there && (Sys.able() ? Sys.window(p.pid()) != 0 : ear.opened())) {
                there = true;
                SwingUtilities.invokeLater(() -> setVisible(false));
            }
            if (there) since++;
        }
        if (p.isAlive() || p.exitValue() == 0) System.exit(0);
        String where = "";
        try {
            Path f = Kit.HOME.resolve("last-problem.txt");
            Files.write(f, ear.heard());
            where = " What it said last is in " + f + ".";
        } catch (java.io.IOException ignored) { }
        say("Minecraft closed with a problem (" + p.exitValue() + "). If you added mods of your own, take the newest one out and try again." + where, -1, true);
        SwingUtilities.invokeLater(() -> {
            setVisible(true);
            toFront();
        });
    }

    /** The game is there, so this goes away, and the Minecraft Launcher too. */
    private void follow(Hands hands, Hands.End e) throws InterruptedException {
        SwingUtilities.invokeLater(() -> setVisible(false));
        Sys.front(e.window());
        for (int i = 0; i < 40; i++) {
            Thread.sleep(250);
            if (e.game().isAlive()) continue;
            hands.sorry();
            say("Minecraft closed right away. If the Minecraft Launcher shows a problem, that is why.", -1, true);
            SwingUtilities.invokeLater(() -> setVisible(true));
            return;
        }
        hands.leave();
        for (int i = 0; i < 12 && e.game().isAlive(); i++) Thread.sleep(250);
        if (e.game().isAlive()) System.exit(0);
        Kit.set("close", "no"); // here the game doesn't survive without the Minecraft Launcher, so that stays from now on
        say("Minecraft closed together with the Minecraft Launcher. Press Play again: from now on OXYGEN leaves that one in the task bar.", -1, true);
        SwingUtilities.invokeLater(() -> setVisible(true));
    }

    /** The way that always works: the Minecraft Launcher starts the game, with the account that is signed in there. */
    private void official() {
        if (!Official.everOpened()) {
            say("Open the Minecraft Launcher once and sign in, then press Play here again.", -1, true);
            Official.open();
            return;
        }
        List<ProcessHandle> open = Official.running();
        if (!open.isEmpty() && (!Sys.able() || Hands.open())) { // without a window there is nothing to interrupt
            if (!Look.ask(this, "The Minecraft Launcher is open. It only notices OXYGEN when it starts, so it has to close first.\nA game that is already running keeps running.", "Close it for me", "Cancel", true)) return;
        }
        Catalog.Version v = chosen;
        boolean fast = boost.isSelected();
        work(true);
        new Thread(() -> {
            try {
                if (!open.isEmpty() && !Official.close(open)) throw new java.io.IOException("The Minecraft Launcher didn't close. Close it yourself, then press Play again.");
                boolean alone = Hands.possible();
                String id = Prepare.run(catalog, v, fast, (s, d) -> say(s, alone ? d * 0.3 : d, false));
                java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
                java.awt.image.BufferedImage small = new java.awt.image.BufferedImage(128, 128, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = small.createGraphics(); // half as large: every square of the icon stays whole
                g.drawImage(Look.ICON, 0, 0, 128, 128, null);
                g.dispose();
                javax.imageio.ImageIO.write(small, "png", png);
                Official.addProfile(id, v, gb(), png.toByteArray());
                Hands hands = alone ? Hands.ready(v, id, (s, d) -> say(s, d, false)) : null;
                if (!Boolean.getBoolean("oxygen.noopen") && !Official.open()) throw new java.io.IOException("Everything is ready, but the Minecraft Launcher wasn't found. Open it yourself and choose OXYGEN " + v.id + ".");
                if (hands == null) say("The Minecraft Launcher is opening. Press Play there. It should say OXYGEN " + v.id + " next to the button; if not, pick it from that list.", -1, false);
                else {
                    Hands.End e = hands.play();
                    if (e.why() == null) follow(hands, e);
                    else say(e.why(), -1, false);
                }
            } catch (Exception e) {
                e.printStackTrace();
                say(trouble(e), -1, true);
            }
            SwingUtilities.invokeLater(() -> work(false));
        }, "play").start();
    }

    private void openFolder() {
        if (chosen == null) return;
        try {
            Path p = Prepare.mods(chosen.id);
            Files.createDirectories(p);
            Desktop.getDesktop().open(p.toFile());
            say("Put your own mods for " + chosen.id + " in this folder. OXYGEN leaves them alone.", -1, false);
        } catch (Exception e) {
            say("The folder can't be opened.", -1, true);
        }
    }
}
