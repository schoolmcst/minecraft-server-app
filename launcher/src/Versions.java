// Picking a Minecraft version: a page over the whole window that shows all of them as tiles, with a search and four kinds to look through.
// Versions that belong together have a cube in the same color; the ones with OXYGEN's own menus have it in OXYGEN's colors.

import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.*;
import javax.swing.Timer;
import javax.swing.event.*;

final class Versions extends JPanel {
    private enum Show { OXYGEN("OXYGEN"), RELEASES("Releases"), SNAPSHOTS("Snapshots"), OLD("Old");

        final String label;

        Show(String l) { label = l; }
    }

    private static final int PAD = 26, AROUND = 5, TILE_H = 72, HEAD = 128;
    private static final Color[] FAMILIES = {new Color(0xFF7A66), new Color(0x5BB8FF), new Color(0x5FD7A3), new Color(0xFFB84D), new Color(0x9B86FF), new Color(0x45C7C7), new Color(0xF576B4), new Color(0xA6D65C)};
    private static final Pattern FAMILY = Pattern.compile("\\d+\\.\\d+|\\d\\dw|[abc]\\d\\.\\d");
    private static final Map<String, Integer> KNOWN = new HashMap<>();

    private final Look.Air air;
    private final Consumer<Catalog.Version> pick;
    private final Runnable closed;
    private final DefaultListModel<Catalog.Version> model = new DefaultListModel<>();
    private final JList<Catalog.Version> list = new JList<>(model);
    private final JScrollPane scroll = new JScrollPane(list, ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    private final Search search = new Search();
    private final Tabs tabs = new Tabs();
    private final Look.Btn close = new Look.Btn("", Look.Icon.CROSS, false, this::close);
    private Catalog catalog;
    private Catalog.Version chosen;
    private Show show = Show.RELEASES;
    private Rectangle page = new Rectangle();
    private int hot = -1;
    private double rise, target; // how far the page still has to come up, and where the tiles are being scrolled to
    private final Timer up = new Timer(15, null), glide = new Timer(15, null);

    Versions(Look.Air air, Consumer<Catalog.Version> pick, Runnable closed) {
        super(null);
        this.air = air;
        this.pick = pick;
        this.closed = closed;
        setFocusCycleRoot(true); // the Tab key stays on this page
        setFocusTraversalPolicy(new LayoutFocusTraversalPolicy());
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { refill(); }
            public void removeUpdate(DocumentEvent e) { refill(); }
            public void changedUpdate(DocumentEvent e) { refill(); }
        });
        search.addActionListener(e -> { if (!model.isEmpty()) take(search.getText().isBlank() && list.getSelectedValue() != null ? list.getSelectedValue() : model.get(0)); });
        list.setOpaque(false);
        list.setLayoutOrientation(JList.HORIZONTAL_WRAP);
        list.setVisibleRowCount(-1); // as many next to each other as there is room for
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new Tile());
        list.setBorder(BorderFactory.createEmptyBorder(10, 0, 14, 0));
        list.getAccessibleContext().setAccessibleName("Minecraft versions");
        list.registerKeyboardAction(e -> take(list.getSelectedValue()), KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), WHEN_FOCUSED);
        list.registerKeyboardAction(e -> take(list.getSelectedValue()), KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), WHEN_FOCUSED);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) { if (SwingUtilities.isLeftMouseButton(e) && at(e.getPoint()) >= 0) take(model.get(at(e.getPoint()))); }

            @Override
            public void mouseMoved(MouseEvent e) { over(e.getPoint()); }

            @Override
            public void mouseExited(MouseEvent e) { over(null); }
        };
        list.addMouseListener(mouse);
        list.addMouseMotionListener(mouse);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        scroll.setWheelScrollingEnabled(false);
        scroll.addMouseWheelListener(e -> {
            JScrollBar b = scroll.getVerticalScrollBar();
            if (!glide.isRunning()) target = b.getValue();
            target = Math.clamp(target + e.getPreciseWheelRotation() * (TILE_H + 2 * AROUND), 0, Math.max(0, b.getMaximum() - b.getVisibleAmount()));
            glide.start();
        });
        JScrollBar bar = scroll.getVerticalScrollBar();
        bar.setPreferredSize(new Dimension(12, 0));
        bar.setUI(new Bar());
        bar.setOpaque(false);
        bar.setBorder(null);
        glide.addActionListener(e -> {
            double left = target - bar.getValue();
            if (Math.abs(left) < 1.5) {
                bar.setValue((int) Math.round(target));
                glide.stop();
            } else bar.setValue(bar.getValue() + (int) (left * 0.3 + Math.signum(left)));
            over(list.getMousePosition()); // the tiles move under the mouse
        });
        up.addActionListener(e -> {
            rise = rise < 0.01 ? 0 : rise * 0.72;
            if (rise == 0) up.stop();
            doLayout();
            repaint();
        });
        close.getAccessibleContext().setAccessibleName("Close");
        for (JComponent c : List.of(search, tabs, scroll, close)) add(c);
        registerKeyboardAction(e -> close(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        addMouseListener(new MouseAdapter() { // also keeps clicks away from what is below
            @Override
            public void mousePressed(MouseEvent e) { if (!page.contains(e.getPoint())) close(); }
        });
    }

    /** The tile at this place, or -1. */
    private int at(Point p) {
        int i = list.locationToIndex(p);
        return i >= 0 && list.getCellBounds(i, i).contains(p) ? i : -1;
    }

    private void over(Point p) {
        int i = p == null ? -1 : at(p);
        if (hot == i) return;
        hot = i;
        list.setCursor(Cursor.getPredefinedCursor(i < 0 ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
        list.repaint();
    }

    void open(Catalog c, Catalog.Version now) {
        catalog = c;
        chosen = now;
        show = now == null ? Show.RELEASES : switch (now.kind) {
            case RELEASE -> Show.RELEASES;
            case SNAPSHOT -> Show.SNAPSHOTS;
            case OLD -> Show.OLD;
        };
        search.setText("");
        refill();
        rise = 1;
        up.start();
        air.sleep(true);
        setVisible(true);
        search.requestFocusInWindow();
    }

    void close() {
        if (!isVisible()) return;
        setVisible(false);
        air.sleep(false);
        closed.run();
    }

    private void take(Catalog.Version v) {
        if (v == null) return;
        close();
        pick.accept(v);
    }

    private void refill() {
        if (catalog == null) return;
        String q = search.getText().trim().toLowerCase(Locale.ROOT);
        List<Catalog.Version> in = new ArrayList<>();
        for (Catalog.Version v : catalog.versions) {
            if (!q.isEmpty() ? v.id.toLowerCase(Locale.ROOT).contains(q) : switch (show) {
                case OXYGEN -> v.menu;
                case RELEASES -> v.kind == Catalog.Kind.RELEASE;
                case SNAPSHOTS -> v.kind == Catalog.Kind.SNAPSHOT;
                case OLD -> v.kind == Catalog.Kind.OLD;
            }) in.add(v);
        }
        glide.stop();
        hot = -1;
        model.clear();
        model.addAll(in);
        tabs.set(q.isEmpty() ? show : null);
        doLayout();
        if (chosen != null && in.contains(chosen)) list.setSelectedValue(chosen, true);
        else scroll.getVerticalScrollBar().setValue(0);
        repaint();
    }

    @Override
    public void doLayout() {
        int w = Math.min(820, getWidth() - 48), h = Math.min(600, getHeight() - 48);
        page = new Rectangle((getWidth() - w) / 2, (getHeight() - h) / 2 + (int) Math.round(30 * rise), w, h);
        int x = page.x, y = page.y, room = w - 2 * PAD + 2 * AROUND, longest = 0, find = Math.min(250, w - 400);
        close.setBounds(x + w - PAD - 36, y + 20, 36, 36);
        search.setBounds(x + w - PAD - 36 - 12 - find, y + 18, find, 40);
        tabs.setBounds(x + PAD, y + 76, 320, 34);
        for (int i = 0; i < model.size(); i++) longest = Math.max(longest, model.get(i).id.length());
        list.setFixedCellWidth(room / Math.max(1, room / (longest <= 8 ? 148 : 188)));
        list.setFixedCellHeight(TILE_H + 2 * AROUND);
        scroll.setBounds(x + PAD - AROUND, y + HEAD, room + 14, h - HEAD - 1); // the tiles go on to the edge of the page
        scroll.doLayout();
        scroll.getViewport().doLayout();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Look.Pen p = new Look.Pen(g0);
        p.g.drawImage(air.softly(p), 0, 0, null);
        int x = page.x, y = page.y, w = page.width, h = page.height;
        p.round(x, y, w, h, 24, Look.night(150));
        p.ring(x, y, w, h, 24, 1, Look.white(38));
        p.text("Choose a version", Look.BOLD, 21f, x + PAD, y + 45, Look.TEXT, 0);
        double tw = p.text("runs with the FPS boost", Look.BODY, 12.5f, x + w - PAD, y + 97.5, Look.white(160), 1);
        p.icon(Look.Icon.BOLT, x + w - PAD - tw - 11, y + 93, 13, Look.white(170));
        p.round(x + 1, y + HEAD - 1, w - 2, 1, 0, Look.white(26));
        if (model.isEmpty()) p.text("Nothing called that. Try 1.21, 26.4 or snapshot.", Look.BODY, 14f, x + w / 2.0, y + HEAD + 80, Look.white(190), 0.5);
        p.done();
    }

    /** The three sides of the cube for a version: top, left and right. */
    static Color[] cube(Catalog.Version v) {
        if (v.menu) return new Color[]{Look.GOLD, Look.CORAL, Look.ROSE};
        Matcher m = FAMILY.matcher(v.id);
        String family = m.find() ? m.group() : v.id.substring(0, Math.min(2, v.id.length()));
        Color c = FAMILIES[KNOWN.computeIfAbsent(family, k -> KNOWN.size()) % FAMILIES.length];
        return new Color[]{Look.mix(c, Color.WHITE, 0.45f), c, Look.mix(c, new Color(0x0A0D1C), 0.42f)};
    }

    /** Hands out the colors from the newest version to the oldest, so that neighbors have different ones. */
    static void colors(Catalog c) { c.versions.forEach(Versions::cube); }

    // ------------------------------------------------------------------ its parts

    private final class Tile extends DefaultListCellRenderer {
        private static final java.time.format.DateTimeFormatter DAY = java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);
        private Catalog.Version v;
        private boolean over, keys;

        @Override
        public Component getListCellRendererComponent(JList<?> l, Object value, int i, boolean sel, boolean focus) {
            v = (Catalog.Version) value;
            over = i == hot;
            keys = focus;
            setText(v.id); // for screen readers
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
            double x = AROUND, y = AROUND, w = getWidth() - 2 * AROUND, h = getHeight() - 2 * AROUND, mid = y + h / 2;
            boolean now = v == chosen;
            p.round(x, y, w, h, 15, Look.white(over ? 34 : 17));
            if (now) p.lit(x, y, w, h, 15, 0.36f, 1f);
            else p.ring(x, y, w, h, 15, 1, Look.white(over ? 90 : 24));
            if (keys) p.ring(x, y, w, h, 15, 2, Look.white(210));
            p.cube(x + 28, mid - (over ? 2 : 0), 31, cube(v));
            double room = w - 56 - 12;
            float size = 16.5f;
            while (size > 12.5f && p.wide(Look.MEDIUM, size, v.id) > room) size -= 1;
            p.text(p.trim(v.id, Look.MEDIUM, size, room), Look.MEDIUM, size, x + 55, mid - 1, Look.TEXT, 0);
            if (v.menu) p.text("OXYGEN", Look.BOLD, 11.5f, x + 55, mid + 16, p.sunrise(x + 55, 52, 1f), 0);
            else p.text(day(v.date), Look.BODY, 12f, x + 55, mid + 16, Look.white(now ? 210 : 150), 0);
            if (now) p.icon(Look.Icon.CHECK, x + w - 16, y + 16, 14, Look.TEXT);
            else if (v.boost && !v.menu) p.icon(Look.Icon.BOLT, x + w - 15, y + 15, 12, Look.white(150));
            p.done();
        }
    }

    /** The search: a long round box that lights up while you type, with a cross to empty it. */
    private final class Search extends JTextField {
        private boolean over;

        Search() {
            setOpaque(false);
            setFont(Look.BODY.deriveFont(14.5f));
            putClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); // like all other texts
            setForeground(Look.TEXT);
            setCaretColor(Look.TEXT);
            setSelectionColor(Look.white(90));
            setSelectedTextColor(Look.TEXT);
            setBorder(BorderFactory.createEmptyBorder(1, 42, 0, 38));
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
                    boolean now = !getText().isEmpty() && e.getX() > getWidth() - 38;
                    setCursor(Cursor.getPredefinedCursor(now ? Cursor.HAND_CURSOR : Cursor.TEXT_CURSOR));
                    if (now != over) {
                        over = now;
                        repaint();
                    }
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    if (getText().isEmpty() || e.getX() <= getWidth() - 38) return;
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
            registerKeyboardAction(e -> {
                if (getText().isEmpty()) close();
                else setText("");
            }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), WHEN_FOCUSED);
            registerKeyboardAction(e -> list.requestFocusInWindow(), KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), WHEN_FOCUSED);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            int w = getWidth(), h = getHeight();
            boolean typing = isFocusOwner();
            p.round(0, 0, w, h, h / 2.0, Look.white(typing ? 30 : 22));
            if (typing) p.lit(0, 0, w, h, h / 2.0, 0.10f, 1f);
            p.icon(Look.Icon.SEARCH, 22, h / 2.0, 17, Look.white(typing ? 255 : 170));
            if (getText().isEmpty()) p.text("Search", Look.BODY, 14.5f, 45, h / 2.0 + 5, Look.white(typing ? 110 : 160), 0);
            else p.icon(Look.Icon.CROSS, w - 21, h / 2.0, 14, Look.white(over ? 255 : 150));
            p.done();
            super.paintComponent(g0);
        }
    }

    /** Which kind of versions: all of them in one row, and the chosen one lights up. */
    private final class Tabs extends JPanel {
        private static final float SIZE = 13f;
        private final Map<Show, JToggleButton> all = new EnumMap<>(Show.class);
        private Show on = Show.RELEASES;
        private double x = -1, w;
        private final Timer slide = new Timer(15, null);

        Tabs() {
            super(null);
            setOpaque(false);
            for (Show s : Show.values()) {
                JToggleButton b = new JToggleButton(s.label) {
                    @Override
                    protected void paintComponent(Graphics g0) {
                        Look.Pen p = new Look.Pen(g0);
                        boolean lit = on == s;
                        p.text(getText(), Look.MEDIUM, SIZE, getWidth() / 2.0, getHeight() / 2.0 + 4.6, lit ? Look.TEXT : Look.white(getModel().isRollover() ? 235 : 165), 0.5);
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
                    show = s;
                    if (search.getText().isEmpty()) refill();
                    else search.setText(""); // that fills it again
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
            if (on != null && !slide.isRunning()) settle(all.get(on));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            p.round(0, 0, getWidth(), getHeight(), getHeight() / 2.0, Look.night(90));
            if (on != null && x >= 0) p.lit(x + 2, 2, w - 4, getHeight() - 4, getHeight() / 2.0 - 2, 0.45f, 1f);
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
            p.round(r.x + 5, r.y + 6, 5, r.height - 20, 2.5, Look.white(isDragging || isThumbRollover() ? 150 : 70));
            p.done();
        }
    }
}
