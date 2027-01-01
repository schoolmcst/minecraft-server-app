// A page over the whole window. The lake behind it goes out of focus, and a pane of glass comes up with a title and what there is
// to choose from. Below are the parts that most pages have: a search, a row of kinds, and tiles that scroll.

import java.awt.*;
import java.awt.event.*;
import java.util.List;
import java.util.function.IntConsumer;
import javax.swing.*;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

abstract class Page extends JPanel {
    static final int PAD = 26, AROUND = 5, HEAD = 128;

    final Look.Air air;
    final Look.Btn close = new Look.Btn("", Look.Icon.CROSS, false, this::close);
    private final Runnable closed;
    String title;
    Rectangle page = new Rectangle();
    private double rise; // how far it still has to come up
    private final Timer up = new Timer(15, null);

    Page(Look.Air air, String title, Runnable closed) {
        super(null);
        this.air = air;
        this.title = title;
        this.closed = closed;
        setFocusCycleRoot(true); // the Tab key stays on this page
        setFocusTraversalPolicy(new LayoutFocusTraversalPolicy());
        close.getAccessibleContext().setAccessibleName("Close");
        add(close);
        up.addActionListener(e -> {
            rise = rise < 0.01 ? 0 : rise * 0.72;
            if (rise == 0) up.stop();
            doLayout();
            repaint();
        });
        registerKeyboardAction(e -> back(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        addMouseListener(new MouseAdapter() { // also keeps clicks away from what is below
            @Override
            public void mousePressed(MouseEvent e) { if (!page.contains(e.getPoint())) close(); }
        });
    }

    /** What the keyboard is for when it opens. */
    abstract JComponent first();

    /** Puts everything into its place on the pane. */
    abstract void arrange(Rectangle r);

    /** What is written on the pane, below its title. */
    void draw(Look.Pen p, Rectangle r) { }

    /** The Escape key: one step back, and at last away. */
    void back() { close(); }

    /** Gets its size before anything is filled in, so that what is chosen can be scrolled to. */
    void fit(Window over) {
        setSize(over.getRootPane().getSize());
        doLayout();
    }

    void show(Window over) {
        over.setGlassPane(this);
        setVisible(false); // where another page was open, it is there already, but without a size
        rise = 1;
        up.start();
        air.sleep(true);
        setVisible(true);
        first().requestFocusInWindow();
    }

    void close() {
        if (!isVisible()) return;
        setVisible(false);
        air.sleep(false);
        closed.run();
    }

    /** As large as the window has room for, up to a point. */
    int most() { return 820; }

    @Override
    public void doLayout() {
        int w = Math.min(most(), getWidth() - 48), h = Math.min(Math.max(600, getHeight() - 200), getHeight() - 48);
        page = new Rectangle((getWidth() - w) / 2, (getHeight() - h) / 2 + (int) Math.round(30 * rise), w, h);
        close.setBounds(page.x + w - PAD - 36, page.y + 20, 36, 36);
        arrange(page);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Look.Pen p = new Look.Pen(g0);
        p.g.drawImage(air.softly(p), 0, 0, null);
        int x = page.x, y = page.y, w = page.width, h = page.height;
        p.round(x, y, w, h, 24, Look.night(150));
        p.ring(x, y, w, h, 24, 1, Look.white(38));
        p.text(p.trim(title, Look.BOLD, 21f, w - 2 * PAD - 60), Look.BOLD, 21f, x + PAD, y + 45, Look.TEXT, 0);
        draw(p, page);
        p.done();
    }

    // ------------------------------------------------------------------ parts

    /** The search: a long round box that lights up while you type, with a cross to empty it. */
    static final class Search extends JTextField {
        private final Runnable away;
        private final String hint;
        private final Look.Icon icon;
        private boolean over;

        /** {@code changed} after every letter, {@code away} for the Escape key when it is already empty. */
        Search(String hint, Runnable changed, Runnable away) { this(Look.Icon.SEARCH, hint, changed, away); }

        /** The same kind of box for something else to type in. */
        Search(Look.Icon icon, String hint, Runnable changed, Runnable away) {
            this.icon = icon;
            this.hint = hint;
            this.away = away;
            setOpaque(false);
            setFont(Look.BODY.deriveFont(14.5f));
            putClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); // like all other texts
            setForeground(Look.TEXT);
            setCaretColor(Look.TEXT);
            setSelectionColor(Look.white(90));
            setSelectedTextColor(Look.TEXT);
            setBorder(BorderFactory.createEmptyBorder(1, 42, 0, 38));
            getAccessibleContext().setAccessibleName(hint);
            getDocument().addDocumentListener(new DocumentListener() {
                public void insertUpdate(DocumentEvent e) { changed.run(); }
                public void removeUpdate(DocumentEvent e) { changed.run(); }
                public void changedUpdate(DocumentEvent e) { changed.run(); }
            });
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
                if (getText().isEmpty()) this.away.run();
                else setText("");
            }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), WHEN_FOCUSED);
        }

        String said() { return getText().trim(); }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            int w = getWidth(), h = getHeight();
            boolean typing = isFocusOwner();
            p.round(0, 0, w, h, h / 2.0, Look.white(typing ? 30 : 22));
            if (typing) p.lit(0, 0, w, h, h / 2.0, 0.10f, 1f);
            p.icon(icon, 22, h / 2.0, 17, Look.white(typing ? 255 : 170));
            if (getText().isEmpty()) p.text(hint, Look.BODY, 14.5f, 45, h / 2.0 + 5, Look.white(typing ? 110 : 160), 0);
            else p.icon(Look.Icon.CROSS, w - 21, h / 2.0, 14, Look.white(over ? 255 : 150));
            p.done();
            super.paintComponent(g0);
        }
    }

    /** A row of words of which one is chosen; the light slides from one to the next. */
    static final class Tabs extends JPanel {
        private static final float SIZE = 13f;
        private final JToggleButton[] all;
        private int on = -1;
        private double x = -1, w;
        private final Timer slide = new Timer(15, null);

        Tabs(List<String> names, IntConsumer pick) {
            super(null);
            setOpaque(false);
            all = new JToggleButton[names.size()];
            for (int i = 0; i < all.length; i++) {
                int me = i;
                JToggleButton b = all[i] = new JToggleButton(names.get(i)) {
                    @Override
                    protected void paintComponent(Graphics g0) {
                        Look.Pen p = new Look.Pen(g0);
                        boolean lit = on == me;
                        p.text(getText(), Look.MEDIUM, SIZE, getWidth() / 2.0, getHeight() / 2.0 + 4.6, !isEnabled() ? Look.white(60) : lit ? Look.TEXT : Look.white(getModel().isRollover() ? 235 : 165), 0.5);
                        if (Look.keys(this)) p.ring(2, 2, getWidth() - 4, getHeight() - 4, 15, 1, Look.white(200));
                        p.done();
                    }
                };
                b.setContentAreaFilled(false);
                b.setBorderPainted(false);
                b.setFocusPainted(false);
                b.setOpaque(false);
                b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                Look.ring(b);
                b.addActionListener(e -> pick.accept(me));
                add(b);
            }
            slide.addActionListener(e -> {
                if (on < 0 || Math.abs(all[on].getX() - x) + Math.abs(all[on].getWidth() - w) < 0.6) {
                    if (on >= 0) settle();
                    slide.stop();
                } else {
                    x += (all[on].getX() - x) * 0.32;
                    w += (all[on].getWidth() - w) * 0.32;
                }
                repaint();
            });
        }

        /** As wide as the words need. */
        int need() {
            int n = 0;
            for (JToggleButton b : all) n += Look.wide(this, Look.MEDIUM, SIZE, b.getText()) + 26;
            return n;
        }

        private void settle() {
            x = all[on].getX();
            w = all[on].getWidth();
        }

        /** Lights up one of them, or none with -1. */
        void set(int i) {
            boolean first = on < 0;
            on = i;
            for (int j = 0; j < all.length; j++) all[j].setSelected(j == i);
            if (i >= 0 && first) settle();
            else if (i >= 0 && !slide.isRunning()) slide.start();
            repaint();
        }

        void name(int i, String s) {
            all[i].setText(s);
            doLayout();
        }

        void able(int i, boolean yes) { all[i].setEnabled(yes); }

        @Override
        public void doLayout() {
            int need = 0, room = getWidth(), at = 0, n = all.length;
            int[] wide = new int[n];
            for (int i = 0; i < n; i++) need += wide[i] = Look.wide(this, Look.MEDIUM, SIZE, all[i].getText());
            for (int i = 0; i < n; i++) { // what is left over goes to all of them alike
                int to = i == n - 1 ? room : at + wide[i] + (room - need) * (i + 1) / n - (room - need) * i / n;
                all[i].setBounds(at, 0, to - at, getHeight());
                at = to;
            }
            if (on >= 0 && !slide.isRunning()) settle();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            p.round(0, 0, getWidth(), getHeight(), getHeight() / 2.0, Look.night(90));
            if (on >= 0 && x >= 0) p.lit(x + 2, 2, w - 4, getHeight() - 4, getHeight() / 2.0 - 2, 0.45f, 1f);
            p.done();
        }
    }

    /** Something long that scrolls softly, with a thin bar. */
    static final class Scroll extends JScrollPane {
        private double target;
        private final Timer glide = new Timer(15, null);

        /** {@code step} is how far one notch of the wheel goes, {@code moved} is told while it moves. */
        Scroll(JComponent what, int step, Runnable moved) {
            super(what, ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            setBorder(null);
            setOpaque(false);
            getViewport().setOpaque(false);
            getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
            setWheelScrollingEnabled(false);
            JScrollBar bar = getVerticalScrollBar();
            bar.setPreferredSize(new Dimension(12, 0));
            bar.setUI(new Bar());
            bar.setOpaque(false);
            bar.setBorder(null);
            addMouseWheelListener(e -> {
                if (!glide.isRunning()) target = bar.getValue();
                target = Math.clamp(target + e.getPreciseWheelRotation() * step, 0, Math.max(0, bar.getMaximum() - bar.getVisibleAmount()));
                glide.start();
            });
            glide.addActionListener(e -> {
                double left = target - bar.getValue();
                if (Math.abs(left) < 1.5) {
                    bar.setValue((int) Math.round(target));
                    glide.stop();
                } else bar.setValue(bar.getValue() + (int) (left * 0.3 + Math.signum(left)));
                moved.run(); // things move under the mouse
            });
        }

        void top() {
            glide.stop();
            getVerticalScrollBar().setValue(0);
        }

        void still() { glide.stop(); }

        /** Whether nearly everything that is there has been seen. */
        boolean atEnd() {
            JScrollBar b = getVerticalScrollBar();
            return b.getValue() + b.getVisibleAmount() > b.getMaximum() - 260;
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
            if (r.height >= c.getHeight() - 2) return; // everything is there to see
            Look.Pen p = new Look.Pen(g);
            p.round(r.x + 5, r.y + 6, 5, r.height - 20, 2.5, Look.white(isDragging || isThumbRollover() ? 150 : 70));
            p.done();
        }
    }

    /** Tiles next to each other, as many in a row as there is room for. Each is drawn in one go and hears where it was clicked. */
    abstract static class Grid<T> extends JList<T> {
        final DefaultListModel<T> model = new DefaultListModel<>();
        final Scroll scroll;
        private final int high;
        private int hot = -1;
        private boolean typing = true; // the ring around a tile is for the keyboard
        private Point mouse = new Point(-1, -1); // from the corner of the tile it is over

        Grid(String name, int high) {
            this.high = high;
            setModel(model);
            setOpaque(false);
            setLayoutOrientation(HORIZONTAL_WRAP);
            setVisibleRowCount(-1);
            setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            setCellRenderer(new Tile());
            setBorder(BorderFactory.createEmptyBorder(10, 0, 14, 0));
            getAccessibleContext().setAccessibleName(name);
            for (int k : new int[]{KeyEvent.VK_ENTER, KeyEvent.VK_SPACE})
                registerKeyboardAction(e -> { if (getSelectedValue() != null) press(getSelectedValue(), new Point(-1, -1), 0); }, KeyStroke.getKeyStroke(k, 0), WHEN_FOCUSED);
            addKeyListener(new KeyAdapter() {
                @Override
                public void keyPressed(KeyEvent e) { typing = true; }
            });
            MouseAdapter m = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) { typing = false; }

                @Override
                public void mouseReleased(MouseEvent e) {
                    int i = at(e.getPoint());
                    if (!SwingUtilities.isLeftMouseButton(e) || i < 0) return;
                    Rectangle r = getCellBounds(i, i);
                    press(model.get(i), new Point(e.getX() - r.x - AROUND, e.getY() - r.y - AROUND), r.width - 2 * AROUND);
                }

                @Override
                public void mouseMoved(MouseEvent e) { over(e.getPoint()); }

                @Override
                public void mouseExited(MouseEvent e) { over(null); }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
            scroll = new Scroll(this, high + 2 * AROUND, () -> over(getMousePosition()));
        }

        /** Draws one, with its corner at 0, 0. {@code at} is where the mouse is on it, or null. */
        abstract void tile(Look.Pen p, T it, double w, double h, Point at, boolean keys);

        /** A click on it, or the Enter key ({@code w} is 0 then). */
        abstract void press(T it, Point at, double w);

        /** For screen readers. */
        abstract String name(T it);

        private int at(Point p) {
            int i = locationToIndex(p);
            return i >= 0 && getCellBounds(i, i).contains(p) ? i : -1;
        }

        private void over(Point p) {
            int i = p == null ? -1 : at(p);
            Point now = new Point(-1, -1);
            if (i >= 0) {
                Rectangle r = getCellBounds(i, i);
                now = new Point(p.x - r.x - AROUND, p.y - r.y - AROUND);
            }
            if (hot == i && now.equals(mouse)) return;
            int before = hot;
            hot = i;
            mouse = now;
            setCursor(Cursor.getPredefinedCursor(i < 0 ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
            for (int j : new int[]{before, i}) if (j >= 0 && j < model.size()) repaint(getCellBounds(j, j));
        }

        /** Shows these, with the chosen one in sight. */
        void fill(List<? extends T> now, T chosen) {
            scroll.still();
            hot = -1;
            model.clear();
            model.addAll(now);
            if (chosen != null && now.contains(chosen)) {
                scroll.doLayout();
                scroll.getViewport().doLayout();
                setSelectedValue(chosen, true);
                Rectangle r = getCellBounds(getSelectedIndex(), getSelectedIndex());
                if (r != null && r.y + r.height < scroll.getViewport().getHeight()) scroll.top(); // it is in sight anyway
            } else scroll.top();
        }

        /** These come after the ones that are there. */
        void more(List<? extends T> next) { model.addAll(next); }

        /** Where it is, and how wide a tile should at least be. The tiles go on to the edge of the page. */
        void place(int x, int y, int w, int h, int least) {
            int room = w + 2 * AROUND;
            setFixedCellWidth(room / Math.max(1, room / least));
            setFixedCellHeight(high + 2 * AROUND);
            scroll.setBounds(x - AROUND, y, room + 14, h);
            scroll.doLayout();
            scroll.getViewport().doLayout();
        }

        private final class Tile extends DefaultListCellRenderer {
            private T it;
            private boolean keys, over;

            @Override
            @SuppressWarnings("unchecked")
            public Component getListCellRendererComponent(JList<?> l, Object value, int i, boolean sel, boolean focus) {
                it = (T) value;
                over = i == hot;
                keys = focus && typing;
                setText(name(it));
                return this;
            }

            @Override
            protected void paintComponent(Graphics g0) {
                Graphics g = g0.create();
                g.translate(AROUND, AROUND);
                Look.Pen p = new Look.Pen(g);
                tile(p, it, getWidth() - 2 * AROUND, getHeight() - 2 * AROUND, over ? mouse : null, keys);
                p.done();
                g.dispose();
            }
        }
    }
}
