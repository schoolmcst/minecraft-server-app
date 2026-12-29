// The launcher's one window: every Minecraft version on the left, the chosen one on the right with a Play button.

import java.awt.*;
import java.awt.event.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.event.*;

final class Window extends JFrame {
    private enum Show { OXYGEN("With OXYGEN"), RELEASES("Releases"), SNAPSHOTS("Snapshots"), OLD("Oldest");

        final String label;

        Show(String l) { label = l; }
    }

    private Catalog catalog;
    private Catalog.Version chosen;
    private Show show = Show.RELEASES;
    private final DefaultListModel<Catalog.Version> model = new DefaultListModel<>();
    private final JList<Catalog.Version> list = new JList<>(model);
    private final JTextField search = new JTextField() {
        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            p.slab(0, 0, getWidth(), getHeight(), Look.night(150));
            if (isFocusOwner()) p.lit(0, 0, getWidth(), getHeight(), 0.12f, 1f);
            else p.frame(0, 0, getWidth(), getHeight(), Look.white(64));
            p.sign(Look.Sign.SEARCH, 19, getHeight() / 2.0, 12, Look.white(180));
            if (getText().isEmpty()) p.text("Search versions", Look.BODY, 14f, getInsets().left, getHeight() / 2.0 + 5, Look.white(160), 0);
            p.done();
            super.paintComponent(g0);
        }
    };
    private final Map<Show, JToggleButton> chips = new EnumMap<>(Show.class);
    private final Look.Btn play = new Look.Btn("Play", Look.Sign.PLAY, true, this::play);
    private final Look.Btn folder = new Look.Btn("My mods", Look.Sign.FOLDER, false, this::openFolder);
    private final Look.Btn account = new Look.Btn("Sign in", null, false, this::account);
    private final Look.Btn copy = new Look.Btn("Copy code", null, false, () -> copy(true)), page = new Look.Btn("Open page", null, false, () -> browse()), stop = new Look.Btn("Cancel", null, false, () -> stopped = true);
    private final Look.Btn less = new Look.Btn("", Look.Sign.MINUS, false, () -> memory(-1)), more = new Look.Btn("", Look.Sign.PLUS, false, () -> memory(1));
    private final Look.Switch boost;
    private String memory = "";
    private final Hero hero = new Hero();
    private final Look.Air all;
    private String line = "Loading the version list…";
    private double share = -1;
    private boolean busy, bad;
    private SignIn.Code code; // while the player signs in on Microsoft's page
    private volatile boolean stopped;
    private boolean unlisted; // Mojang doesn't know OXYGEN yet; asked once each time OXYGEN opens

    Window() {
        super("OXYGEN");
        boost = new Look.Switch("FPS boost and shaders", !"no".equals(Kit.get("boost", "yes")), on -> {
            Kit.set("boost", on ? "yes" : "no");
            hero.repaint();
        });
        setIconImage(Look.ICON);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        Rectangle free = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds(); // small laptops with large letters
        setMinimumSize(new Dimension(Math.min(960, free.width), Math.min(610, free.height)));
        setSize(Math.min(1020, free.width), Math.min(660, free.height));
        setLocationRelativeTo(null);
        all = new Look.Air();
        all.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        all.add(left(), BorderLayout.WEST);
        all.add(right(), BorderLayout.CENTER);
        setContentPane(all);
        play.setEnabled(false);
        less.getAccessibleContext().setAccessibleName("Less memory");
        more.getAccessibleContext().setAccessibleName("More memory");
        folder.setToolTipText("Open the folder for mods of your own");
        folder.getAccessibleContext().setAccessibleName("My mods");
        getRootPane().setDefaultButton(play);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) { list.requestFocusInWindow(); }
        });
        memoryText();
    }

    // ------------------------------------------------------------------ left: the versions

    private JComponent left() {
        JPanel p = new JPanel(new BorderLayout(0, 8)) {
            @Override
            protected void paintComponent(Graphics g) {
                Look.Pen p = new Look.Pen(g);
                p.pane(0, 0, getWidth(), getHeight());
                p.done();
            }
        };
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(14, 14, 12, 10));
        p.setPreferredSize(new Dimension(256, 100));
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        search.setOpaque(false);
        search.setFont(Look.BODY.deriveFont(14f));
        search.setForeground(Look.TEXT);
        search.setCaretColor(Look.TEXT);
        search.setSelectionColor(Look.white(90));
        search.setSelectedTextColor(Look.TEXT);
        search.setBorder(BorderFactory.createEmptyBorder(8, 34, 8, 12));
        search.setAlignmentX(0);
        search.setMaximumSize(new Dimension(1000, 38));
        search.getAccessibleContext().setAccessibleName("Search versions");
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { refill(); }
            public void removeUpdate(DocumentEvent e) { refill(); }
            public void changedUpdate(DocumentEvent e) { refill(); }
        });
        top.add(search);
        top.add(Box.createVerticalStrut(8));
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 3));
        row.setOpaque(false);
        row.setAlignmentX(0);
        row.setBorder(BorderFactory.createEmptyBorder(0, -3, 0, 0));
        for (Show s : Show.values()) {
            JToggleButton b = new Chip(s.label, s == show, () -> pick(s));
            chips.put(s, b);
            row.add(b);
        }
        row.setPreferredSize(new Dimension(228, 60));
        row.setMaximumSize(new Dimension(1000, 60));
        top.add(row);
        p.add(top, BorderLayout.NORTH);

        list.setOpaque(false);
        list.setFixedCellHeight(47);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new Row());
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && list.getSelectedValue() != null) choose(list.getSelectedValue());
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2 && play.isEnabled()) play(); }
        });
        JScrollPane s = new JScrollPane(list, ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        s.setBorder(null);
        s.setOpaque(false);
        s.getViewport().setOpaque(false);
        s.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        s.getVerticalScrollBar().setUnitIncrement(18);
        s.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        s.getVerticalScrollBar().setUI(new Bar());
        s.getVerticalScrollBar().setOpaque(false);
        s.getVerticalScrollBar().setBorder(null);
        p.add(s, BorderLayout.CENTER);
        return p;
    }

    private void pick(Show s) {
        show = s;
        chips.forEach((k, b) -> b.setSelected(k == s));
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
            line = !catalog.reached && v.fabric ? "OXYGEN's own files can't be reached right now, so its menus are missing. Try again in a few minutes."
                    : v.menu ? "The full OXYGEN: menus, cosmetics, servers and modded worlds."
                    : v.fabric ? "OXYGEN's menus aren't on this version yet. " + (v.boost ? "The FPS boost works." : "It starts with Fabric.")
                    : "Plain Minecraft. OXYGEN's menus aren't on this version yet.";
            play.setEnabled(true);
        }
        boost.setEnabled(v.boost);
        boost.setForeground(v.boost ? Look.TEXT : Look.white(130));
        folder.setEnabled(v.fabric);
        hero.repaint();
    }

    // ------------------------------------------------------------------ right: the chosen one

    private JComponent right() {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(0, 22, 0, 0));
        hero.setLayout(null);
        hero.setOpaque(false);
        for (JComponent c : List.of(play, boost, less, more, folder)) hero.add(c);
        for (JComponent c : List.of(copy, page, stop, account)) {
            c.setVisible(false);
            hero.add(c);
        }
        p.add(hero, BorderLayout.CENTER);
        return p;
    }

    private static int gb() { return Integer.parseInt(Kit.get("memory", "0")); }

    private void memory(int d) {
        int most = 16, now = gb();
        try {
            most = (int) Math.max(3, ((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getTotalMemorySize() / (1L << 30) * 3 / 4);
        } catch (Throwable ignored) { }
        int next = d > 0 ? (now == 0 ? 3 : Math.min(most, now + 1)) : now <= 3 ? 0 : now - 1;
        Kit.set("memory", String.valueOf(next));
        memoryText();
    }

    private void memoryText() {
        memory = gb() == 0 ? "Memory: automatic" : "Memory: " + gb() + " GB";
        hero.repaint();
    }

    /** The explorer on the bank, Play below, and a slab with what is going on and the settings at the bottom. */
    private final class Hero extends JPanel {
        private static final int IN = 20, SLAB = 168, PLAY_W = 300, PLAY_H = 64, CARD_W = 484, CARD_H = 252, CARD_Y = 100, NEWS_W = 246, MEMORY_W = 146;
        private static final float SAY = 14.5f;
        private int memoryX;

        private int slab() { return getHeight() - SLAB; }

        private int floor() { return slab() - PLAY_H - 28; }

        /** The size of the name: smaller on low screens, so that there is room for somebody under it. */
        private int logo() { return floor() >= 290 ? 4 : floor() >= 195 ? 3 : 2; }

        private int put(JComponent c, int x, int y) {
            Dimension d = c.getPreferredSize();
            c.setBounds(x, y, d.width, 36);
            return x + d.width;
        }

        @Override
        public void doLayout() {
            int mid = getWidth() / 2, y = getHeight() - 16 - 36;
            play.setBounds(mid - PLAY_W / 2, floor() + 14, PLAY_W, PLAY_H);
            put(account, getWidth() - account.getPreferredSize().width, 4);
            int x = put(boost, IN - 2, y) + 12;
            memoryX = put(less, x, y);
            put(more, memoryX + MEMORY_W, y);
            folder.setText(getWidth() < 652 ? "" : "My mods");
            put(folder, getWidth() - IN - folder.getPreferredSize().width, y);
            x = mid - CARD_W / 2 + IN;
            for (Look.Btn b : List.of(copy, page, stop)) x = put(b, x, CARD_Y + CARD_H - 36 - IN) + 8;
            Look.Air air = (Look.Air) SwingUtilities.getAncestorOfClass(Look.Air.class, this);
            if (air == null) return;
            Point at = SwingUtilities.convertPoint(this, mid, floor(), air);
            air.place(at.x, at.y, at.x - 170, code == null ? floor() - 20 * logo() - 6 : 0);
        }

        /** Instead of the explorer and Play: the code for Microsoft's page. */
        private void signIn(Look.Pen p) {
            int x = getWidth() / 2 - CARD_W / 2;
            p.pane(x, CARD_Y, CARD_W, CARD_H);
            p.text("Sign in with Microsoft", Look.CHUNKY, 20, x + IN, CARD_Y + 38, Look.TEXT, 0);
            int y = CARD_Y + 64;
            for (String s : wrap("Microsoft's page just opened in your browser. If it asks for a code, use this one:", SAY, CARD_W - 2 * IN)) {
                p.text(s, Look.BODY, SAY, x + IN, y, Look.white(232), 0);
                y += 20;
            }
            p.slab(x + IN, CARD_Y + 98, CARD_W - 2 * IN, 56, Look.night(170));
            p.lit(x + IN, CARD_Y + 98, CARD_W - 2 * IN, 56, 0.16f, 1f);
            p.text(code.code(), Look.CHUNKY, 40, x + CARD_W / 2.0, CARD_Y + 142, Look.TEXT, 0.5);
            p.text("OXYGEN never sees your password.", Look.BODY, 13f, x + IN, CARD_Y + 178, Look.MUTED, 0);
        }

        /** What changed, next to the explorer, once after an update. */
        private void news(Look.Pen p) {
            List<String> all = new ArrayList<>();
            for (String n : news) all.addAll(wrap(n, 13f, NEWS_W - 32));
            int x = getWidth() - NEWS_W, y = 54, h = 46 + all.size() * 18;
            if (y + h > slab() - 10 || x < getWidth() / 2 + 66) return;
            p.pane(x, y, NEWS_W, h);
            p.text("New", Look.CHUNKY, 20, x + 16, y + 32, Look.TEXT, 0);
            for (int i = 0; i < all.size(); i++) p.text(all.get(i), Look.BODY, 13f, x + 16, y + 54 + i * 18, Look.white(220), 0);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            p.picture(Look.WORDMARK, -4 * logo(), -3.5 * logo(), logo());
            if (code != null) signIn(p);
            else if (!news.isEmpty() && share < 0) news(p);

            int y = slab(), room = getWidth() - 2 * IN;
            p.pane(0, y, getWidth(), SLAB);
            if (chosen != null) {
                double x = IN;
                x = check(p, x, y + 16, "OXYGEN menu", chosen.menu);
                x = check(p, x, y + 16, "FPS boost", chosen.boost && boost.isSelected());
                check(p, x, y + 16, "Shaders", chosen.shaders && boost.isSelected());
            }
            List<String> now = wrap(line, SAY, room);
            for (int i = 0; i < Math.min(3, now.size()); i++) p.text(now.get(i), Look.BODY, SAY, IN, y + 60 + i * 20, bad ? Look.WARN : Look.white(236), 0);
            if (share >= 0) {
                p.slab(IN, y + 78, room, 12, Look.night(170));
                p.frame(IN, y + 78, room, 12, Look.white(70));
                if (share > 0.004) p.lit(IN + 2, y + 80, (room - 4) * Math.min(1, share), 8, 1f, 0f);
            }
            p.text(memory, Look.BODY, SAY, memoryX + MEMORY_W / 2.0, getHeight() - 16 - 13, Look.TEXT, 0.5);
            p.done();
        }

        /** Something this version comes with, or an empty box when it doesn't. */
        private double check(Look.Pen p, double x, double y, String name, boolean on) {
            if (on) {
                p.lit(x, y, 20, 20, 1f, 0f);
                p.sign(Look.Sign.CHECK, x + 10, y + 10, 12, Look.TEXT);
            } else p.frame(x, y, 20, 20, Look.white(84));
            return x + 28 + p.text(name, Look.BODY, 14f, x + 28, y + 15, on ? Look.TEXT : Look.white(130), 0) + 22;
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
                        chips.forEach((k, b) -> b.setSelected(k == show));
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
            hero.repaint();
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
        hero.revalidate();
        hero.repaint();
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
            hero.revalidate();
        }
    }

    private void whoText() {
        SignIn.Account a = SignIn.possible() ? SignIn.last() : null;
        account.setText(a == null ? "Sign in" : a.name());
        account.setVisible(SignIn.possible() && !unlisted);
        hero.revalidate();
        hero.repaint();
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

    private static final class Chip extends JToggleButton {
        Chip(String t, boolean on, Runnable act) {
            super(t, on);
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(e -> act.run());
        }

        @Override
        public Dimension getPreferredSize() { return new Dimension(Look.wide(this, Look.BODY, 13f, getText()) + 20, 28); }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            if (isSelected()) p.lit(0, 0, getWidth(), getHeight(), 0.45f, 1f);
            else if (getModel().isRollover()) p.slab(0, 0, getWidth(), getHeight(), Look.white(34));
            if (isFocusOwner()) p.frame(0, 0, getWidth(), getHeight(), Look.white(200));
            p.text(getText(), Look.BODY, 13f, getWidth() / 2.0, getHeight() / 2.0 + 4.7, isSelected() ? Look.TEXT : Look.white(205), 0.5);
            p.done();
        }
    }

    private static final class Row extends JComponent implements ListCellRenderer<Catalog.Version> {
        private Catalog.Version v;
        private boolean on;

        @Override
        public Component getListCellRendererComponent(JList<? extends Catalog.Version> l, Catalog.Version value, int i, boolean sel, boolean focus) {
            v = value;
            on = sel;
            getAccessibleContext();
            return this;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            int w = getWidth() - 7;
            if (on) p.lit(0, 1, w, getHeight() - 3, 0.36f, 1f);
            String id = v.id;
            while (id.length() > 3 && p.wide(Look.PIXEL, 20, id) > w - 84) id = id.substring(0, id.length() - 2) + "…";
            p.text(id, Look.PIXEL, 20, 12, 22, Look.TEXT, 0);
            p.text(v.date, Look.BODY, 12f, 12, 37, Look.white(170), 0);
            if (v.menu) {
                double tw = p.wide(Look.CHUNKY, 10, "OXYGEN");
                p.lit(w - tw - 24, 13, tw + 14, 18, 1f, 0f);
                p.text("OXYGEN", Look.CHUNKY, 10, w - tw - 17, 26, Look.TEXT, 0);
            } else if (v.boost) p.text("FPS", Look.BODY, 12f, w - 12, 27, Look.white(165), 1);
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
        protected void paintTrack(Graphics g, JComponent c, Rectangle r) { fill(g, r, Look.night(120)); }

        @Override
        protected void paintThumb(Graphics g, JComponent c, Rectangle r) { fill(g, r, Look.white(isDragging || isThumbRollover() ? 210 : 150)); }

        private static void fill(Graphics g, Rectangle r, Color c) {
            Look.Pen p = new Look.Pen(g);
            p.slab(r.x + r.width - 4, r.y, 4, r.height, c);
            p.done();
        }
    }
}
