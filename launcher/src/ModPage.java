// The mods of what is chosen: switching them off and on, throwing them out, and getting more from Modrinth with one click.

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.Timer;

final class ModPage extends Page {
    private static final List<String> NAMES = List.of("Yours", "Best", "Popular", "Adventure", "Mobs", "Tech", "Magic", "Building", "Useful");
    private static final String[] KINDS = {null, null, null, "adventure", "mobs", "technology", "magic", "decoration", "utility"};

    /** One in the folder, or one that the search found. */
    private record Item(Mods.Mod mod, Modrinth.Hit hit) { }

    /** One of the best, or some of them together. */
    private record Top(Best.Pick pick, Modrinth.Hit hit, Best.Bundle bundle, List<String> ids) { }

    private final Search search = new Search("Search mods", this::typed, this::close);
    private final Tabs tabs = new Tabs(NAMES, i -> {
        tab = i;
        chosen = true;
        search.setText("");
        look();
    });
    private final Look.Btn folder = new Look.Btn("", Look.Icon.FOLDER, false, this::folder);
    private final Look.Btn renew = new Look.Btn("Update all", Look.Icon.REFRESH, false, this::renew);
    private final Look.Btn share = new Look.Btn("Share", Look.Icon.SHARE, false, this::share);
    private final java.util.function.Consumer<java.nio.file.Path> shared;
    private final Timer wait = new Timer(300, e -> look());
    private Setup setup;
    private int tab, asked, all;
    private boolean busy;
    private String note = "", trouble;
    private List<Mods.Mod> mine = List.of();
    private Map<String, String> have = new HashMap<>(); // projects that are in the folder already, and their files
    private Map<String, Modrinth.Hit> best; // the best ones that there are for this; null while that isn't known
    private boolean chosen; // somebody has picked a tab
    private Map<String, Object> newer = Map.of(); // file, and its newer version
    private final Map<String, Double> coming = new HashMap<>(); // projects that are being downloaded, and how far they are

    private final Grid<Item> list = new Grid<>("Mods", 76) {
        @Override
        String name(Item i) { return i.mod != null ? i.mod.name : i.hit.title(); }

        @Override
        void press(Item i, Point at, double w) {
            if (i.mod == null) get(i.hit);
            else if (w > 0 && !i.mod.ours && at.x > w - 100 && at.x < w - 64) out(i.mod);
            else turn(i.mod);
        }

        @Override
        void tile(Look.Pen p, Item i, double w, double h, Point at, boolean keys) {
            p.tile(w, h, at != null, false, keys);
            boolean dim = i.mod != null && !i.mod.on;
            p.photo(i.mod != null ? i.mod.icon : i.hit.icon(), 14, 14, 48, Look.Icon.PUZZLE, this::repaint);
            double room = w - 76 - (i.mod == null ? 58 : at != null && !i.mod.ours ? 106 : 68);
            String name = i.mod != null ? i.mod.name : i.hit.title(), text = i.mod == null ? i.hit.text()
                    : i.mod.ours ? "Comes with OXYGEN" : newer.containsKey(i.mod.plain()) ? "Update is out" : i.mod.text.isEmpty() ? i.mod.version : i.mod.text;
            p.text(p.trim(name, Look.MEDIUM, 15f, room), Look.MEDIUM, 15f, 76, 33, Look.white(dim ? 120 : 255), 0);
            Paint c = i.mod != null && !i.mod.ours && newer.containsKey(i.mod.plain()) ? p.sunrise(76, 80, 1f) : Look.white(dim ? 90 : 160);
            p.text(p.trim(text, Look.BODY, 12.5f, room), Look.BODY, 12.5f, 76, 53, c, 0);
            if (i.mod != null) {
                if (at != null && !i.mod.ours) p.dot(Look.Icon.TRASH, w - 82, h / 2, at, false);
                Look.toggle(p, w - 54, h / 2 - 11, i.mod.on ? 1 : 0, true);
                return;
            }
            Double far = coming.get(i.hit.id());
            if (far != null) p.pie(w - 32, h / 2, 13, far);
            else if (have.containsKey(i.hit.id())) p.icon(Look.Icon.CHECK, w - 32, h / 2, 18, Look.TEXT);
            else p.dot(Look.Icon.PLUS, w - 32, h / 2, at, at != null);
        }
    };

    private final Grid<Top> tops = new Grid<>("The best mods", 200) {
        private static final int PIC = 130;

        @Override
        String name(Top t) { return t.pick != null ? t.pick.words() + ", " + t.pick.name() : t.bundle.words() + ", " + t.ids.size() + " mods"; }

        @Override
        void press(Top t, Point at, double w) {
            List<String> missing = missing(t);
            if (!missing.isEmpty()) get(t.pick != null ? t.pick.id() : t.bundle.words(), missing);
            else if (t.pick != null && mod(t.pick.id()) != null) turn(mod(t.pick.id()));
        }

        @Override
        void tile(Look.Pen p, Top t, double w, double h, Point at, boolean keys) {
            boolean all = missing(t).isEmpty();
            Mods.Mod m = t.pick == null ? null : mod(t.pick.id());
            p.tile(w, h, at != null, all && (m == null || m.on), keys);
            String from = t.bundle != null ? "res:best_" + t.bundle.picture() + ".jpg" : t.hit.picture();
            int x0 = p.atX(8), y0 = p.atY(8), wide = p.atX(w - 8) - x0, high = p.atY(8 + PIC) - y0;
            BufferedImage b = from == null ? Pictures.soft(t.hit.icon(), wide, high, 10 * p.k, this::repaint) : Pictures.get(from, wide, high, 10 * p.k, this::repaint);
            if (b != null) p.g.drawImage(b, x0, y0, null);
            else {
                p.round(8, 8, w - 16, PIC, 10, Look.white(14));
                p.icon(Look.Icon.PUZZLE, w / 2, 8 + PIC / 2.0, 30, Look.white(80));
            }
            double cy = PIC + 8 + (h - PIC - 8) / 2, room = w - 14 - 62;
            p.text(p.trim(t.pick != null ? t.pick.words() : t.bundle.words(), Look.MEDIUM, 15f, room), Look.MEDIUM, 15f, 16, PIC + 35, Look.TEXT, 0);
            p.text(p.trim(t.pick != null ? t.pick.name() : t.ids.size() + " mods, one click", Look.BODY, 12.5f, room), Look.BODY, 12.5f, 16, PIC + 54, Look.white(160), 0);
            Double far = coming.get(t.pick != null ? t.pick.id() : t.bundle.words());
            if (far != null) p.pie(w - 32, cy, 13, far);
            else if (!all) p.dot(Look.Icon.PLUS, w - 32, cy, at, at != null);
            else if (m != null) Look.toggle(p, w - 54, cy - 11, m.on ? 1 : 0, true);
            else p.icon(Look.Icon.CHECK, w - 32, cy, 18, Look.TEXT);
        }
    };

    ModPage(Look.Air air, java.util.function.Consumer<java.nio.file.Path> shared, Runnable closed) {
        super(air, "Mods", closed);
        this.shared = shared;
        share.setToolTipText("All your mods in one file for a friend");
        wait.setRepeats(false);
        folder.setToolTipText("Open the folder with these mods");
        folder.getAccessibleContext().setAccessibleName("Open the folder");
        list.scroll.getVerticalScrollBar().addAdjustmentListener(e -> { if (list.scroll.atEnd()) further(); });
        for (JComponent c : List.of(search, tabs, folder, renew, share, list.scroll, tops.scroll)) add(c);
    }

    /** {@code find} is what to look for right away, or an empty text. */
    void open(Window over, Setup s, String find) {
        setup = s;
        title = s.pack != null ? "Mods in " + s.pack.name : "Mods for " + (s.loader == Loader.OXYGEN ? "" : s.loader.label + " ") + s.game.id;
        mine = List.of();
        have = new HashMap<>();
        newer = Map.of();
        best = null;
        chosen = false;
        trouble = null;
        tab = 0;
        search.setText(find);
        look();
        show(over);
        read(true);
    }

    @Override
    JComponent first() { return search; }

    @Override
    int most() { return 860; }

    @Override
    void arrange(Rectangle r) {
        int find = Math.min(230, r.width - 480);
        search.setBounds(r.x + r.width - PAD - 36 - 12 - find, r.y + 18, find, 40);
        tabs.setBounds(r.x + PAD, r.y + 76, tabs.need(), 34);
        folder.setBounds(r.x + r.width - PAD - 36, r.y + 75, 36, 36);
        Dimension d = renew.getPreferredSize();
        Dimension e = share.getPreferredSize();
        share.setBounds(r.x + r.width - PAD - 36 - 8 - e.width, r.y + 74, e.width, e.height);
        renew.setBounds(r.x + r.width - PAD - 36 - 16 - e.width - d.width, r.y + 74, d.width, d.height);
        list.place(r.x + PAD, r.y + HEAD, r.width - 2 * PAD, r.height - HEAD - 1, 330);
        tops.place(r.x + PAD, r.y + HEAD, r.width - 2 * PAD, r.height - HEAD - 1, 250);
    }

    @Override
    void draw(Look.Pen p, Rectangle r) {
        p.along(r.x + 1, r.y + HEAD - 1, r.width - 2, Look.white(26));
        if ((top() ? tops : list).model.isEmpty()) p.lines(note, Look.BODY, 14.5f, r.x + r.width / 2.0, r.y + HEAD + 80, 460, 22, 5, Look.white(195), 0.5);
    }

    /** The note about what went wrong lies over the tiles. */
    @Override
    protected void paintChildren(Graphics g) {
        super.paintChildren(g);
        if (trouble == null) return;
        Look.Pen p = new Look.Pen(g);
        double w = Math.min(page.width - 80, p.wide(Look.BODY, 14f, trouble) + 44), x = page.x + (page.width - w) / 2, y = page.y + page.height - 62;
        p.round(x, y, w, 42, 14, new Color(48, 16, 30, 245));
        p.ring(x, y, w, 42, 14, 1, Look.WARN);
        p.text(p.trim(trouble, Look.BODY, 14f, w - 30), Look.BODY, 14f, page.x + page.width / 2.0, y + 26, Look.TEXT, 0.5);
        p.done();
    }

    private void typed() { wait.restart(); }

    /** Whether the best ones are to be seen. */
    private boolean top() { return tab == 1 && search.said().isEmpty(); }

    private Mods.Mod mod(String project) {
        String file = have.get(project);
        for (Mods.Mod m : mine) if (m.plain().equals(file)) return m;
        return null;
    }

    private List<String> missing(Top t) { return t.ids.stream().filter(i -> !have.containsKey(i)).toList(); }

    private void look() {
        String q = search.said();
        asked++;
        busy = false;
        trouble = null;
        tabs.set(q.isEmpty() ? tab : -1);
        renew.setVisible(q.isEmpty() && tab == 0 && !newer.isEmpty());
        list.scroll.setVisible(!top());
        tops.scroll.setVisible(top());
        share.setVisible(q.isEmpty() && tab == 0 && setup.pack == null && mine.stream().anyMatch(m -> m.on && !m.ours));
        if (q.isEmpty() && tab == 0) {
            note = "No mods here yet. Pick some under Popular, or drop a mod file onto this window.";
            list.fill(mine.stream().map(m -> new Item(m, null)).toList(), null);
            repaint();
            return;
        }
        note = "Looking at Modrinth…";
        list.fill(List.of(), null);
        if (top()) {
            all = 0;
            best();
            repaint();
            return;
        }
        all = Integer.MAX_VALUE;
        further();
        repaint();
    }

    private void best() {
        List<Top> out = new ArrayList<>();
        if (best != null) {
            for (Best.Bundle b : Best.BUNDLES) {
                List<String> ids = b.ids().stream().filter(best::containsKey).toList();
                if (ids.size() > 1) out.add(new Top(null, null, b, ids));
            }
            for (Best.Pick k : Best.PICKS) if (best.containsKey(k.id())) out.add(new Top(k, best.get(k.id()), null, List.of(k.id())));
            if (out.isEmpty()) note = "None of our favorites is out for " + setup.loader.label + " " + setup.game.id + " yet. Have a look under Popular.";
        }
        tops.fill(out, null);
        if (best != null) return;
        int mine = asked;
        Setup s = setup;
        new Thread(() -> {
            Map<String, Modrinth.Hit> got = null;
            try {
                got = Best.there(s);
            } catch (IOException | InterruptedException e) {
                System.err.println("best mods: " + e);
            }
            Map<String, Modrinth.Hit> b = got;
            SwingUtilities.invokeLater(() -> {
                if (s != setup) return;
                if (b != null) best = b;
                else note = "Modrinth can't be reached right now. Try again in a minute.";
                if (mine == asked && top() && b != null) best();
                repaint();
            });
        }, "best mods").start();
    }

    private void further() {
        String q = search.said();
        if (busy || q.isEmpty() && tab < 2 || list.model.size() >= all) return;
        busy = true;
        int mine = asked, from = list.model.size();
        String kind = q.isEmpty() ? KINDS[tab] : null;
        new Thread(() -> {
            Modrinth.Found f = null;
            try {
                f = Modrinth.search("mod", q, kind, setup.loader, setup.game.id, from);
            } catch (IOException | InterruptedException e) {
                System.err.println("mods: " + e);
            }
            Modrinth.Found got = f;
            SwingUtilities.invokeLater(() -> {
                if (mine != asked) return;
                busy = false;
                all = got == null ? 0 : got.all();
                note = got == null ? "Modrinth can't be reached right now. Try again in a minute." : "Nothing called that for " + setup.loader.label + " " + setup.game.id + ".";
                if (got != null) list.more(got.hits().stream().map(h -> new Item(null, h)).toList());
                repaint();
            });
        }, "mods").start();
    }

    /** What is in the folder now; {@code deep} also asks Modrinth which mods those are and whether there is something newer. */
    private void read(boolean deep) {
        Setup s = setup;
        new Thread(() -> {
            List<Mods.Mod> now = Mods.in(s);
            SwingUtilities.invokeLater(() -> {
                if (s != setup) return;
                mine = now;
                if (!chosen && tab == 0 && search.said().isEmpty() && now.stream().allMatch(m -> m.ours)) tab = 1; // nothing to see under Yours
                if (tab < 2 && search.said().isEmpty() && !(top() && !tops.model.isEmpty())) look();
                tops.repaint();
            });
            if (!deep) return;
            try {
                Map<String, String> known = Mods.projects(s);
                Map<String, Object> fresh = s.pack != null ? Map.of() : Mods.newer(s); // the mods of a pack are chosen to go together
                SwingUtilities.invokeLater(() -> {
                    if (s != setup) return;
                    have.putAll(known);
                    newer = fresh;
                    renew.setVisible(tab == 0 && search.said().isEmpty() && !fresh.isEmpty());
                    list.repaint();
                    tops.repaint();
                });
            } catch (IOException | InterruptedException ignored) { } // no internet
        }, "mods").start();
    }

    private void wrong(IOException e) {
        trouble = e instanceof java.nio.file.FileSystemException ? "Close Minecraft first. It still uses this mod." : e.getMessage() == null ? "That didn't work." : e.getMessage();
        repaint();
    }

    private void turn(Mods.Mod m) {
        trouble = null;
        try {
            Mods.turn(m, !m.on);
        } catch (IOException e) {
            wrong(e);
        }
        list.repaint();
        tops.repaint();
    }

    private void out(Mods.Mod m) {
        if (!Look.ask((Frame) SwingUtilities.getWindowAncestor(this), "Throw out " + m.name + "?", "Throw out", "Keep it", true)) return;
        try {
            Mods.remove(setup, m);
            read(true);
        } catch (IOException e) {
            wrong(e);
        }
    }

    private void get(Modrinth.Hit h) { if (!have.containsKey(h.id())) get(h.id(), List.of(h.id())); }

    /** Gets these, one after the other. {@code under} is where the page shows how far it is. */
    private void get(String under, List<String> ids) {
        if (coming.putIfAbsent(under, 0.0) != null) return;
        trouble = null;
        list.repaint();
        tops.repaint();
        Setup s = setup;
        new Thread(() -> {
            IOException bad = null;
            Map<String, String> files = new HashMap<>();
            try {
                Files.createDirectories(s.mods());
                for (int i = 0; i < ids.size(); i++) {
                    int before = i;
                    try {
                        files.put(ids.get(i), Mods.get(s, ids.get(i), (t, d) -> SwingUtilities.invokeLater(() -> {
                            coming.computeIfPresent(under, (k, v) -> Math.max(v, (before + d) / ids.size()));
                            list.repaint();
                            tops.repaint();
                        })).get(0));
                    } catch (IOException e) {
                        bad = e; // the others can still come
                    }
                }
            } catch (IOException e) {
                bad = e;
            } catch (InterruptedException ignored) { }
            IOException why = bad;
            SwingUtilities.invokeLater(() -> {
                coming.remove(under);
                if (s != setup) return;
                if (why != null) wrong(why);
                have.putAll(files);
                list.repaint();
                tops.repaint();
                read(false);
            });
        }, "mod").start();
    }

    private void renew() {
        Map<String, Object> todo = newer;
        newer = Map.of();
        renew.setVisible(false);
        Setup s = setup;
        new Thread(() -> {
            IOException bad = null;
            for (Map.Entry<String, Object> e : todo.entrySet()) {
                try {
                    Mods.renew(s, e.getKey(), e.getValue());
                } catch (IOException x) {
                    bad = x;
                } catch (InterruptedException x) {
                    return;
                }
            }
            IOException why = bad;
            SwingUtilities.invokeLater(() -> {
                if (s != setup) return;
                if (why != null) wrong(why);
                read(false);
            });
        }, "updates").start();
    }

    private void share() {
        Setup s = setup;
        trouble = null;
        share.setEnabled(false);
        new Thread(() -> {
            java.nio.file.Path f = null;
            IOException bad = null;
            try {
                f = Share.pack(s);
            } catch (IOException e) {
                bad = e;
            } catch (InterruptedException ignored) { }
            java.nio.file.Path file = f;
            IOException why = bad;
            SwingUtilities.invokeLater(() -> {
                share.setEnabled(true);
                if (why != null) wrong(why);
                else if (file != null) shared.accept(file);
            });
        }, "share").start();
    }

    private void folder() {
        try {
            Files.createDirectories(setup.mods());
            Desktop.getDesktop().open(setup.mods().toFile());
        } catch (IOException | RuntimeException e) {
            trouble = "The folder can't be opened.";
            repaint();
        }
    }
}
