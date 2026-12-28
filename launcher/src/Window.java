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
            super.paintComponent(g0);
            if (!getText().isEmpty()) return;
            Graphics2D g = Look.smooth(g0);
            g.setFont(getFont());
            g.setColor(new Color(0x7F96A4));
            FontMetrics m = g.getFontMetrics();
            g.drawString("Search versions", getInsets().left, (getHeight() - m.getHeight()) / 2f + m.getAscent());
            g.dispose();
        }
    };
    private final Map<Show, JToggleButton> chips = new EnumMap<>(Show.class);
    private final Look.Btn play = new Look.Btn("Play", true, this::play);
    private final Look.Btn folder = new Look.Btn("Mods folder", false, this::openFolder);
    private final Look.Switch boost;
    private final JLabel memory = new JLabel();
    private final Hero hero = new Hero();
    private String line = "Loading the version list…", title = "";
    private double share = -1;
    private boolean busy, bad;

    Window() {
        super("OXYGEN");
        boost = new Look.Switch("FPS boost and shaders", !"no".equals(Kit.get("boost", "yes")), on -> {
            Kit.set("boost", on ? "yes" : "no");
            hero.repaint();
        });
        setIconImage(Look.ICON);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(820, 540));
        setSize(960, 620);
        setLocationRelativeTo(null);
        JPanel all = new JPanel(new BorderLayout());
        all.add(left(), BorderLayout.WEST);
        all.add(right(), BorderLayout.CENTER);
        setContentPane(all);
        play.setEnabled(false);
        getRootPane().setDefaultButton(play);
        memoryText();
    }

    // ------------------------------------------------------------------ left: the versions

    private JComponent left() {
        JPanel p = new JPanel(new BorderLayout(0, 10));
        p.setBackground(Look.INK);
        p.setBorder(BorderFactory.createEmptyBorder(16, 14, 14, 10));
        p.setPreferredSize(new Dimension(268, 100));
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        search.setFont(Look.body(14.5f));
        search.setForeground(Look.TEXT);
        search.setBackground(Look.WELL);
        search.setCaretColor(Look.CORAL);
        search.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0x2B3F4E)), BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        search.setAlignmentX(0);
        search.setMaximumSize(new Dimension(1000, 38));
        search.getAccessibleContext().setAccessibleName("Search versions");
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { refill(); }
            public void removeUpdate(DocumentEvent e) { refill(); }
            public void changedUpdate(DocumentEvent e) { refill(); }
        });
        JLabel h = new JLabel("Minecraft versions");
        h.setFont(Look.heavy(14f));
        h.setForeground(Look.TEXT);
        h.setAlignmentX(0);
        top.add(h);
        top.add(Box.createVerticalStrut(10));
        top.add(search);
        top.add(Box.createVerticalStrut(8));
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 5));
        row.setOpaque(false);
        row.setAlignmentX(0);
        row.setBorder(BorderFactory.createEmptyBorder(0, -5, 0, 0));
        for (Show s : Show.values()) {
            JToggleButton b = new Chip(s.label, s == show, () -> pick(s));
            chips.put(s, b);
            row.add(b);
        }
        row.setPreferredSize(new Dimension(230, 66));
        row.setMaximumSize(new Dimension(1000, 66));
        top.add(row);
        p.add(top, BorderLayout.NORTH);

        list.setBackground(Look.INK);
        list.setFixedCellHeight(42);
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
        s.getViewport().setBackground(Look.INK);
        s.getVerticalScrollBar().setUnitIncrement(18);
        s.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        s.getVerticalScrollBar().setUI(new Bar());
        s.getVerticalScrollBar().setBackground(Look.INK);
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
        JPanel south = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        south.setBackground(Look.GLASS);
        south.setBorder(BorderFactory.createEmptyBorder(11, 14, 11, 10));
        south.add(boost);
        memory.setFont(Look.body(14f));
        memory.setForeground(Look.TEXT);
        south.add(new Look.Btn("−", false, () -> memory(-1)));
        south.add(memory);
        south.add(new Look.Btn("+", false, () -> memory(1)));
        south.add(folder);
        JPanel p = new JPanel(new BorderLayout());
        hero.setLayout(null);
        hero.add(play);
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

    private final class Hero extends Look.Air {
        @Override
        public void doLayout() {
            Dimension d = play.getPreferredSize();
            play.setBounds(34, Math.min(getHeight() - 92, 292), Math.max(170, d.width), 54);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = Look.smooth(g0);
            g.setColor(Look.CORAL);
            g.fill(Look.plate(34, 30, 70, 70));
            g.setColor(Look.INK);
            g.setFont(Look.heavy(13f));
            g.drawString("8", 42, 48);
            g.setFont(Look.heavy(44f));
            FontMetrics m = g.getFontMetrics();
            g.drawString("O", 69 - m.stringWidth("O") / 2f, 87);
            g.setColor(Look.TEXT);
            g.setFont(Look.heavy(42f));
            g.drawString("OXYGEN", 118, 76);
            g.setFont(Look.body(14f));
            g.drawString("Your Minecraft client  ·  " + Kit.VERSION, 121, 97);

            g.setFont(Look.heavy(29f));
            g.drawString(title, 34, 156);
            if (chosen != null) {
                int x = 34;
                x = badge(g, x, "Mn", "OXYGEN menu", chosen.menu, Look.CORAL);
                x = badge(g, x, "Fp", "FPS boost", chosen.boost && boost.isSelected(), Look.MINT);
                badge(g, x, "Sh", "Shaders", chosen.shaders && boost.isSelected(), Look.SUN);
            }
            int y = play.getY() + play.getHeight() + 14;
            g.setColor(new Color(10, 22, 32, 205));
            g.setFont(Look.body(14f));
            List<String> lines = wrap(g, line, getWidth() - 100);
            int w = 0;
            for (String s : lines) w = Math.max(w, g.getFontMetrics().stringWidth(s));
            int h = lines.size() * 19 + 13 + (share >= 0 ? 12 : 0);
            if (share >= 0) w = Math.max(w, 260);
            y = Math.min(y, getHeight() - h - 8);
            g.fill(Look.plate(34, y, w + 24, h));
            g.setColor(bad ? new Color(0xFFB4AD) : Look.TEXT);
            for (int i = 0; i < lines.size(); i++) g.drawString(lines.get(i), 46, y + 20 + i * 19);
            if (share >= 0) {
                int by = y + h - 13;
                g.setColor(new Color(212, 233, 244, 70));
                g.fillRect(46, by, w, 4);
                g.setColor(Look.CORAL);
                g.fillRect(46, by, (int) (w * share), 4);
            }
            if (!news.isEmpty() && share < 0) {
                g.setFont(Look.body(14f));
                List<String> all = new ArrayList<>();
                for (String n : news) all.addAll(wrap(g, n, getWidth() - 110));
                int top = y + h + 12, tall = all.size() * 19 + 40, wide = 150;
                for (String s : all) wide = Math.max(wide, g.getFontMetrics().stringWidth(s));
                if (top + tall < getHeight() - 6) {
                    g.setColor(new Color(10, 22, 32, 205));
                    g.fill(Look.plate(34, top, wide + 24, tall));
                    g.setFont(Look.heavy(14f));
                    g.setColor(Look.SUN);
                    g.drawString("New in OXYGEN", 46, top + 24);
                    g.setFont(Look.body(14f));
                    g.setColor(Look.TEXT);
                    for (int i = 0; i < all.size(); i++) g.drawString(all.get(i), 46, top + 45 + i * 19);
                }
            }
            g.dispose();
        }

        private int badge(Graphics2D g, int x, String symbol, String name, boolean on, Color c) {
            int w = 112, h = 84, y = 178;
            g.setColor(on ? Look.GLASS : new Color(14, 28, 40, 150));
            g.fill(Look.plate(x, y, w, h));
            g.setColor(on ? c : new Color(0x5B7180));
            g.fillRect(x + 3, y, w - 6, 5);
            g.setFont(Look.heavy(30f));
            g.drawString(symbol, x + 11, y + 48);
            g.setFont(Look.body(13f));
            g.setColor(on ? Look.TEXT : Look.MUTED);
            g.drawString(name, x + 12, y + 70);
            return x + w + 8;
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
        if (!Official.everOpened()) {
            say("Open the Minecraft Launcher once and sign in, then press Play here again.", -1, true);
            Official.open();
            return;
        }
        List<ProcessHandle> open = Official.running();
        if (!open.isEmpty()) {
            Object[] ways = {"Close it for me", "Cancel"};
            int a = JOptionPane.showOptionDialog(this, "The Minecraft Launcher is open. It only notices OXYGEN when it starts, so it has to close first.\nA game that is already running keeps running.",
                    "OXYGEN", JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, ways, ways[0]);
            if (a != 0) return;
        }
        busy = true;
        play.setEnabled(false);
        Catalog.Version v = chosen;
        boolean fast = boost.isSelected();
        new Thread(() -> {
            try {
                if (!open.isEmpty() && !Official.close(open)) throw new java.io.IOException("The Minecraft Launcher didn't close. Close it yourself, then press Play again.");
                String id = Prepare.run(catalog, v, fast, (s, d) -> say(s, d, false));
                java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
                java.awt.image.BufferedImage small = new java.awt.image.BufferedImage(128, 128, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = Look.smooth(small.getGraphics());
                g.drawImage(Look.ICON, 0, 0, 128, 128, null);
                g.dispose();
                javax.imageio.ImageIO.write(small, "png", png);
                Official.addProfile(id, v.id, gb(), png.toByteArray());
                if (!Boolean.getBoolean("oxygen.noopen") && !Official.open()) throw new java.io.IOException("Everything is ready, but the Minecraft Launcher wasn't found. Open it yourself and choose OXYGEN " + v.id + ".");
                say("The Minecraft Launcher is opening. Press Play there. It should say " + (id.startsWith("oxygen") ? "OXYGEN " : "") + v.id + " next to the button; if not, pick it from that list.", -1, false);
            } catch (java.nio.file.FileSystemException e) {
                e.printStackTrace();
                say("Something still has OXYGEN's files open. Close Minecraft, then press Play again.", -1, true);
            } catch (Exception e) {
                e.printStackTrace();
                say(e.getMessage() == null ? e.toString() : e.getMessage(), -1, true);
            }
            SwingUtilities.invokeLater(() -> {
                busy = false;
                play.setEnabled(true);
            });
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
            setFont(Look.heavy(11f));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(e -> act.run());
        }

        @Override
        public Dimension getPreferredSize() { return new Dimension(getFontMetrics(getFont()).stringWidth(getText()) + 20, 25); }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = Look.smooth(g0);
            g.setColor(isSelected() ? Look.TEXT : getModel().isRollover() ? new Color(0x2C4353) : new Color(0x1D303E));
            g.fill(Look.plate(0, 0, getWidth(), getHeight()));
            if (isFocusOwner()) {
                g.setColor(Look.CORAL);
                g.draw(Look.plate(0, 0, getWidth() - 1, getHeight() - 1));
            }
            g.setFont(getFont());
            g.setColor(isSelected() ? Look.INK : Look.MUTED);
            FontMetrics m = g.getFontMetrics();
            g.drawString(getText(), (getWidth() - m.stringWidth(getText())) / 2f, (getHeight() - m.getHeight()) / 2f + m.getAscent());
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
                g.setColor(Look.GLASS_UP);
                g.fill(Look.plate(0, 1, getWidth() - 6, getHeight() - 3));
                g.setColor(Look.CORAL);
                g.fillRect(0, 8, 3, getHeight() - 17);
            }
            g.setFont(Look.heavy(14f));
            g.setColor(Look.TEXT);
            String id = v.id;
            while (id.length() > 3 && g.getFontMetrics().stringWidth(id) > getWidth() - 74) id = id.substring(0, id.length() - 2) + "…";
            g.drawString(id, 12, 18);
            g.setFont(Look.body(12f));
            g.setColor(Look.MUTED);
            g.drawString(v.date, 12, 33);
            int x = getWidth() - 34;
            if (v.menu) {
                g.setColor(Look.CORAL);
                g.fill(Look.plate(x, 9, 22, 22));
                g.setColor(Look.INK);
                g.setFont(Look.heavy(14f));
                g.drawString("O", x + 5.2f, 25.5f);
            } else if (v.boost) {
                g.setFont(Look.body(12f));
                g.setColor(Look.MINT);
                g.drawString("FPS", x, 25);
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
        protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
            g.setColor(new Color(0x12212D));
            g.fillRect(r.x, r.y, r.width, r.height);
        }

        @Override
        protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
            g.setColor(new Color(0x5B7485));
            g.fillRect(r.x + 2, r.y, r.width - 4, r.height);
        }
    }
}
