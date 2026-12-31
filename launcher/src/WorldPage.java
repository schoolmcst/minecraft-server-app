// The worlds of what is chosen: a copy of one with a click, bringing a copy back, and throwing one out.

import java.awt.*;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import javax.swing.*;

final class WorldPage extends Page {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a", Locale.ENGLISH);

    private final Tabs tabs = new Tabs(List.of("Worlds", "Backups"), i -> {
        tab = i;
        look();
    });
    private final java.util.function.Consumer<Worlds.World> play;
    private final Look.Btn folder = new Look.Btn("", Look.Icon.FOLDER, false, this::folder);
    private Setup setup;
    private int tab;
    private String note = "", said;
    private boolean bad;
    private final Map<java.nio.file.Path, Double> busy = new HashMap<>();

    private final Grid<Worlds.World> list = new Grid<>("Worlds", 88) {
        @Override
        String name(Worlds.World w) { return w.name; }

        @Override
        void press(Worlds.World it, Point at, double w) {
            boolean goes = goes(it);
            if (w > 0 && at.x > w - 48) delete(it);
            else if (w > 0 && at.x > w - 86 || !goes) {
                if (it.copy) back(it);
                else save(it);
            } else {
                close();
                play.accept(it);
            }
        }

        @Override
        void tile(Look.Pen p, Worlds.World it, double w, double h, Point at, boolean keys) {
            p.tile(w, h, at != null, false, keys);
            p.photo(it.icon(), 14, 14, 60, it.copy ? Look.Icon.SAVE : Look.Icon.GLOBE, this::repaint);
            boolean goes = goes(it);
            double room = w - 90 - (goes ? 134 : 100);
            p.text(p.trim(it.name, Look.MEDIUM, 15.5f, room), Look.MEDIUM, 15.5f, 90, 33, Look.TEXT, 0);
            p.text(p.trim(DAY.format(Instant.ofEpochMilli(it.played).atZone(ZoneId.systemDefault())), Look.BODY, 12.5f, room), Look.BODY, 12.5f, 90, 53, Look.white(165), 0);
            p.text(p.trim(String.join("  ·  ", java.util.stream.Stream.of(it.mode, it.game == null ? "" : it.game, Worlds.large(it.size)).filter(x -> !x.isEmpty()).toList()), Look.BODY, 12.5f, room), Look.BODY, 12.5f, 90, 71, Look.white(165), 0);
            Double far = busy.get(it.at);
            if (far != null) p.pie(w - 68, h / 2, 13, far);
            else p.dot(it.copy ? Look.Icon.REFRESH : Look.Icon.SAVE, w - 68, h / 2, at, at != null && at.x > w - 86 && at.x <= w - 48);
            if (goes) p.dot(Look.Icon.PLAY, w - 106, h / 2, at, at != null && at.x <= w - 86);
            p.dot(Look.Icon.TRASH, w - 30, h / 2, at, false);
        }
    };

    WorldPage(Look.Air air, java.util.function.Consumer<Worlds.World> play, Runnable closed) {
        super(air, "Worlds", closed);
        this.play = play;
        folder.setToolTipText("Open the folder");
        folder.getAccessibleContext().setAccessibleName("Open the folder");
        for (JComponent c : List.of(tabs, folder, list.scroll)) add(c);
    }

    /** Whether a click can go straight into it. */
    private boolean goes(Worlds.World w) { return !w.copy && w.enters() && Jump.worlds(setup.game.id); }

    void open(Window over, Setup s) {
        setup = s;
        title = s.pack != null ? "Worlds in " + s.pack.name : s.apart() ? "Worlds in " + s.loader.label + " " + s.game.id : "Worlds";
        tab = 0;
        said = null;
        look();
        show(over);
    }

    @Override
    JComponent first() { return list; }

    @Override
    void arrange(Rectangle r) {
        tabs.setBounds(r.x + PAD, r.y + 76, tabs.need() + 30, 34);
        folder.setBounds(r.x + r.width - PAD - 36, r.y + 75, 36, 36);
        list.place(r.x + PAD, r.y + HEAD, r.width - 2 * PAD, r.height - HEAD - 1, 340);
    }

    @Override
    void draw(Look.Pen p, Rectangle r) {
        p.along(r.x + 1, r.y + HEAD - 1, r.width - 2, Look.white(26));
        p.text(p.trim(said != null ? said : tab == 0 ? Jump.worlds(setup.game.id) ? "Click a world to play it. The arrow makes a copy." : "The arrow makes a copy you can come back to." : "The arrow brings it back as a world of its own.", Look.BODY, 13f, r.width - 2 * PAD - tabs.getWidth() - 80), Look.BODY, 13f, tabs.getX() + tabs.getWidth() + 18, r.y + 98,
                bad ? Look.WARN : Look.white(said != null ? 230 : 150), 0);
        if (list.model.isEmpty()) p.lines(note, Look.BODY, 14.5f, r.x + r.width / 2.0, r.y + HEAD + 80, 460, 22, 5, Look.white(195), 0.5);
    }

    private void look() {
        tabs.set(tab);
        List<Worlds.World> now = tab == 0 ? Worlds.all(setup) : Worlds.copiesOf(setup);
        note = tab == 0 ? "No worlds here yet." : "No backups yet. Make one under Worlds, with the arrow next to a world.";
        list.fill(now, null);
        repaint();
        if (tab != 0) return;
        new Thread(() -> { // counting takes a moment with large worlds
            for (Worlds.World w : now) {
                w.size = Worlds.size(w.at);
                list.repaint();
            }
        }, "worlds").start();
    }

    private interface Work { void run() throws IOException; }

    private void work(Worlds.World w, Work what, String done) {
        if (busy.containsKey(w.at)) return;
        busy.put(w.at, 0.0);
        said = null;
        repaint();
        new Thread(() -> {
            IOException e = null;
            try {
                what.run();
            } catch (IOException x) {
                e = x;
            }
            IOException wrong = e;
            SwingUtilities.invokeLater(() -> {
                busy.remove(w.at);
                bad = wrong != null;
                said = wrong == null ? done : wrong.getMessage();
                look();
            });
        }, "world").start();
    }

    private void far(Worlds.World w, double d) {
        SwingUtilities.invokeLater(() -> {
            busy.computeIfPresent(w.at, (k, v) -> d);
            list.repaint();
        });
    }

    private void save(Worlds.World w) { work(w, () -> Worlds.save(setup, w, d -> far(w, d)), "Copied " + w.name + ". It is under Backups."); }

    private void back(Worlds.World w) { work(w, () -> Worlds.back(setup, w, d -> far(w, d)), w.name + " is back. It is under Worlds."); }

    private void delete(Worlds.World w) {
        if (!Look.ask((Frame) SwingUtilities.getWindowAncestor(this), "Delete " + w.name + (w.copy ? " from your backups?" : "?") + "\nIt goes to the recycle bin.", "Delete", "Keep it", false)) return;
        bad = false;
        said = null;
        try {
            Worlds.delete(w);
        } catch (IOException e) {
            bad = true;
            said = e.getMessage();
        }
        look();
    }

    private void folder() {
        try {
            java.nio.file.Path p = tab == 0 ? Worlds.saves(setup) : Worlds.copies(setup);
            Files.createDirectories(p);
            Desktop.getDesktop().open(p.toFile());
        } catch (IOException | RuntimeException ignored) { }
    }
}
