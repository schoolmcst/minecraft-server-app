// The launcher's one window: every Minecraft version on the left, the chosen one on the right with a Play button, the settings below.

import java.awt.*;
import java.awt.event.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.event.*;

final class Window extends JFrame {
    private enum Show { OXYGEN("OXYGEN"), RELEASES("Releases"), SNAPSHOTS("Snapshots"), OLD("Old");

        final String label;

        Show(String l) { label = l; }
    }

    private Catalog catalog;
    private Catalog.Version chosen;
    private Show show = Show.RELEASES;
    private final DefaultListModel<Catalog.Version> model = new DefaultListModel<>();
    private final JList<Catalog.Version> list = new JList<>(model);
    private final Search search = new Search();
    private final Tabs tabs = new Tabs();
    private final Side side = new Side();
    private final Look.Btn play = new Look.Btn("Play", null, true, this::play);
    private final Look.Btn account = new Look.Btn("Sign in", null, false, this::account);
    private final Look.Btn copy = new Look.Btn("Copy code", null, false, () -> copy(true)), page = new Look.Btn("Open page", null, false, () -> browse()), stop = new Look.Btn("Cancel", null, false, () -> stopped = true);
    private final Look.Btn less = new Look.Btn("", Look.Icon.MINUS, false, () -> memory(-1)), more = new Look.Btn("", Look.Icon.PLUS, false, () -> memory(1));
    private final Look.Cell boost = new Look.Cell(Look.Icon.BOLT, "FPS boost", true, !"no".equals(Kit.get("boost", "yes")), this::boost);
    private final Look.Cell folder = new Look.Cell(Look.Icon.FOLDER, "My mods", false, false, this::openFolder);
    private final Hero hero = new Hero();
    private final Look.Air all = new Look.Air();
    private String line = "Loading the version list…"; // what there is to say; null shows what the version comes with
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
        all.add(side, BorderLayout.WEST);
        all.add(hero, BorderLayout.CENTER);
        setContentPane(all);
        play.setEnabled(false);
        less.getAccessibleContext().setAccessibleName("Less memory");
        more.getAccessibleContext().setAccessibleName("More memory");
        folder.setToolTipText("Open the folder for mods of your own");
        getRootPane().setDefaultButton(play);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) { list.requestFocusInWindow(); }
        });
        settings();
    }

    // ------------------------------------------------------------------ left: the versions

    /** A pane with the search on top, one row to pick a kind of version, and the versions. */
    private final class Side extends JPanel {
        private static final int WIDE = 292, IN = 14, SEARCH_H = 42, TABS_H = 34, ROW = 48;
        private final JScrollPane scroll = new JScrollPane(list, ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        Side() {
            super(null);
            setOpaque(false);
            setPreferredSize(new Dimension(WIDE, 100));
            search.getDocument().addDocumentListener(new DocumentListener() {
                public void insertUpdate(DocumentEvent e) { refill(); }
                public void removeUpdate(DocumentEvent e) { refill(); }
                public void changedUpdate(DocumentEvent e) { refill(); }
            });
            list.setOpaque(false);
            list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            list.setCellRenderer(new Row());
            list.addListSelectionListener(e -> {
                if (!e.getValueIsAdjusting() && list.getSelectedValue() != null) choose(list.getSelectedValue());
            });
            MouseAdapter mouse = new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2 && play.isEnabled()) play(); }

                @Override
                public void mouseMoved(MouseEvent e) { over(list.locationToIndex(e.getPoint())); }

                @Override
                public void mouseExited(MouseEvent e) { over(-1); }

                private void over(int i) {
                    if (Row.hot == i) return;
                    Row.hot = i;
                    list.repaint();
                }
            };
            list.addMouseListener(mouse);
            list.addMouseMotionListener(mouse);
            scroll.setBorder(null);
            scroll.setOpaque(false);
            scroll.getViewport().setOpaque(false);
            scroll.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
            scroll.getVerticalScrollBar().setPreferredSize(new Dimension(12, 0));
            scroll.getVerticalScrollBar().setUI(new Bar());
            scroll.getVerticalScrollBar().setOpaque(false);
            scroll.getVerticalScrollBar().setBorder(null);
            add(search);
            add(tabs);
            add(scroll);
        }

        @Override
        public void doLayout() {
            int w = getWidth(), y = IN;
            search.setBounds(IN, y, w - 2 * IN, SEARCH_H);
            y += SEARCH_H + 10;
            tabs.setBounds(IN, y, w - 2 * IN, TABS_H);
            y += TABS_H + 10;
            int room = getHeight() - y - 10, rows = Math.max(1, Math.round(room / (float) ROW)); // only whole rows, so none is cut in half
            list.setFixedCellHeight(room / rows);
            scroll.getVerticalScrollBar().setUnitIncrement(room / rows);
            scroll.setBounds(8, y, w - 10, room / rows * rows); // the bar for scrolling is in the margin
        }
    }

    private void pick(Show s) {
        show = s;
        refill();
    }

    private void refill() {
        if (catalog == null) return;
        String q = search.getText().trim().toLowerCase(Locale.ROOT);
        model.clear();
        for (Catalog.Version v : catalog.versions) {
            boolean in = !q.isEmpty() ? v.id.toLowerCase(Locale.ROOT).contains(q) : switch (show) {
                case OXYGEN -> v.menu;
                case RELEASES -> v.kind == Catalog.Kind.RELEASE;
                case SNAPSHOTS -> v.kind == Catalog.Kind.SNAPSHOT;
                case OLD -> v.kind == Catalog.Kind.OLD;
            };
            if (in) model.addElement(v);
        }
        if (chosen != null && model.contains(chosen)) list.setSelectedValue(chosen, true);
        tabs.set(q.isEmpty() ? show : null);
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
        if (!busy) {
            bad = false;
            share = -1;
            line = !catalog.reached && v.fabric ? "OXYGEN's own files can't be reached right now, so its menus are missing. Try again in a few minutes." : null;
            play.setEnabled(true);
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

    // ------------------------------------------------------------------ right: the chosen one

    /** You on the bank, Play below, then what is going on, and the settings on a bar at the bottom. */
    private final class Hero extends JPanel {
        private static final int GAP = 18, BAR = 64, TALK = 112, PLAY_W = 300, PLAY_H = 64, CARD_W = 484, CARD_H = 262, CARD_Y = 98, NEWS_W = 258, IN = 20;
        private static final float SAY = 14f;
        private record Has(Look.Icon icon, String name, boolean here) { }

        private List<String> said = List.of(), fresh = List.of();
        private final List<Integer> freshAt = new ArrayList<>(); // how far down each line of the news is
        private List<Has> has = List.of();
        private Rectangle memory = new Rectangle();
        private final List<Look.Air.Glass> glass = new ArrayList<>();
        private Rectangle talk = new Rectangle(), card = new Rectangle(), notes = new Rectangle();
        private final List<Rectangle> chips = new ArrayList<>();

        Hero() {
            super(null);
            setOpaque(false);
            for (JComponent c : List.of(play, boost, less, more, folder)) add(c);
            for (JComponent c : List.of(copy, page, stop, account)) {
                c.setVisible(false);
                add(c);
            }
        }

        private int bar() { return getHeight() - BAR; }

        private int floor() { return bar() - TALK - PLAY_H - 14; }

        /** The size of the name: smaller on low screens, so that there is room for somebody under it. */
        private int logo() { return floor() >= 290 ? 4 : floor() >= 195 ? 3 : 2; }

        @Override
        public void doLayout() { arrange(); }

        /** Puts everything into its place, and the glass under it. */
        void arrange() {
            int w = getWidth() - GAP, mid = GAP + w / 2, y = bar();
            if (w < 100) return;
            glass.clear();
            play.setBounds(mid - PLAY_W / 2, floor() + 14, PLAY_W, PLAY_H);
            Dimension a = account.getPreferredSize();
            account.setBounds(GAP + w - a.width, 2, a.width, a.height);

            // the bar: three settings next to each other
            int one = w * 34 / 100, two = w * 37 / 100, three = w - one - two;
            boost.setBounds(GAP + 6, y + 6, one - 12, BAR - 12);
            memory = new Rectangle(GAP + one + 6, y + 6, two - 12, BAR - 12);
            more.setBounds(memory.x + memory.width - 8 - 32, y + (BAR - 32) / 2, 32, 32);
            less.setBounds(memory.x + memory.width - 8 - 32 - 6 - 32, y + (BAR - 32) / 2, 32, 32);
            folder.setBounds(GAP + one + two + 6, y + 6, three - 12, BAR - 12);
            pane(new Rectangle(GAP, y, w, BAR), 20);

            // what there is to say, or what the version comes with
            chips.clear();
            said = line == null ? List.of() : wrap(line, SAY, Math.min(w, 600) - 48);
            has = chosen == null ? List.of() : has();
            y = floor() + 14 + PLAY_H + 14;
            if (code != null) talk = new Rectangle();
            else if (line != null) {
                int wide = 0, n = Math.min(3, said.size());
                for (String s : said) wide = Math.max(wide, Look.wide(this, Look.BODY, SAY, s));
                boolean works = share >= 0;
                wide = works ? 420 : wide + 48;
                talk = new Rectangle(mid - wide / 2, y, wide, works ? 58 : n * 20 + 20);
                pane(talk, works ? 18 : Math.min(18, talk.height / 2));
            } else {
                talk = new Rectangle();
                int all = -8, x;
                for (Has h : has) all += chip(h) + 8;
                x = mid - all / 2;
                for (Has h : has) {
                    Rectangle r = new Rectangle(x, y, chip(h), 32);
                    chips.add(r);
                    pane(r, 16);
                    x += r.width + 8;
                }
            }

            // news, or the code for Microsoft's page
            fresh = new ArrayList<>();
            freshAt.clear();
            int down = 53;
            for (String n : news) {
                for (String s : wrap(n, 13f, NEWS_W - 36)) {
                    fresh.add(s);
                    freshAt.add(down);
                    down += 18;
                }
                down += 6;
            }
            notes = new Rectangle(GAP + w - NEWS_W, account.isVisible() ? 50 : 2, NEWS_W, down - 7);
            if (code != null || news.isEmpty() || share >= 0 || notes.y + notes.height > floor() + 60 || notes.x < mid + 66) notes = new Rectangle();
            else pane(notes, 18);
            card = code == null ? new Rectangle() : new Rectangle(mid - CARD_W / 2, CARD_Y, CARD_W, CARD_H);
            if (code != null) pane(card, 20);
            int x = card.x + IN;
            for (Look.Btn b : List.of(copy, page, stop)) {
                Dimension d = b.getPreferredSize();
                b.setBounds(x, card.y + CARD_H - d.height - IN, d.width, d.height);
                x += d.width + 8;
            }

            Rectangle l = SwingUtilities.convertRectangle(side.getParent(), side.getBounds(), all);
            glass.add(new Look.Air.Glass(l, 20));
            Point at = SwingUtilities.convertPoint(this, mid, floor(), all);
            all.place(at.x, at.y, at.x - 170, code == null ? floor() - 20 * logo() - 6 : 0);
            all.glass(glass);
            repaint();
        }

        private void pane(Rectangle r, int round) { glass.add(new Look.Air.Glass(SwingUtilities.convertRectangle(this, r, all), round)); }

        private List<Has> has() {
            List<Has> out = new ArrayList<>();
            boolean fast = boost.isSelected();
            if (chosen.menu) out.add(new Has(Look.Icon.SLIDERS, "OXYGEN menus", true));
            if (chosen.boost && fast) out.add(new Has(Look.Icon.BOLT, "FPS boost", true));
            if (chosen.shaders && fast) out.add(new Has(Look.Icon.SUN, "Shaders", true));
            if (!chosen.menu) out.add(0, new Has(Look.Icon.CUBE, chosen.fabric ? "No OXYGEN menus yet" : "Plain Minecraft", false));
            return out;
        }

        private int chip(Has h) { return Look.wide(this, Look.MEDIUM, 13f, h.name) + 50; }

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
            p.picture(Look.WORDMARK, GAP - 4 * logo(), -3.5 * logo(), logo());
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
                } else for (int i = 0; i < Math.min(3, said.size()); i++) p.text(said.get(i), Look.BODY, SAY, mid, talk.y + 25 + i * 20, bad ? Look.WARN : Look.white(236), 0.5);
            }
            for (int i = 0; i < chips.size(); i++) {
                Rectangle r = chips.get(i);
                Has h = has.get(i);
                p.icon(h.icon, r.x + 21, r.y + 16, 15, h.here ? Look.TEXT : Look.white(150));
                p.text(h.name, Look.MEDIUM, 13f, r.x + 35, r.y + 20.6, h.here ? Look.TEXT : Look.white(170), 0);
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
                    if (v != null) {
                        show = v.kind == Catalog.Kind.SNAPSHOT ? Show.SNAPSHOTS : v.kind == Catalog.Kind.OLD ? Show.OLD : Show.RELEASES;
                        choose(v);
                    }
                    refill();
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

    // ------------------------------------------------------------------ small parts

    /** The search: a long round box that lights up while you type, with a cross to empty it. */
    private static final class Search extends JTextField {
        private boolean over;

        Search() {
            setOpaque(false);
            setFont(Look.BODY.deriveFont(14.5f));
            setForeground(Look.TEXT);
            setCaretColor(Look.TEXT);
            setSelectionColor(Look.white(90));
            setSelectedTextColor(Look.TEXT);
            setBorder(BorderFactory.createEmptyBorder(1, 44, 0, 40));
            getAccessibleContext().setAccessibleName("Search versions");
            addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent e) { repaint(); }

                @Override
                public void focusLost(FocusEvent e) { repaint(); }
            });
            MouseAdapter m = new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    boolean now = !getText().isEmpty() && e.getX() > getWidth() - 40;
                    setCursor(Cursor.getPredefinedCursor(now ? Cursor.HAND_CURSOR : Cursor.TEXT_CURSOR));
                    if (now != over) {
                        over = now;
                        repaint();
                    }
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    if (getText().isEmpty() || e.getX() <= getWidth() - 40) return;
                    setText("");
                    over = false;
                    setCursor(Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR));
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    over = false;
                    repaint();
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
            registerKeyboardAction(e -> setText(""), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), WHEN_FOCUSED);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            int w = getWidth(), h = getHeight();
            boolean typing = isFocusOwner();
            p.round(0, 0, w, h, h / 2.0, Look.white(typing ? 30 : 22));
            if (typing) p.lit(0, 0, w, h, h / 2.0, 0.10f, 1f);
            p.icon(Look.Icon.SEARCH, 23, h / 2.0, 18, Look.white(typing ? 255 : 170));
            if (getText().isEmpty()) p.text("Search versions", Look.BODY, 14.5f, 44, h / 2.0 + 5, Look.white(typing ? 110 : 160), 0);
            else p.icon(Look.Icon.CROSS, w - 22, h / 2.0, 14, Look.white(over ? 255 : 150));
            p.done();
            super.paintComponent(g0);
        }
    }

    /** Which kind of versions: all of them in one row, and the chosen one lights up. */
    private final class Tabs extends JPanel {
        private static final float SIZE = 12.5f;
        private final Map<Show, JToggleButton> all = new EnumMap<>(Show.class);
        private Show on = Show.RELEASES;
        private double x = -1, w;
        private final javax.swing.Timer slide = new javax.swing.Timer(15, null);

        Tabs() {
            super(null);
            setOpaque(false);
            for (Show s : Show.values()) {
                JToggleButton b = new JToggleButton(s.label) {
                    @Override
                    protected void paintComponent(Graphics g0) {
                        Look.Pen p = new Look.Pen(g0);
                        boolean lit = on == s;
                        p.text(getText(), Look.MEDIUM, SIZE, getWidth() / 2.0, getHeight() / 2.0 + 4.5, lit ? Look.TEXT : Look.white(getModel().isRollover() ? 235 : 165), 0.5);
                        if (isFocusOwner()) p.ring(2, 2, getWidth() - 4, getHeight() - 4, 15, 1, Look.white(200));
                        p.done();
                    }
                };
                b.setContentAreaFilled(false);
                b.setBorderPainted(false);
                b.setFocusPainted(false);
                b.setOpaque(false);
                b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                b.addActionListener(e -> {
                    search.setText("");
                    pick(s);
                });
                all.put(s, b);
                add(b);
            }
            slide.addActionListener(e -> {
                JToggleButton b = all.get(on);
                if (b == null || Math.abs(b.getX() - x) + Math.abs(b.getWidth() - w) < 0.6) {
                    if (b != null) settle(b);
                    slide.stop();
                } else {
                    x += (b.getX() - x) * 0.32;
                    w += (b.getWidth() - w) * 0.32;
                }
                repaint();
            });
        }

        private void settle(JToggleButton b) {
            x = b.getX();
            w = b.getWidth();
        }

        /** Lights up one of them, or none while the search looks through all versions. */
        void set(Show s) {
            on = s;
            all.forEach((k, b) -> b.setSelected(k == s));
            if (s != null && !slide.isRunning()) slide.start();
            repaint();
        }

        @Override
        public void doLayout() {
            int need = 0, room = getWidth(), at = 0, i = 0;
            Map<Show, Integer> wide = new EnumMap<>(Show.class);
            for (Show s : Show.values()) {
                wide.put(s, Look.wide(this, Look.MEDIUM, SIZE, s.label));
                need += wide.get(s);
            }
            for (Show s : Show.values()) { // what is left over goes to all of them alike
                int to = at + wide.get(s) + (room - need) * (i + 1) / 4 - (room - need) * i / 4;
                all.get(s).setBounds(at, 0, (++i == 4 ? room : to) - at, getHeight());
                at = to;
            }
            if (on != null) settle(all.get(on));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            p.round(0, 0, getWidth(), getHeight(), getHeight() / 2.0, Look.night(90));
            if (on != null && x >= 0) p.lit(x + 2, 2, w - 4, getHeight() - 4, getHeight() / 2.0 - 2, 0.45f, 1f);
            p.done();
        }
    }

    private static final class Row extends JComponent implements ListCellRenderer<Catalog.Version> {
        static int hot = -1;
        private static final java.time.format.DateTimeFormatter DAY = java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);
        private Catalog.Version v;
        private boolean on, over;

        @Override
        public Component getListCellRendererComponent(JList<? extends Catalog.Version> l, Catalog.Version value, int i, boolean sel, boolean focus) {
            v = value;
            on = sel;
            over = i == hot;
            getAccessibleContext();
            return this;
        }

        private static String day(String d) {
            try {
                return java.time.LocalDate.parse(d).format(DAY);
            } catch (java.time.DateTimeException e) {
                return d;
            }
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            int w = getWidth(), h = getHeight();
            if (on) p.lit(6, 1, w - 6, h - 3, 13, 0.34f, 1f);
            else if (over) p.round(6, 1, w - 6, h - 3, 13, Look.white(16));
            double y = h / 2.0 - 1;
            p.text(p.trim(v.id, Look.MEDIUM, 15f, w - 110), Look.MEDIUM, 15f, 20, y - 1, Look.TEXT, 0);
            p.text(day(v.date), Look.BODY, 12f, 20, y + 15, Look.white(on ? 205 : 150), 0);
            if (v.menu) {
                double tw = p.wide(Look.BOLD, 10.5f, "OXYGEN") + 18;
                p.round(w - 12 - tw, y - 10, tw, 20, 10, p.sunrise(w - 12 - tw, tw, 1f));
                p.text("OXYGEN", Look.BOLD, 10.5f, w - 12 - tw / 2, y + 3.8, Look.INK, 0.5);
            } else if (v.boost) {
                double tw = p.text("FPS", Look.MEDIUM, 12f, w - 14, y + 4.3, Look.white(165), 1);
                p.icon(Look.Icon.BOLT, w - 14 - tw - 9, y, 12, Look.white(165));
            }
            p.done();
        }
    }

    private static final class Bar extends javax.swing.plaf.basic.BasicScrollBarUI {
        private static JButton none() {
            JButton b = new JButton();
            b.setPreferredSize(new Dimension(0, 0));
            return b;
        }

        @Override
        protected JButton createDecreaseButton(int o) { return none(); }

        @Override
        protected JButton createIncreaseButton(int o) { return none(); }

        @Override
        protected Dimension getMinimumThumbSize() { return new Dimension(6, 40); }

        @Override
        protected void paintTrack(Graphics g, JComponent c, Rectangle r) { }

        @Override
        protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
            Look.Pen p = new Look.Pen(g);
            p.round(r.x + 4, r.y, 5, r.height, 2.5, Look.white(isDragging || isThumbRollover() ? 150 : 70));
            p.done();
        }
    }
}
