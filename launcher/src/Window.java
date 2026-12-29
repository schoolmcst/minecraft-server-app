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
            Graphics2D g = Look.smooth(g0);
            g.setColor(Look.white(isFocusOwner() ? 48 : 30));
            g.fill(Look.round(0.5, 0.5, getWidth() - 1, getHeight() - 1, getHeight() / 2.0));
            if (getText().isEmpty()) {
                g.setFont(getFont());
                g.setColor(Look.white(160));
                g.drawString("Search versions", getInsets().left, Look.middle(this, g.getFontMetrics()));
            }
            g.dispose();
            super.paintComponent(g0);
        }
    };
    private final Map<Show, JToggleButton> chips = new EnumMap<>(Show.class);
    private final Look.Btn play = new Look.Btn("Play", true, this::play);
    private final Look.Btn folder = new Look.Btn("Mods folder", false, this::openFolder);
    private final Look.Btn account = new Look.Btn("Sign in", false, this::account);
    private final Look.Btn copy = new Look.Btn("Copy the code", false, () -> copy(true)), page = new Look.Btn("Open the page", false, () -> browse()), stop = new Look.Btn("Cancel", false, () -> stopped = true);
    private final Look.Switch boost;
    private final JLabel memory = new JLabel() {
        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Look.smooth(g0);
            g.setFont(getFont());
            g.setColor(getForeground());
            g.drawString(getText(), 0, Look.middle(this, g.getFontMetrics()));
            g.dispose();
        }
    };
    private final Hero hero = new Hero();
    private String line = "Loading the version list…", title = "";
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
        setMinimumSize(new Dimension(960, 560));
        setSize(1000, 640);
        setLocationRelativeTo(null);
        Look.Air all = new Look.Air();
        all.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        all.add(left(), BorderLayout.WEST);
        all.add(right(), BorderLayout.CENTER);
        setContentPane(all);
        play.setEnabled(false);
        getRootPane().setDefaultButton(play);
        memoryText();
    }

    // ------------------------------------------------------------------ left: the versions

    private JComponent left() {
        JPanel p = new JPanel(new BorderLayout(0, 8)) {
            @Override
            protected void paintComponent(Graphics g) { Look.pane(g, this, 18); }
        };
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(16, 14, 12, 10));
        p.setPreferredSize(new Dimension(256, 100));
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        search.setOpaque(false);
        search.setFont(Look.body(14f));
        search.setForeground(Look.TEXT);
        search.setCaretColor(Look.TEXT);
        search.setSelectionColor(Look.white(90));
        search.setSelectedTextColor(Look.TEXT);
        search.setBorder(BorderFactory.createEmptyBorder(8, 15, 8, 15));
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
        list.setFixedCellHeight(44);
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
        title = "Minecraft " + v.id;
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
        boost.setForeground(v.boost ? Look.TEXT : Look.MUTED);
        folder.setEnabled(v.fabric);
        hero.repaint();
    }

    // ------------------------------------------------------------------ right: the chosen one

    private JComponent right() {
        JPanel south = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0)) {
            @Override
            protected void paintComponent(Graphics g) { Look.pane(g, this, getHeight() / 2); }
        };
        south.setOpaque(false);
        south.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        south.add(boost);
        memory.setFont(Look.body(14f));
        memory.setForeground(Look.TEXT);
        south.add(new Look.Btn("−", false, () -> memory(-1)));
        south.add(memory);
        south.add(new Look.Btn("+", false, () -> memory(1)));
        south.add(folder);
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(0, 22, 0, 0));
        hero.setLayout(null);
        hero.setOpaque(false);
        hero.add(play);
        for (JComponent c : List.of(copy, page, stop, account)) {
            c.setVisible(false);
            hero.add(c);
        }
        p.add(hero, BorderLayout.CENTER);
        p.add(south, BorderLayout.SOUTH);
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

    private void memoryText() { memory.setText(gb() == 0 ? "Memory: automatic" : "Memory: " + gb() + " GB"); }

    private final class Hero extends JPanel {
        private static final int TOP = 108, WIDE = 424, IN = 26;

        @Override
        public void doLayout() {
            play.setBounds(IN - 2, TOP + 100, 176, 50);
            Dimension a = account.getPreferredSize();
            account.setBounds(getWidth() - a.width, 6, a.width, 34);
            int x = IN - 2;
            for (Look.Btn b : List.of(copy, page, stop)) {
                Dimension d = b.getPreferredSize();
                b.setBounds(x, TOP + 192, d.width, 34);
                x += d.width + 8;
            }
        }

        /** Instead of the version: the code for Microsoft's page. */
        private void signIn(Graphics g0, Graphics2D g) {
            Look.pane(g0, this, 0, TOP, WIDE, 286, 18);
            g.setColor(Look.TEXT);
            g.setFont(Look.heavy(25f));
            g.drawString("Sign in with Microsoft", IN, TOP + 44);
            g.setFont(Look.body(14.5f));
            g.setColor(Look.white(232));
            int y = TOP + 74;
            for (String s : wrap(g, "Microsoft's page just opened in your browser. If it asks for a code, use this one:", WIDE - 2 * IN)) {
                g.drawString(s, IN, y);
                y += 21;
            }
            g.setColor(Look.white(36));
            g.fill(Look.round(IN - 2, TOP + 114, WIDE - 2 * IN + 4, 62, 14));
            g.setColor(Look.TEXT);
            g.setFont(Look.heavy(34f).deriveFont(Map.of(java.awt.font.TextAttribute.TRACKING, 0.12)));
            FontMetrics m = g.getFontMetrics();
            g.drawString(code.code(), IN + (WIDE - 2 * IN - m.stringWidth(code.code())) / 2f + 2, TOP + 157);
            g.setFont(Look.body(13.5f));
            g.setColor(Look.MUTED);
            g.drawString("OXYGEN never sees your password.", IN, TOP + 258);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Look.smooth(g0);
            int room = WIDE - 2 * IN, w = Math.min(400, getWidth() - 20);
            g.drawImage(Look.WORDMARK, -6, 4, w, Math.round(w * Look.WORDMARK.getHeight() / (float) Look.WORDMARK.getWidth()), null);
            if (code != null) {
                signIn(g0, g);
                g.dispose();
                return;
            }

            // what is said on the card decides how high it is
            g.setFont(Look.body(14.5f));
            List<String> now = wrap(g, line, room), all = new ArrayList<>();
            g.setFont(Look.body(13.5f));
            for (String n : news) all.addAll(wrap(g, n, room));
            int y = TOP + 182, end = y + (now.size() - 1) * 21 + (share >= 0 ? 18 : 0) + 26, more = 38 + all.size() * 20;
            boolean tell = !all.isEmpty() && share < 0 && end + more < getHeight() - 14;
            Look.pane(g0, this, 0, TOP, WIDE, (tell ? end + more : end) - TOP, 18);

            g.setColor(Look.TEXT);
            g.setFont(Look.heavy(25f));
            g.drawString(title, IN, TOP + 44);
            if (chosen != null) {
                int cx = IN;
                cx = check(g, cx, TOP + 62, "OXYGEN menu", chosen.menu);
                cx = check(g, cx, TOP + 62, "FPS boost", chosen.boost && boost.isSelected());
                check(g, cx, TOP + 62, "Shaders", chosen.shaders && boost.isSelected());
            }
            g.setFont(Look.body(14.5f));
            g.setColor(bad ? Look.WARN : Look.white(232));
            for (String s : now) {
                g.drawString(s, IN, y);
                y += 21;
            }
            if (share >= 0) {
                g.setColor(Look.white(54));
                g.fill(Look.round(IN, y - 5, room, 5, 2.5));
                g.setColor(Look.CORAL);
                g.fill(Look.round(IN, y - 5, Math.max(5, room * share), 5, 2.5));
            }
            if (tell) {
                g.setFont(Look.heavy(14.5f));
                g.setColor(Look.TEXT);
                g.drawString("New in this update", IN, end + 14);
                g.setFont(Look.body(13.5f));
                g.setColor(Look.MUTED);
                for (int i = 0; i < all.size(); i++) g.drawString(all.get(i), IN, end + 36 + i * 20);
            }
            g.dispose();
        }

        /** Something this version comes with, or a pale circle when it doesn't. */
        private int check(Graphics2D g, int x, int y, String name, boolean on) {
            if (on) {
                g.setColor(Look.white(235));
                g.fill(new java.awt.geom.Ellipse2D.Double(x, y, 17, 17));
                g.setColor(Look.INK);
                g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                java.awt.geom.Path2D p = new java.awt.geom.Path2D.Double();
                p.moveTo(x + 5, y + 8.8);
                p.lineTo(x + 7.6, y + 11.4);
                p.lineTo(x + 12.2, y + 6.2);
                g.draw(p);
            } else {
                g.setColor(Look.white(90));
                g.setStroke(new BasicStroke(1.4f));
                g.draw(new java.awt.geom.Ellipse2D.Double(x + 0.8, y + 0.8, 15.4, 15.4));
            }
            g.setFont(Look.body(14f));
            g.setColor(on ? Look.TEXT : Look.white(135));
            g.drawString(name, x + 24, y + 13.6f);
            return x + 24 + g.getFontMetrics().stringWidth(name) + 20;
        }

        private static List<String> wrap(Graphics2D g, String s, int w) {
            List<String> out = new ArrayList<>();
            StringBuilder b = new StringBuilder();
            for (String word : s.split(" ")) {
                if (b.length() > 0 && g.getFontMetrics().stringWidth(b + " " + word) > w) {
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
        copy.setText("Copy the code");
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
            Object[] ways = {"Sign out", "Stay signed in"};
            int a = JOptionPane.showOptionDialog(this, "You're signed in as " + SignIn.last().name() + ".", "OXYGEN", JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, ways, ways[1]);
            if (a != 0) return;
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
            Object[] ways = {"Close it for me", "Cancel"};
            int a = JOptionPane.showOptionDialog(this, "The Minecraft Launcher is open. It only notices OXYGEN when it starts, so it has to close first.\nA game that is already running keeps running.",
                    "OXYGEN", JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, ways, ways[0]);
            if (a != 0) return;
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
                Graphics2D g = Look.smooth(small.getGraphics());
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
            setFont(Look.body(12.5f));
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(e -> act.run());
        }

        @Override
        public Dimension getPreferredSize() { return new Dimension(getFontMetrics(getFont()).stringWidth(getText()) + 22, 26); }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Look.smooth(g0);
            g.setColor(isSelected() ? Look.white(235) : getModel().isRollover() ? Look.white(40) : Look.white(0));
            g.fill(Look.round(0.5, 0.5, getWidth() - 1, getHeight() - 1, 12.5));
            if (isFocusOwner()) {
                g.setColor(Look.white(200));
                g.draw(Look.round(0.5, 0.5, getWidth() - 1, getHeight() - 1, 12.5));
            }
            g.setFont(getFont());
            g.setColor(isSelected() ? Look.INK : Look.white(205));
            FontMetrics m = g.getFontMetrics();
            g.drawString(getText(), (getWidth() - m.stringWidth(getText())) / 2f, Look.middle(this, m));
            g.dispose();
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
            Graphics2D g = Look.smooth(g0);
            if (on) {
                g.setColor(Look.white(46));
                g.fill(Look.round(0, 1, getWidth() - 7, getHeight() - 3, 12));
            }
            g.setFont(Look.heavy(14.5f));
            g.setColor(Look.TEXT);
            String id = v.id;
            while (id.length() > 3 && g.getFontMetrics().stringWidth(id) > getWidth() - 92) id = id.substring(0, id.length() - 2) + "…";
            g.drawString(id, 13, 19);
            g.setFont(Look.body(12f));
            g.setColor(Look.white(165));
            g.drawString(v.date, 13, 35);
            String tag = v.menu ? "OXYGEN" : v.boost ? "FPS" : "";
            g.setFont(v.menu ? Look.heavy(10.5f) : Look.body(12f));
            int tw = g.getFontMetrics().stringWidth(tag), x = getWidth() - 21 - tw;
            if (v.menu) {
                g.setColor(Look.white(235));
                g.fill(Look.round(x - 9, 12.5, tw + 18, 18, 9));
                g.setColor(Look.INK);
                g.drawString(tag, x, 25.3f);
            } else {
                g.setColor(Look.white(165));
                g.drawString(tag, x, 26);
            }
            g.dispose();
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
        protected void paintTrack(Graphics g, JComponent c, Rectangle r) { }

        @Override
        protected void paintThumb(Graphics g0, JComponent c, Rectangle r) {
            Graphics2D g = Look.smooth(g0);
            g.setColor(Look.white(isDragging || isThumbRollover() ? 165 : 105));
            g.fill(Look.round(r.x + r.width - 4, r.y + 1, 4, r.height - 2, 2));
            g.dispose();
        }
    }
}
