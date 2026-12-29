// Picking a Minecraft version: all of them as tiles. The row above them says what to play it with. Versions that belong together have
// a cube in the same color; the ones with OXYGEN's own menus have it in OXYGEN's colors.

import java.awt.*;
import java.awt.event.KeyEvent;
import java.util.*;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.*;

final class Versions extends Page {
    private static final Color[] FAMILIES = {new Color(0xFF7A66), new Color(0x5BB8FF), new Color(0x5FD7A3), new Color(0xFFB84D), new Color(0x9B86FF), new Color(0x45C7C7), new Color(0xF576B4), new Color(0xA6D65C)};
    private static final Pattern FAMILY = Pattern.compile("\\d+\\.\\d+|\\d\\dw|[abc]\\d\\.\\d");
    private static final Map<String, Integer> KNOWN = new HashMap<>();
    private static final Catalog.Kind[] KINDS = Catalog.Kind.values();

    private final BiConsumer<Loader, Catalog.Version> pick;
    private final Search search = new Search("Search", this::refill, this::close);
    private final Tabs loaders = new Tabs(Arrays.stream(Loader.CHOICE).map(l -> l.label).toList(), i -> look(Loader.CHOICE[i]));
    private final Tabs kinds = new Tabs(List.of("Releases", "Snapshots", "Old"), i -> {
        kind = KINDS[i];
        refill();
    });
    /** Forge's makers live from the page that people normally download it from, and ask everybody who leaves that out to point here. */
    private final Look.Btn forge = new Look.Btn("Support Forge", null, false, () -> {
        try {
            Desktop.getDesktop().browse(java.net.URI.create("https://www.patreon.com/LexManos/"));
        } catch (java.io.IOException | RuntimeException ignored) { } // no browser
    });
    private final Grid<Catalog.Version> list = new Grid<>("Minecraft versions", 72) {
        @Override
        String name(Catalog.Version v) { return v.id; }

        @Override
        void press(Catalog.Version v, Point at, double w) { take(v); }

        @Override
        void tile(Look.Pen p, Catalog.Version v, double w, double h, Point at, boolean keys) {
            boolean now = v == chosen && loader == had, over = at != null;
            p.tile(w, h, over, now, keys);
            p.cube(28, h / 2 - (over ? 2 : 0), 31, cube(loader, v));
            double room = w - 56 - 12;
            float size = 16.5f;
            while (size > 12.5f && p.wide(Look.MEDIUM, size, v.id) > room) size -= 1;
            p.text(p.trim(v.id, Look.MEDIUM, size, room), Look.MEDIUM, size, 55, h / 2 - 1, Look.TEXT, 0);
            p.text(day(v.date), Look.BODY, 12f, 55, h / 2 + 16, Look.white(now ? 210 : 150), 0);
            if (now) p.icon(Look.Icon.CHECK, w - 16, 16, 14, Look.TEXT);
        }
    };
    private Catalog catalog;
    private Catalog.Version chosen;
    private Loader loader = Loader.OXYGEN, had = Loader.OXYGEN; // what is being looked at, and what was chosen before
    private Catalog.Kind kind = Catalog.Kind.RELEASE;

    Versions(Look.Air air, BiConsumer<Loader, Catalog.Version> pick, Runnable closed) {
        super(air, "Choose a version", closed);
        this.pick = pick;
        search.addActionListener(e -> { if (!list.model.isEmpty()) take(search.said().isEmpty() && list.getSelectedValue() != null ? list.getSelectedValue() : list.model.get(0)); });
        search.registerKeyboardAction(e -> list.requestFocusInWindow(), KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), WHEN_FOCUSED);
        for (JComponent c : List.of(search, loaders, kinds, forge, list.scroll)) add(c);
    }

    void open(Window over, Catalog c, Loader l, Catalog.Version now) {
        catalog = c;
        chosen = now;
        loader = had = l;
        kind = now == null ? Catalog.Kind.RELEASE : now.kind;
        fit(over);
        search.setText("");
        refill();
        show(over);
    }

    @Override
    JComponent first() { return search; }

    private void take(Catalog.Version v) {
        if (v == null) return;
        close();
        pick.accept(loader, v);
    }

    private void look(Loader l) {
        loader = l;
        if (l != Loader.VANILLA && l != Loader.FABRIC || l == Loader.FABRIC && kind == Catalog.Kind.OLD) kind = Catalog.Kind.RELEASE;
        refill();
    }

    private void refill() {
        if (catalog == null) return;
        String q = search.said().toLowerCase(Locale.ROOT);
        List<Catalog.Version> in = new ArrayList<>();
        for (Catalog.Version v : catalog.versions) if (v.with(loader) && (q.isEmpty() ? v.kind == kind : v.id.toLowerCase(Locale.ROOT).contains(q))) in.add(v);
        loaders.set(Arrays.asList(Loader.CHOICE).indexOf(loader));
        kinds.setVisible(loader == Loader.VANILLA || loader == Loader.FABRIC);
        kinds.able(2, loader == Loader.VANILLA);
        forge.setVisible(loader == Loader.FORGE);
        kinds.set(q.isEmpty() ? kind.ordinal() : -1);
        doLayout();
        list.fill(in, loader == had ? chosen : null);
        repaint();
    }

    @Override
    void arrange(Rectangle r) {
        int find = Math.min(250, r.width - 400), longest = 0;
        search.setBounds(r.x + r.width - PAD - 36 - 12 - find, r.y + 18, find, 40);
        loaders.setBounds(r.x + PAD, r.y + 76, loaders.need(), 34);
        kinds.setBounds(r.x + r.width - PAD - kinds.need(), r.y + 76, kinds.need(), 34);
        Dimension d = forge.getPreferredSize();
        forge.setBounds(r.x + r.width - PAD - d.width, r.y + 74, d.width, d.height);
        for (int i = 0; i < list.model.size(); i++) longest = Math.max(longest, list.model.get(i).id.length());
        list.place(r.x + PAD, r.y + HEAD, r.width - 2 * PAD, r.height - HEAD - 1, longest <= 8 ? 148 : 188);
    }

    @Override
    void draw(Look.Pen p, Rectangle r) {
        p.along(r.x + 1, r.y + HEAD - 1, r.width - 2, Look.white(26));
        String none = !list.model.isEmpty() ? null : !search.said().isEmpty() ? "Nothing called that. Try 1.21, 26.4 or snapshot."
                : loader == Loader.OXYGEN || loader == Loader.VANILLA ? "The list can't be loaded right now." : loader.label + "'s list can't be loaded right now.";
        if (none != null) p.text(none, Look.BODY, 14f, r.x + r.width / 2.0, r.y + HEAD + 80, Look.white(190), 0.5);
    }

    private static final java.time.format.DateTimeFormatter DAY = java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);

    private static String day(String d) {
        try {
            return java.time.LocalDate.parse(d).format(DAY);
        } catch (java.time.DateTimeException e) {
            return d;
        }
    }

    /** The three sides of the cube for a version: top, left and right. */
    static Color[] cube(Loader l, Catalog.Version v) {
        if (l == Loader.OXYGEN) return new Color[]{Look.GOLD, Look.CORAL, Look.ROSE};
        Matcher m = FAMILY.matcher(v.id);
        String family = m.find() ? m.group() : v.id.substring(0, Math.min(2, v.id.length()));
        Color c = FAMILIES[KNOWN.computeIfAbsent(family, k -> KNOWN.size()) % FAMILIES.length];
        return new Color[]{Look.mix(c, Color.WHITE, 0.45f), c, Look.mix(c, new Color(0x0A0D1C), 0.42f)};
    }

    /** Hands out the colors from the newest version to the oldest, so that neighbors have different ones. */
    static void colors(Catalog c) { c.versions.forEach(v -> cube(Loader.VANILLA, v)); }
}
