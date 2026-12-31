// The player's servers: who is on each of them right now, and one click to be there, with the Minecraft version that it wants.

import java.awt.*;
import java.io.IOException;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.Timer;

final class ServerPage extends Page {
    private final Consumer<Servers.Server> join;
    private final Look.Btn add = new Look.Btn("Add server", Look.Icon.PLUS, false, () -> form(true)), keep = new Look.Btn("Add", null, false, this::keep), no = new Look.Btn("Cancel", null, false, () -> form(false));
    private final Look.Btn again = new Look.Btn("", Look.Icon.REFRESH, false, this::ask);
    private final Search address = new Search(Look.Icon.GLOBE, "Address", () -> { }, () -> form(false)), called = new Search(Look.Icon.RACK, "Name", () -> { }, () -> form(false));
    private final Timer wait = new Timer(30_000, e -> ask()); // somebody may come or go
    private Catalog catalog;
    private Setup setup;
    private boolean adding;
    private String wrong;
    private int asked;

    private final Grid<Servers.Server> list = new Grid<>("Servers", 88) {
        @Override
        String name(Servers.Server v) { return v.name + ", " + v.who(); }

        @Override
        void press(Servers.Server v, Point at, double w) {
            if (w > 0 && at.x > w - 48) out(v);
            else {
                close();
                join.accept(v);
            }
        }

        @Override
        void tile(Look.Pen p, Servers.Server v, double w, double h, Point at, boolean keys) {
            p.tile(w, h, at != null, false, keys);
            p.photo(v.icon == null ? null : "base64:" + v.icon, 14, 14, 60, Look.Icon.RACK, this::repaint);
            double room = w - 90 - 100;
            p.text(p.trim(v.name, Look.MEDIUM, 15.5f, room), Look.MEDIUM, 15.5f, 90, 33, Look.TEXT, 0);
            Ping.Status s = v.now;
            String who = v.asked ? v.who() : "Asking…", time = s != null && s.ms() >= 0 ? "  ·  " + s.ms() + " ms" : "";
            if (p.wide(Look.BODY, 12.5f, who + time) <= room - 14) who += time;
            Color dot = dot(v);
            if (dot != null) p.round(90, 45.5, 8, 8, 4, dot);
            p.text(p.trim(who, Look.BODY, 12.5f, room - 14), Look.BODY, 12.5f, dot == null ? 90 : 104, 53.5, Look.white(205), 0);
            Setup with = Servers.fit(catalog, setup, s);
            String more = s == null ? v.ip : with.game != setup.game ? "Starts Minecraft " + with.game.id + " for it" : s.said().isEmpty() ? v.ip : s.said();
            p.text(p.trim(more, Look.BODY, 12.5f, room), Look.BODY, 12.5f, 90, 72, Look.white(140), 0);
            p.dot(Look.Icon.PLAY, w - 68, h / 2, at, at != null && at.x <= w - 48);
            p.dot(Look.Icon.TRASH, w - 30, h / 2, at, false);
        }
    };

    ServerPage(Look.Air air, Consumer<Servers.Server> join, Runnable closed) {
        super(air, "Servers", closed);
        this.join = join;
        keep.usual = true;
        again.setToolTipText("Ask again who is playing");
        again.getAccessibleContext().setAccessibleName("Ask again");
        address.addActionListener(e -> keep());
        called.addActionListener(e -> keep());
        for (JComponent c : List.of(address, called, keep, no, add, again, list.scroll)) add(c);
    }

    /** Green when somebody is there to play with. */
    static Color dot(Servers.Server v) { return !v.asked ? null : v.now == null ? new Color(0xFF7A70) : v.now.online() > 0 ? Look.MINT : Look.white(150); }

    void open(Window over, Catalog c, Setup s, boolean adding) {
        catalog = c;
        setup = s;
        title = s.pack != null ? "Servers in " + s.pack.name : s.apart() ? "Servers in " + s.loader.label + " " + s.game.id : "Servers";
        list.fill(Servers.all(s), null);
        address.setText("");
        called.setText("");
        this.adding = false;
        form(adding || list.model.isEmpty());
        show(over);
        ask();
        wait.start();
    }

    @Override
    JComponent first() { return adding ? address : list; }

    @Override
    void close() {
        wait.stop();
        super.close();
    }

    @Override
    void back() {
        if (adding && !list.model.isEmpty()) form(false);
        else close();
    }

    @Override
    void arrange(Rectangle r) {
        int x = r.x + PAD, y = r.y + 74, right = r.x + r.width - PAD;
        Dimension d = keep.getPreferredSize(), n = no.isVisible() ? no.getPreferredSize() : new Dimension(-10, 38);
        int room = right - x - d.width - n.width - 30;
        address.setBounds(x, y, room * 56 / 100, 38);
        called.setBounds(x + room * 56 / 100 + 10, y, room - room * 56 / 100, 38);
        keep.setBounds(right - d.width - n.width - 10, y, d.width, d.height);
        no.setBounds(right - n.width, y, n.width, n.height);
        d = add.getPreferredSize();
        again.setBounds(right - 38, y, 38, 38);
        add.setBounds(right - 38 - 10 - d.width, y, d.width, d.height);
        list.place(r.x + PAD, r.y + HEAD, r.width - 2 * PAD, r.height - HEAD - 1, 340);
    }

    @Override
    void draw(Look.Pen p, Rectangle r) {
        p.along(r.x + 1, r.y + HEAD - 1, r.width - 2, Look.white(26));
        if (!adding) p.text(p.trim(wrong != null ? wrong : "The same list as in the game. Click one and you're in.", Look.BODY, 13f, add.getX() - r.x - PAD - 16), Look.BODY, 13f, r.x + PAD, r.y + 98, wrong != null ? Look.WARN : Look.white(160), 0);
        if (list.model.isEmpty()) p.lines(wrong != null ? wrong : "Type in the address of a server. It's in the game's list, too, then.", Look.BODY, 14.5f, r.x + r.width / 2.0, r.y + HEAD + 80, 460, 22, 5, wrong != null ? Look.WARN : Look.white(195), 0.5);
    }

    private void form(boolean on) {
        adding = on;
        for (JComponent c : List.of(address, called, keep, no)) c.setVisible(on);
        for (JComponent c : List.of(add, again)) c.setVisible(!on);
        no.setVisible(on && !list.model.isEmpty());
        doLayout();
        if (on && isVisible()) address.requestFocusInWindow();
        else if (isVisible()) list.requestFocusInWindow();
        repaint();
    }

    private void keep() {
        String ip = address.said().replaceFirst("^\\w+://", "").replaceFirst("/.*$", ""), name = called.said();
        if (ip.isEmpty() || ip.contains(" ")) {
            address.requestFocusInWindow();
            return;
        }
        wrong = null;
        try {
            Servers.add(setup, name.isEmpty() ? ip : name, ip);
        } catch (IOException e) {
            wrong = "The list of servers can't be written right now.";
        }
        address.setText("");
        called.setText("");
        list.fill(Servers.all(setup), null);
        form(false);
        ask();
    }

    private void out(Servers.Server v) {
        if (!Look.ask((Frame) SwingUtilities.getWindowAncestor(this), "Take " + v.name + " off your list?", "Take it off", "Keep it", false)) return;
        wrong = null;
        try {
            Servers.remove(setup, v);
        } catch (IOException e) {
            wrong = "The list of servers can't be written right now.";
        }
        list.fill(Servers.all(setup), null);
        form(list.model.isEmpty());
    }

    /** Asks all of them at once. */
    private void ask() {
        int mine = ++asked;
        String mc = setup.game.id;
        for (int i = 0; i < Math.min(60, list.model.size()); i++) {
            Servers.Server v = list.model.get(i);
            Thread.ofVirtual().start(() -> {
                Servers.ask(v, mc);
                SwingUtilities.invokeLater(() -> { if (mine == asked) list.repaint(); });
            });
        }
    }
}
