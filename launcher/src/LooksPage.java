// Shaders and texture packs with large pictures: one click gets one from Modrinth and switches it on.

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.Timer;

final class LooksPage extends Page {
    private static final List<List<String>> NAMES = List.of(List.of("Yours", "Popular", "Realistic", "Cartoon", "Fantasy", "Slow PCs"), List.of("Yours", "Popular", "Realistic", "Simple", "Themed", "Mobs", "Menus", "Small ones"));
    private static final String[][] FIND = {{null, null, "realistic", "cartoon", "fantasy", "potato"}, {null, null, "realistic", "simplistic", "themed", "entities", "gui", "tweaks"}};

    /** One in the folder, or one that the search found. */
    private record Tile(Looks.Item mine, Modrinth.Hit hit) { }

    private final Runnable boost; // shaders need the mods that come with the FPS boost
    private final Search search = new Search("Search", this::typed, this::close);
    private final Tabs kinds = new Tabs(List.of("Shaders", "Textures"), i -> show(Looks.Kind.values()[i]));
    private final Tabs[] tabs = new Tabs[2];
    private final Look.Btn folder = new Look.Btn("", Look.Icon.FOLDER, false, this::folder);
    private final Timer wait = new Timer(300, e -> look()), fade = new Timer(6000, e -> say(null, false));
    private Setup setup;
    private Looks.Kind kind = Looks.Kind.SHADER;
    private int tab, asked, all;
    private boolean busy, bad, able = true;
    private String note = "", said;
    private List<Looks.Item> mine = List.of();
    private final Map<String, Double> coming = new HashMap<>(); // projects that are being downloaded, and how far they are

    private final Grid<Tile> list = new Grid<>("Shaders and textures", 196) {
        private static final int PIC = 128;

        @Override
        String name(Tile i) { return i.mine != null ? i.mine.name + (i.mine.on ? ", on" : ", off") : title(i.hit); }

        @Override
        void press(Tile i, Point at, double w) {
            Looks.Item have = i.mine != null ? i.mine : have(i.hit);
            if (have == null) get(i.hit);
            else if (i.mine != null && w > 0 && at.y < 46 && at.x > w - 46) out(i.mine);
            else turn(have);
        }

        @Override
        void tile(Look.Pen p, Tile i, double w, double h, Point at, boolean keys) {
            Looks.Item have = i.mine != null ? i.mine : have(i.hit);
            boolean on = have != null && have.on;
            p.tile(w, h, at != null, on, keys);
            String from = i.mine != null ? i.mine.picture : i.hit.picture() != null ? i.hit.picture() : i.hit.icon();
            int x0 = p.atX(8), y0 = p.atY(8);
            BufferedImage b = Pictures.get(from, p.atX(w - 8) - x0, p.atY(8 + PIC) - y0, 10 * p.k, this::repaint);
            if (b != null) p.g.drawImage(b, x0, y0, null);
            else {
                p.round(8, 8, w - 16, PIC, 10, Look.white(14));
                p.icon(kind == Looks.Kind.SHADER ? Look.Icon.SPARKLE : Look.Icon.BRUSH, w / 2, 8 + PIC / 2.0, 30, Look.white(80));
            }
            double room = w - 14 - 62;
            String name = i.mine != null ? i.mine.name : title(i.hit);
            p.text(p.trim(name, Look.MEDIUM, 14.5f, room), Look.MEDIUM, 14.5f, 14, PIC + 33, Look.TEXT, 0);
            p.text(p.trim(have != null ? on ? "On" : "Off" : Modrinth.count(i.hit.downloads()) + " downloads", Look.BODY, 12.5f, room), Look.BODY, 12.5f, 14, PIC + 52, Look.white(on ? 230 : 160), 0);
            Double far = i.hit == null ? null : coming.get(i.hit.id());
            double cy = PIC + 8 + (h - PIC - 8) / 2;
            if (far != null) p.pie(w - 32, cy, 13, far);
            else if (have != null) Look.toggle(p, w - 54, cy - 11, on ? 1 : 0, true);
            else p.dot(Look.Icon.PLUS, w - 32, cy, at, at != null);
            if (i.mine != null && at != null) {
                p.round(w - 43, 13, 30, 30, 15, Look.night(170));
                p.dot(Look.Icon.TRASH, w - 28, 28, at, false);
            }
        }
    };

    LooksPage(Look.Air air, Runnable boost, Runnable closed) {
        super(air, "", closed);
        this.boost = boost;
        wait.setRepeats(false);
        fade.setRepeats(false);
        for (int k = 0; k < 2; k++) {
            tabs[k] = new Tabs(NAMES.get(k), i -> {
                tab = i;
                search.setText("");
                look();
            });
            add(tabs[k]);
        }
        folder.setToolTipText("Open the folder");
        folder.getAccessibleContext().setAccessibleName("Open the folder");
        list.scroll.getVerticalScrollBar().addAdjustmentListener(e -> { if (list.scroll.atEnd()) further(); });
        for (JComponent c : List.of(search, kinds, folder, list.scroll)) add(c);
    }

    void open(Window over, Setup s) {
        setup = s;
        able = s.mods() != null;
        fit(over);
        show(able ? kind : Looks.Kind.TEXTURE);
        show(over);
        new Thread(() -> {
            try {
                boolean yes = Looks.able(s);
                SwingUtilities.invokeLater(() -> {
                    if (s != setup || yes == able) return;
                    able = yes;
                    if (kind == Looks.Kind.SHADER) look();
                });
            } catch (InterruptedException ignored) { }
        }, "shaders").start();
    }

    @Override
    JComponent first() { return search; }

    @Override
    int most() { return 900; }

    @Override
    void arrange(Rectangle r) {
        kinds.setBounds(r.x + PAD, r.y + 18, kinds.need() + 40, 40);
        int find = Math.min(240, r.width - 460);
        search.setBounds(r.x + r.width - PAD - 36 - 12 - find, r.y + 18, find, 40);
        for (Tabs t : tabs) t.setBounds(r.x + PAD, r.y + 76, Math.min(t.need(), r.width - 2 * PAD - 48), 34);
        folder.setBounds(r.x + r.width - PAD - 36, r.y + 75, 36, 36);
        list.place(r.x + PAD, r.y + HEAD, r.width - 2 * PAD, r.height - HEAD - 1, 236);
    }

    @Override
    void draw(Look.Pen p, Rectangle r) {
        p.along(r.x + 1, r.y + HEAD - 1, r.width - 2, Look.white(26));
        if (list.model.isEmpty()) p.lines(note, Look.BODY, 14.5f, r.x + r.width / 2.0, r.y + HEAD + 80, 460, 22, 5, Look.white(195), 0.5);
    }

    /** What happened lies over the tiles for a moment. */
    @Override
    protected void paintChildren(Graphics g) {
        super.paintChildren(g);
        if (said == null) return;
        Look.Pen p = new Look.Pen(g);
        double w = Math.min(page.width - 80, p.wide(Look.BODY, 14f, said) + 44), x = page.x + (page.width - w) / 2, y = page.y + page.height - 62;
        p.round(x, y, w, 42, 14, bad ? new Color(48, 16, 30, 245) : new Color(24, 26, 52, 245));
        p.ring(x, y, w, 42, 14, 1, bad ? Look.WARN : Look.white(110));
        p.text(p.trim(said, Look.BODY, 14f, w - 30), Look.BODY, 14f, page.x + page.width / 2.0, y + 26, Look.TEXT, 0.5);
        p.done();
    }

    private void say(String s, boolean wrong) {
        said = s;
        bad = wrong;
        fade.stop();
        if (s != null) fade.start();
        repaint();
    }

    private void show(Looks.Kind k) {
        kind = k;
        kinds.set(k.ordinal());
        for (int i = 0; i < 2; i++) tabs[i].setVisible(i == k.ordinal());
        search.setText("");
        said = null;
        mine = Looks.in(setup, k);
        tab = mine.isEmpty() ? 1 : 0;
        look();
        Setup s = setup;
        if (mine.stream().anyMatch(i -> i.project == null)) new Thread(() -> { // those that were there before OXYGEN
            try {
                if (!Looks.learn(s, k)) return;
                SwingUtilities.invokeLater(() -> {
                    if (s != setup || k != kind) return;
                    mine = Looks.in(s, k);
                    if (tab == 0 && search.said().isEmpty()) look();
                    else list.repaint();
                });
            } catch (IOException | InterruptedException ignored) { }
        }, "looks").start();
    }

    private String title(Modrinth.Hit h) { return kind == Looks.Kind.SHADER ? Looks.brief(h.title()) : h.title(); }

    private Looks.Item have(Modrinth.Hit h) {
        for (Looks.Item i : mine) if (h.id().equals(i.project)) return i;
        return null;
    }

    private void typed() { wait.restart(); }

    private void look() {
        String q = search.said();
        asked++;
        busy = false;
        tabs[kind.ordinal()].set(q.isEmpty() ? tab : -1);
        if (kind == Looks.Kind.SHADER && !able) {
            note = setup.mods() == null ? "Vanilla can't show shaders. Pick OXYGEN or Fabric under Play, then come back." : "Nothing shows shaders on " + (setup.pack != null ? "this modpack" : setup.loader.label + " " + setup.game.id) + " yet. OXYGEN, Fabric and NeoForge can.";
            list.fill(List.of(), null);
            all = 0;
        } else if (q.isEmpty() && tab == 0) {
            note = kind == Looks.Kind.SHADER ? "No shaders here yet. Pick one under Popular." : "No texture packs here yet. Pick some under Popular.";
            list.fill(mine.stream().map(i -> new Tile(i, null)).toList(), null);
            all = 0;
        } else {
            note = "Looking at Modrinth…";
            all = Integer.MAX_VALUE;
            list.fill(List.of(), null);
            further();
        }
        repaint();
    }

    private void further() {
        String q = search.said();
        if (busy || list.model.size() >= all) return;
        busy = true;
        int now = asked, from = list.model.size();
        String find = q.isEmpty() ? FIND[kind.ordinal()][tab] : null, type = kind.type, mc = setup.game.id;
        new Thread(() -> {
            Modrinth.Found f = null;
            try {
                f = Modrinth.search(type, q, find, null, mc, from);
            } catch (IOException | InterruptedException e) {
                System.err.println("looks: " + e);
            }
            Modrinth.Found got = f;
            SwingUtilities.invokeLater(() -> {
                if (now != asked) return;
                busy = false;
                all = got == null ? 0 : got.all();
                note = got == null ? "Modrinth can't be reached right now. Try again in a minute." : "Nothing called that for Minecraft " + mc + ".";
                if (got != null) list.more(got.hits().stream().map(h -> new Tile(null, h)).toList());
                repaint();
            });
        }, "looks").start();
    }

    private void after(String done, IOException wrong) {
        mine = Looks.in(setup, kind);
        if (tab == 0 && search.said().isEmpty()) {
            asked++;
            list.fill(mine.stream().map(i -> new Tile(i, null)).toList(), null);
        } else list.repaint();
        say(wrong == null ? done : wrong instanceof java.nio.file.FileSystemException ? "Close Minecraft first. It still uses this file." : wrong.getMessage() == null ? "That didn't work." : wrong.getMessage(), wrong != null);
        if (wrong == null && kind == Looks.Kind.SHADER) boost.run();
    }

    private void turn(Looks.Item i) {
        boolean on = !i.on;
        try {
            Looks.turn(setup, kind, i.file.getFileName().toString(), on);
            after(on ? i.name + " is on the next time you play." : null, null);
        } catch (IOException e) {
            after(null, e);
        }
    }

    private void out(Looks.Item i) {
        if (!Look.ask((Frame) SwingUtilities.getWindowAncestor(this), "Throw out " + i.name + "?\nIt goes to the recycle bin.", "Throw out", "Keep it", true)) return;
        try {
            Looks.remove(setup, kind, i);
            after(null, null);
        } catch (IOException e) {
            after(null, e);
        }
    }

    private void get(Modrinth.Hit h) {
        if (coming.containsKey(h.id())) return;
        coming.put(h.id(), 0.0);
        list.repaint();
        Setup s = setup;
        Looks.Kind k = kind;
        new Thread(() -> {
            IOException bad = null;
            try {
                Looks.get(s, k, h, d -> SwingUtilities.invokeLater(() -> {
                    coming.computeIfPresent(h.id(), (x, y) -> d);
                    list.repaint();
                }));
            } catch (IOException e) {
                bad = e;
            } catch (InterruptedException ignored) { }
            IOException why = bad;
            SwingUtilities.invokeLater(() -> {
                coming.remove(h.id());
                if (s == setup && k == kind) after(title(h) + " is on the next time you play.", why);
            });
        }, "look").start();
    }

    private void folder() {
        try {
            Files.createDirectories(Looks.folder(setup, kind));
            Desktop.getDesktop().open(Looks.folder(setup, kind).toFile());
        } catch (IOException | RuntimeException e) {
            say("The folder can't be opened.", true);
        }
    }
}
