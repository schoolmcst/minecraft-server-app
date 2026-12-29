// Modpacks: the ones on this computer, also those of the CurseForge app and Prism Launcher, and thousands more at Modrinth.
// A click chooses one, and Play gets it and starts it.

import java.awt.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.Timer;

final class PackPage extends Page {
    private static final List<String> NAMES = List.of("Yours", "Popular", "Adventure", "Quests", "Tech", "Magic", "Light");
    private static final String[] KINDS = {null, null, "adventure", "quests", "technology", "magic", "lightweight"};

    /** One of the player's, or one that the search found. */
    private record Item(Pack pack, Modrinth.Hit hit) { }

    private final Consumer<Pack> pick;
    private final Consumer<Path> file;
    private final Search search = new Search("Search modpacks", this::typed, this::close);
    private final Tabs tabs = new Tabs(NAMES, i -> {
        tab = i;
        search.setText("");
        look();
    });
    private final Look.Btn open = new Look.Btn("Open a file", Look.Icon.FOLDER, false, this::file);
    private final Timer wait = new Timer(300, e -> look());
    private int tab = 1, asked, all;
    private String note = "";
    private boolean busy;
    private Pack chosen;
    private Map<String, Pack> have = Map.of(); // by project
    private final Map<String, Object> newer = new HashMap<>(); // packs that are out in a newer version

    private final Grid<Item> list = new Grid<>("Modpacks", 96) {
        @Override
        String name(Item i) { return i.pack != null ? i.pack.name : i.hit.title(); }

        @Override
        void press(Item i, Point at, double w) {
            if (i.pack == null) {
                take(i.hit);
                return;
            }
            boolean mine = i.pack.from == null, low = at.y >= 56 && at.y <= 88;
            if (w > 0 && low && at.x > w - 40) {
                if (mine) delete(i.pack);
                else folder(i.pack);
            } else if (w > 0 && low && mine && at.x > w - 76) folder(i.pack);
            else if (w > 0 && low && mine && at.x > w - 112 && newer.containsKey(i.pack.id)) renew(i.pack);
            else {
                close();
                pick.accept(i.pack);
            }
        }

        @Override
        void tile(Look.Pen p, Item i, double w, double h, Point at, boolean keys) {
            Pack mine = i.pack != null ? i.pack : have.get(i.hit.id());
            boolean now = i.pack != null && chosen != null && chosen.id.equals(i.pack.id);
            p.tile(w, h, at != null, now, keys);
            p.photo(i.pack != null ? i.pack.icon : i.hit.icon(), 16, 16, 64, Look.Icon.LAYERS, this::repaint);
            double room = w - 96 - 16;
            Color soft = Look.white(now ? 215 : 160);
            if (i.pack != null) {
                p.text(p.trim(i.pack.name, Look.MEDIUM, 16f, room - (now ? 20 : 0)), Look.MEDIUM, 16f, 96, 35, Look.TEXT, 0);
                p.text("Minecraft " + i.pack.mc + (i.pack.loader == Loader.VANILLA ? "" : " with " + i.pack.loader.label), Look.BODY, 12.5f, 96, 56, soft, 0);
                String more = i.pack.from != null ? i.pack.from : newer.containsKey(i.pack.id) ? "Update is out" : i.pack.ready() ? i.pack.mods > 0 ? i.pack.mods + " mods" : "Ready" : "Not downloaded yet";
                p.text(more, Look.BODY, 12.5f, 96, 75, newer.containsKey(i.pack.id) ? p.sunrise(96, 80, 1f) : soft, 0);
                if (now) p.icon(Look.Icon.CHECK, w - 18, 18, 15, Look.TEXT);
                if (at == null) return;
                if (i.pack.from == null) {
                    p.dot(Look.Icon.TRASH, w - 25, 72, at, false);
                    p.dot(Look.Icon.FOLDER, w - 61, 72, at, false);
                    if (newer.containsKey(i.pack.id)) p.dot(Look.Icon.REFRESH, w - 97, 72, at, true);
                } else p.dot(Look.Icon.FOLDER, w - 25, 72, at, false);
                return;
            }
            p.text(p.trim(i.hit.title(), Look.MEDIUM, 16f, room - (mine != null ? 20 : 0)), Look.MEDIUM, 16f, 96, 31, Look.TEXT, 0);
            if (mine != null) p.icon(Look.Icon.CHECK, w - 18, 18, 15, Look.TEXT);
            p.lines(i.hit.text(), Look.BODY, 12f, 96, 49, room, 15, 2, Look.white(165), 0);
            p.text(p.trim(facts(i.hit), Look.MEDIUM, 12f, room), Look.MEDIUM, 12f, 96, 84, Look.white(205), 0);
        }
    };

    PackPage(Look.Air air, Consumer<Pack> pick, Consumer<Path> file, Runnable closed) {
        super(air, "Modpacks", closed);
        this.pick = pick;
        this.file = file;
        wait.setRepeats(false);
        list.scroll.getVerticalScrollBar().addAdjustmentListener(e -> { if (list.scroll.atEnd()) further(); });
        for (JComponent c : List.of(search, tabs, open, list.scroll)) add(c);
    }

    void open(Window over, Pack now) {
        chosen = now;
        fit(over);
        List<Pack> mine = Pack.all();
        tab = mine.isEmpty() ? 1 : 0;
        search.setText("");
        newer.clear();
        look();
        show(over);
        updates(mine);
    }

    @Override
    JComponent first() { return search; }

    @Override
    void arrange(Rectangle r) {
        int find = Math.min(270, r.width - 330);
        search.setBounds(r.x + r.width - PAD - 36 - 12 - find, r.y + 18, find, 40);
        tabs.setBounds(r.x + PAD, r.y + 76, tabs.need(), 34);
        Dimension d = open.getPreferredSize();
        open.setBounds(r.x + r.width - PAD - d.width, r.y + 75, d.width, 36);
        list.place(r.x + PAD, r.y + HEAD, r.width - 2 * PAD, r.height - HEAD - 1, 330);
    }

    @Override
    void draw(Look.Pen p, Rectangle r) {
        p.along(r.x + 1, r.y + HEAD - 1, r.width - 2, Look.white(26));
        if (list.model.isEmpty()) p.lines(note, Look.BODY, 14.5f, r.x + r.width / 2.0, r.y + HEAD + 80, 460, 22, 5, Look.white(195), 0.5);
    }

    private static String facts(Modrinth.Hit h) {
        String mc = h.versions().stream().filter(v -> v.matches("[\\d.]+")).max(Kit::compare).orElse("");
        List<String> l = h.loaders().stream().map(x -> Loader.of(x, Loader.FABRIC).label).toList();
        return (mc.isEmpty() ? "" : mc + "  ·  ") + (l.isEmpty() ? "" : String.join(", ", l) + "  ·  ") + Modrinth.count(h.downloads()) + " downloads";
    }

    private void typed() { wait.restart(); }

    /** Shows the player's own ones, or asks Modrinth. */
    private void look() {
        String q = search.said();
        asked++;
        busy = false;
        List<Pack> mine = Pack.all();
        Map<String, Pack> byProject = new HashMap<>();
        for (Pack p : mine) if (p.project != null) byProject.put(p.project, p);
        have = byProject;
        tabs.set(q.isEmpty() ? tab : -1);
        open.setVisible(tab == 0 && q.isEmpty());
        if (q.isEmpty() && tab == 0) {
            note = "Nothing here yet. Pick one under Popular. Packs of the CurseForge app and of Prism Launcher on this computer show up here by themselves.";
            list.fill(mine.stream().map(p -> new Item(p, null)).toList(), null);
            repaint();
            return;
        }
        note = "Looking at Modrinth…";
        all = Integer.MAX_VALUE;
        list.fill(List.of(), null);
        further();
        repaint();
    }

    private void further() {
        String q = search.said();
        if (busy || q.isEmpty() && tab == 0 || list.model.size() >= all) return;
        busy = true;
        int mine = asked, from = list.model.size();
        String kind = q.isEmpty() ? KINDS[tab] : null;
        new Thread(() -> {
            Modrinth.Found f = null;
            try {
                f = Modrinth.search("modpack", q, kind, null, null, from);
            } catch (IOException | InterruptedException e) {
                System.err.println("modpacks: " + e);
            }
            Modrinth.Found got = f;
            SwingUtilities.invokeLater(() -> {
                if (mine != asked) return;
                busy = false;
                all = got == null ? 0 : got.all();
                note = got == null ? "Modrinth can't be reached right now. Try again in a minute." : "Nothing called that.";
                if (got != null) list.more(got.hits().stream().map(h -> new Item(null, h)).toList());
                repaint();
            });
        }, "modpacks").start();
    }

    /** Finds out which version of it to take, then it is the chosen one. */
    private void take(Modrinth.Hit h) {
        if (have.containsKey(h.id())) {
            close();
            pick.accept(have.get(h.id()));
            return;
        }
        int mine = ++asked;
        note = "Getting to know " + h.title() + "…";
        list.fill(List.of(), null);
        repaint();
        new Thread(() -> {
            Pack got = null;
            try {
                Object v = Modrinth.best(Modrinth.all(h.id()));
                if (v != null) got = Pack.of(h, v);
            } catch (IOException | InterruptedException e) {
                System.err.println("modpack: " + e);
            }
            Pack p = got;
            SwingUtilities.invokeLater(() -> {
                if (mine != asked) return;
                if (p == null) note = "That didn't work. Try again in a minute.";
                else {
                    close();
                    pick.accept(p);
                }
                repaint();
            });
        }, "modpack").start();
    }

    /** Looks for newer versions of the player's own packs, quietly. */
    private void updates(List<Pack> mine) {
        new Thread(() -> {
            for (Pack p : mine) {
                if (p.project == null || p.from != null || !p.ready()) continue;
                try {
                    Object v = Modrinth.best(Modrinth.all(p.project));
                    if (v == null || Kit.Json.str(v, "id").equals(p.version)) continue;
                    SwingUtilities.invokeLater(() -> {
                        newer.put(p.id, v);
                        list.repaint();
                    });
                } catch (IOException | InterruptedException ignored) { }
            }
        }, "updates").start();
    }

    private void renew(Pack p) {
        p.take(newer.remove(p.id));
        try {
            p.save();
        } catch (IOException ignored) { }
        close();
        pick.accept(p);
    }

    private void folder(Pack p) {
        try {
            java.nio.file.Files.createDirectories(p.folder);
            Desktop.getDesktop().open(p.folder.toFile());
        } catch (IOException | RuntimeException ignored) { }
    }

    private void delete(Pack p) {
        if (!Look.ask((Frame) SwingUtilities.getWindowAncestor(this), "Delete " + p.name + "?\nIts worlds go too. You can get it all back from the recycle bin.", "Delete", "Keep it", false)) return;
        try {
            p.delete();
        } catch (IOException e) {
            note = "It can't be deleted while it is open.";
        }
        look();
    }

    private void file() {
        FileDialog d = new FileDialog((Frame) SwingUtilities.getWindowAncestor(this), "Open a modpack", FileDialog.LOAD);
        d.setFile("*.mrpack");
        d.setVisible(true);
        if (d.getFile() == null) return;
        close();
        file.accept(Path.of(d.getDirectory(), d.getFile()));
    }
}
