// The launcher's one window: you on the bank of the lake, Play below you with your last world and your server on its two sides, what to
// play with below that, and the settings, your mods, shaders, worlds and screenshots on a bar at the bottom.

import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.Timer;

final class Window extends JFrame {
    private Catalog catalog;
    private Setup chosen;
    private final Look.Air all = new Look.Air();
    private final Versions versions = new Versions(all, this::version, this::back);
    private final PackPage packs = new PackPage(all, this::pack, this::take, this::back);
    private final ModPage modPage = new ModPage(all, this::shared, this::back);
    private final LooksPage looksPage = new LooksPage(all, this::boosted, this::back);
    private final WorldPage worldPage = new WorldPage(all, this::enter, this::back);
    private final ServerPage serverPage = new ServerPage(all, this::join, this::back);
    private final PhotoPage photoPage = new PhotoPage(all, this::back);
    private final YearPage yearPage = new YearPage(all, this::back);
    private final Look.Btn play = new Look.Btn("Play", null, true, this::play);
    private final Map<Loader, Look.Pick> with = new EnumMap<>(Loader.class);
    private final Look.Pick modpacks = new Look.Pick(Look.Icon.LAYERS, "Modpacks", this::modpacks);
    private final Look.Drop change = new Look.Drop("Change version", this::pick);
    private Worlds.World latest; // the one that was played last, and the server
    private Servers.Server home;
    private final Look.Go world = new Look.Go(Look.Icon.GLOBE, () -> enter(latest)), server = new Look.Go(Look.Icon.RACK, () -> { if (home != null) join(home); else open(serverPage); });
    private final Look.Tiny worldsAll = new Look.Tiny(Look.Icon.NEXT, "All worlds", () -> open(worldPage)), serversAll = new Look.Tiny(Look.Icon.NEXT, "All servers", () -> open(serverPage));
    private final Timer friends = new Timer(40_000, e -> friends());
    private boolean told; // who is playing, once each time OXYGEN opens
    private final Look.Btn account = new Look.Btn("Sign in", null, false, this::account);
    private final Look.Btn fix = new Look.Btn("", null, false, this::fix); // under what there is to say, when one click can mend it
    private Runnable cure;
    private final Look.Btn copy = new Look.Btn("Copy code", null, false, () -> copy(true)), page = new Look.Btn("Open page", null, false, this::browse), stop = new Look.Btn("Cancel", null, false, () -> stopped = true);
    private final Look.Btn less = new Look.Btn("", Look.Icon.MINUS, false, () -> memory(-1)), more = new Look.Btn("", Look.Icon.PLUS, false, () -> memory(1));
    private final Look.Cell boost = new Look.Cell(Look.Icon.BOLT, "FPS boost", true, !"no".equals(Kit.get("boost", "yes")), this::boost);
    private final Look.Cell mods = new Look.Cell(Look.Icon.PUZZLE, "Mods", false, false, () -> open(modPage)), looks = new Look.Cell(Look.Icon.SPARKLE, "Shaders", false, false, () -> open(looksPage)), worlds = new Look.Cell(Look.Icon.GLOBE, "Worlds", false, false, () -> open(worldPage)),
            photos = new Look.Cell(Look.Icon.PHOTO, "Pictures", false, false, () -> open(photoPage));
    private final Hero hero = new Hero();
    private String line = "Loading the version list…"; // what there is to say; null for nothing
    private double share = -1;
    private boolean busy, bad;
    private SignIn.Code code; // while the player signs in on Microsoft's page
    private volatile boolean stopped;
    private boolean unlisted; // Mojang doesn't know OXYGEN yet; asked once each time OXYGEN opens
    private int counting;

    Window() {
        super("OXYGEN");
        setIconImage(Look.ICON);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        Rectangle free = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds(); // small laptops with large letters
        setMinimumSize(new Dimension(Math.min(960, free.width), Math.min(610, free.height)));
        setSize(Math.min(1080, free.width), Math.min(710, free.height));
        setLocationRelativeTo(null);
        all.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        with.put(Loader.OXYGEN, new Look.Pick(Look.Icon.BUBBLES, "OXYGEN", () -> with(Loader.OXYGEN)));
        with.put(Loader.VANILLA, new Look.Pick(Look.Icon.CUBE, "Vanilla", () -> with(Loader.VANILLA)));
        with.put(Loader.FABRIC, new Look.Pick(Look.Icon.SPOOL, "Fabric", () -> with(Loader.FABRIC)));
        with.put(Loader.FORGE, new Look.Pick(Look.Icon.ANVIL, "Forge", () -> with(Loader.FORGE)));
        with.put(Loader.NEOFORGE, new Look.Pick(Look.Icon.HAMMER, "NeoForge", () -> with(Loader.NEOFORGE)));
        hero.fill();
        all.add(hero, BorderLayout.CENTER);
        setContentPane(all);
        less.getAccessibleContext().setAccessibleName("Less memory");
        more.getAccessibleContext().setAccessibleName("More memory");
        getRootPane().setDefaultButton(play);
        getRootPane().setTransferHandler(new Drops());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) { hero.requestFocusInWindow(); } // the Enter key is for Play, and nothing else lights up
        });
        able(false);
        settings();
        friends.start();
        if (Look.Air.party()) new Timer(500, e -> eve()).start();
    }

    private String eve; // what was said last about New Year
    private boolean enough; // and closed by hand

    /** On New Year's Eve you count down, as long as there is nothing else to say. */
    private void eve() {
        if (enough || busy || chosen == null || !quiet()) return;
        String s = Eve.line(Eve.now());
        if (s == null || s.equals(line)) return;
        line = eve = s;
        share = -1;
        bad = false;
        cure = null;
        hero.arrange();
    }

    /** Nothing that would have to go first. */
    private boolean quiet() { return line == null || line.equals(eve); }

    /** What can be pressed while nothing is being started. */
    private void able(boolean yes) {
        play.setEnabled(yes);
        change.setEnabled(yes);
        modpacks.setEnabled(yes);
        for (Look.Pick p : with.values()) p.setEnabled(yes);
        for (JComponent c : List.of(mods, looks, worlds, photos, boost, less, more, world, server, worldsAll, serversAll)) c.setEnabled(yes);
    }

    // ------------------------------------------------------------------ what to play

    /** One of the loaders. The version is the one it was played with last; a second click opens the page with all of them. */
    private void with(Loader l) {
        if (busy || catalog == null) return;
        if (chosen != null && chosen.pack == null && chosen.loader == l) {
            select();
            pick();
            return;
        }
        Catalog.Version v = last(l);
        if (v == null) {
            select();
            say(l == Loader.OXYGEN ? "OXYGEN's own files can't be reached right now. Try again in a few minutes." : l.label + "'s list can't be loaded right now. Try again in a few minutes.", -1, true);
        } else choose(new Setup(v, l), hello(l));
    }

    /** What you say about it the moment it is chosen. */
    private static String hello(Loader l) {
        return switch (l) {
            case OXYGEN -> "All of OXYGEN: my own menus, cosmetics, servers and modded worlds.";
            case VANILLA -> "Plain Minecraft, the way Mojang makes it. No mods in here.";
            case FABRIC -> "For Fabric mods. Light and very fast.";
            case FORGE -> "For Forge mods. It has worlds of its own, so mods can't break the normal ones.";
            case NEOFORGE -> "For newer mods that ask for NeoForge. It has worlds of its own, too.";
            case QUILT -> null;
        };
    }

    /** The version that was picked for this loader, or its newest one. */
    private Catalog.Version last(Loader l) {
        String id = Kit.get("version." + l.id(), null);
        Catalog.Version v = id == null ? null : catalog.find(id);
        return v != null && v.with(l) ? v : catalog.best(l);
    }

    private void modpacks() {
        if (busy || catalog == null) return;
        Pack p = chosen != null && chosen.pack != null ? null : Pack.find(Kit.get("pack", ""));
        if (p != null && catalog.find(p.mc) != null) pack(p);
        else {
            select();
            packs.open(this, chosen == null ? null : chosen.pack);
            getRootPane().setDefaultButton(null);
        }
    }

    /** Opens the page with all versions, or the one with all modpacks. */
    private void pick() {
        if (busy || catalog == null) return;
        getRootPane().setDefaultButton(null); // the Enter key belongs to that page now
        if (chosen != null && chosen.pack != null) packs.open(this, chosen.pack);
        else versions.open(this, catalog, chosen == null ? Loader.OXYGEN : chosen.loader, chosen == null ? null : chosen.game);
    }

    private void open(Page p) {
        if (busy || chosen == null) return;
        if (p == modPage && chosen.mods() == null) {
            say("Vanilla can't load mods. Take OXYGEN, Fabric, Forge or NeoForge for that.", -1, false);
            return;
        }
        getRootPane().setDefaultButton(null);
        if (p == modPage) modPage.open(this, chosen, "");
        else if (p == looksPage) looksPage.open(this, chosen);
        else if (p == worldPage) worldPage.open(this, chosen);
        else if (p == serverPage) serverPage.open(this, catalog, chosen, home == null);
        else if (p == yearPage) yearPage.open(this);
        else photoPage.open(this);
    }

    /** Around New Year it says once that there is something to look back at. A click on yourself shows it at any time. */
    private void year() {
        java.time.LocalDate d = java.time.LocalDate.now();
        int y = YearPage.current();
        if (d.getMonthValue() != 1 && (d.getMonthValue() != 12 || d.getDayOfMonth() < 20) || String.valueOf(y).equals(Kit.get("year", null))) return;
        Thread.ofVirtual().start(() -> {
            if (!Year.any(y)) return;
            SwingUtilities.invokeLater(() -> {
                if (busy || !quiet() || getGlassPane().isVisible()) return;
                Kit.set("year", String.valueOf(y));
                line = (d.getDayOfYear() == 1 ? "Happy New Year! " : "") + "Your " + y + " in Minecraft is ready.";
                offer("Show me", () -> open(yearPage));
            });
        });
    }

    /** A page was closed. */
    private void back() {
        getRootPane().setDefaultButton(play);
        hero.requestFocusInWindow();
        if (chosen != null && chosen.pack != null && !Files.isDirectory(chosen.pack.folder)) { // it was deleted there
            Loader l = last(Loader.OXYGEN) != null ? Loader.OXYGEN : Loader.VANILLA;
            Kit.set("pack", null);
            choose(new Setup(last(l), l), null);
        } else count();
    }

    /** From the page with all versions. */
    private void version(Loader l, Catalog.Version v) {
        Kit.set("version." + l.id(), v == catalog.best(l) ? null : v.id); // whoever plays the newest one gets the next one, too
        choose(new Setup(v, l), null);
    }

    private void pack(Pack p) {
        Catalog.Version v = catalog.find(p.mc);
        if (v == null) {
            say(p.name + " is for Minecraft " + p.mc + ", and Mojang's list doesn't have that.", -1, true);
            return;
        }
        Kit.set("pack", p.id);
        int need = Speed.wants(p.mods), has = Speed.total();
        choose(new Setup(v, p.loader, p), (p.mods > 0 ? p.mods + " mods for " : "For ") + "Minecraft " + p.mc + (p.loader == Loader.VANILLA ? "" : " with " + p.loader.label) + "."
                + (p.mods <= 50 ? "" : need * 2 <= has ? " It likes " + need + " GB of memory. Your PC has " + has + ", so that fits." : " It likes " + need + " GB of memory, and your PC has " + has + " in all. It may be slow."));
    }

    private void choose(Setup s, String hello) {
        Kit.set("loader", s.pack != null ? "pack" : s.loader.id());
        show(s, hello);
    }

    private void show(Setup s, String hello) {
        chosen = s;
        latest = null;
        home = null;
        play.below = s.below();
        play.repaint();
        change.setText(s.pack != null ? "Change modpack" : "Change version");
        change.cube = Versions.cube(s.loader, s.game);
        change.photo = s.pack == null ? null : s.pack.icon == null ? "" : s.pack.icon;
        change.repaint();
        select();
        if (!busy) {
            bad = false;
            share = -1;
            line = hello;
            cure = null;
            able(true);
        }
        settings();
        count();
    }

    /** Lights up what is chosen. */
    private void select() {
        with.forEach((l, p) -> p.setSelected(chosen != null && chosen.pack == null && chosen.loader == l));
        modpacks.setSelected(chosen != null && chosen.pack != null);
    }

    /** What's new, once after an update. */
    private List<String> news = List.of();

    private void news(Catalog c) {
        String seen = Kit.get("news", null);
        if (!c.reached || c.news.equals(seen)) return;
        if (seen != null) news = c.notes.subList(0, Math.min(4, c.notes.size()));
        Kit.set("news", c.news);
    }

    // ------------------------------------------------------------------ files that somebody drops onto the window

    private final class Drops extends TransferHandler {
        @Override
        public boolean canImport(TransferSupport t) { return !busy && chosen != null && t.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor); }

        @Override
        public boolean importData(TransferSupport t) {
            try {
                for (Object f : (List<?>) t.getTransferable().getTransferData(java.awt.datatransfer.DataFlavor.javaFileListFlavor)) take(((java.io.File) f).toPath());
                return true;
            } catch (java.awt.datatransfer.UnsupportedFlavorException | IOException e) {
                return false;
            }
        }
    }

    /** A mod, a modpack, a resource pack, a shader pack or a world: each goes to where it belongs. */
    private void take(Path f) {
        for (Page p : new Page[]{versions, packs, modPage, looksPage, worldPage, serverPage, photoPage, yearPage}) p.close();
        Setup s = chosen;
        new Thread(() -> {
            try {
                Share.Got friend = f.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".mrpack") ? friend(f) : null;
                if (friend != null) {
                    SwingUtilities.invokeLater(() -> choose(friend.setup(), friend.mods() == 0 ? "You have all of these mods already." : "Got it. " + (friend.mods() == 1 ? "One new mod is" : friend.mods() + " new mods are")
                            + " in, for " + friend.setup().below() + ". Press Play."));
                    return;
                }
                Drop.Found got = Drop.take(f, s);
                SwingUtilities.invokeLater(() -> {
                    if (got.pack() != null) pack(got.pack());
                    else say(got.said(), -1, false);
                    count();
                });
            } catch (IOException e) {
                say(trouble(e), -1, true);
            } catch (InterruptedException ignored) { }
        }, "drop").start();
    }

    /** The mods of a friend, if this file is from their OXYGEN. */
    private Share.Got friend(Path f) throws IOException, InterruptedException {
        say("Getting the mods of your friend…", -1, false);
        Share.Got g = Share.take(f, (l, game) -> {
            Catalog.Version v = catalog.find(game);
            return v == null || !v.with(l) ? null : new Setup(v, l);
        });
        if (g == null) say(null, -1, false);
        return g;
    }

    /** All mods are in one file now. */
    private void shared(Path f) {
        modPage.close();
        line = "All your mods are in one file on your desktop. Send it to a friend. They drop it onto their OXYGEN, and have the same mods.";
        bad = false;
        share = -1;
        offer("Show me", () -> Share.show(f));
    }

    // ------------------------------------------------------------------ the settings

    private static int gb() { return Integer.parseInt(Kit.get("memory", "0")); }

    private void memory(int d) {
        int most = Math.max(3, Speed.total() * 3 / 4), now = gb();
        int next = d > 0 ? (now == 0 ? 3 : Math.min(most, now + 1)) : now <= 3 ? 0 : now - 1;
        Kit.set("memory", String.valueOf(next));
        settings();
    }

    private void boost() {
        Kit.set("boost", boost.isSelected() ? "yes" : "no");
        settings();
    }

    /** A shader was picked: what shows it comes with the FPS boost. */
    private void boosted() {
        if (boost.isSelected() || chosen.pack != null || Looks.shader(chosen) == null) return;
        boost.setSelected(true);
        boost();
    }

    private void settings() {
        boost.value = !boost.isSelected() ? "Off" : chosen != null && chosen.loader == Loader.VANILLA ? "Faster Java" : "On";
        hero.arrange();
    }

    /** Looks how many mods, worlds and screenshots there are, without holding up the window. */
    private void count() {
        Setup s = chosen;
        if (s == null) return;
        int mine = ++counting;
        new Thread(() -> {
            int m = s.mods() == null ? 0 : Mods.own(s), w = Worlds.count(s), p = PhotoPage.count();
            if (s.pack != null && m == 0) m = s.pack.mods;
            int all = m;
            String shader = s.mods() == null ? "Textures" : Objects.requireNonNullElse(Looks.shaderName(s), "Off");
            Worlds.World last = Jump.worlds(s.game.id) ? Worlds.all(s).stream().filter(Worlds.World::enters).findFirst().orElse(null) : null;
            Servers.Server there = Servers.last(s, Servers.all(s));
            SwingUtilities.invokeLater(() -> {
                if (mine != counting) return;
                boolean other = there != null && (home == null || !home.ip.equals(there.ip));
                latest = last;
                home = there;
                cards();
                if (other) friends();
                mods.value = s.mods() == null ? "None in Vanilla" : all == 0 ? "Add some" : all + " in here";
                looks.value = shader;
                worlds.value = w == 0 ? "None yet" : w == 1 ? "1 world" : w + " worlds";
                photos.value = p == 0 ? "None yet" : String.valueOf(p);
                hero.repaint();
            });
        }, "count").start();
    }

    // ------------------------------------------------------------------ straight to where you played last

    /** What the two cards next to Play say. */
    private void cards() {
        if (chosen == null) return;
        if (latest != null) world.show(latest.name, ago(latest.played) + (latest.game != null && !latest.game.equals(chosen.game.id) ? "  ·  " + latest.game : ""), null, latest.icon());
        if (home != null) server.show(home.name, home.asked ? home.who() : "Asking…", ServerPage.dot(home), home.icon == null ? null : "base64:" + home.icon);
        else server.show("Add your server", "Then it's one click away", null, null);
        hero.arrange();
    }

    /** Just now, 35 minutes ago, 3 hours ago, yesterday, Saturday, Dec 3, or with the year. */
    static String ago(long when) {
        java.time.ZonedDateTime t = java.time.Instant.ofEpochMilli(when).atZone(java.time.ZoneId.systemDefault()), now = java.time.ZonedDateTime.now();
        long min = java.time.Duration.between(t, now).toMinutes(), days = java.time.temporal.ChronoUnit.DAYS.between(t.toLocalDate(), now.toLocalDate());
        if (min < 2) return "Just now";
        if (min < 60) return min + " minutes ago";
        if (days == 0) return min < 120 ? "1 hour ago" : min / 60 + " hours ago";
        if (days == 1) return "Yesterday";
        return java.time.format.DateTimeFormatter.ofPattern(days < 7 ? "EEEE" : t.getYear() == now.getYear() || days < 200 ? "MMM d" : "MMM d, yyyy", Locale.ENGLISH).format(t);
    }

    /** Looks who is on that server, and says it once if somebody is. */
    private void friends() {
        Servers.Server v = home;
        Setup s = chosen;
        if (v == null || s == null || busy || v.asked && !isActive()) return;
        Thread.ofVirtual().start(() -> {
            Servers.ask(v, s.game.id);
            SwingUtilities.invokeLater(() -> {
                if (v != home) return;
                cards();
                if (told || busy || !quiet() || !news.isEmpty() || hero.getParent() == null || getGlassPane().isVisible() || v.now == null || v.now.names().isEmpty() || !v.who().contains(v.now.names().get(0))) return;
                told = true;
                line = v.who() + " " + v.name + " right now."; // "Alex and Sam are on" that server
                offer(v.now.names().size() == 1 ? "Join " + v.now.names().get(0) : "Join them", () -> join(v));
            });
        });
    }

    /** Onto a server with one click, with the Minecraft version that it wants. */
    private void join(Servers.Server v) {
        if (busy || chosen == null || v == null) return;
        if (!v.asked) { // somebody is quicker than the answer
            work(true);
            say("Asking " + v.name, 0, false);
            Setup s = chosen;
            Thread.ofVirtual().start(() -> {
                Servers.ask(v, s.game.id);
                SwingUtilities.invokeLater(() -> {
                    work(false);
                    join(v);
                });
            });
            return;
        }
        Servers.played(v);
        go(Servers.fit(catalog, chosen, v.now).to(new Jump(true, v.ip, v.name)), null);
    }

    /** Into a world with one click. A world from a newer Minecraft starts with that one; one from an older Minecraft gets a backup first, because it changes for good. */
    private void enter(Worlds.World w) {
        if (busy || chosen == null || w == null) return;
        if (Worlds.open(w.at)) {
            say(w.name + " is open in Minecraft already.", -1, true);
            return;
        }
        Setup s = chosen;
        Catalog.Version of = w.game == null || s.apart() ? null : catalog.find(w.game);
        int then = catalog.versions.indexOf(of), now = catalog.versions.indexOf(s.game); // the newest one is the first
        if (of != null && then < now) for (Loader l : List.of(s.loader, Loader.OXYGEN, Loader.FABRIC, Loader.VANILLA)) if (of.with(l)) {
            s = new Setup(of, l);
            break;
        }
        go(s.to(new Jump(false, w.at.getFileName().toString(), w.name)), of != null && then > now ? w : null);
    }

    // ------------------------------------------------------------------ what is in the window

    /** You on the bank, Play, the loaders and the version below, and a bar at the bottom. What there is to say, you say. */
    private final class Hero extends JPanel {
        private static final int BAR = 64, PLAY_W = 300, PLAY_H = 64, ROW = 42, NEXT = 12, CARD_W = 484, CARD_H = 262, NEWS_W = 258, IN = 20;
        private static final float SAY = 14f;

        private List<String> said = List.of(), fresh = List.of();
        private final List<Integer> freshAt = new ArrayList<>(); // how far down each line of the news is
        private Rectangle memory = new Rectangle(), talk = new Rectangle(), card = new Rectangle(), notes = new Rectangle();
        private final List<Look.Air.Glass> glass = new ArrayList<>();

        Hero() {
            super(null);
            setOpaque(false);
            setFocusable(true);
            MouseAdapter m = new MouseAdapter() {
                private boolean on(MouseEvent e) { return share < 0 && chosen != null && talk.contains(e.getPoint()); }

                @Override
                public void mousePressed(MouseEvent e) { // a click takes the message away
                    if (you(e.getPoint())) {
                        setCursor(null);
                        Window.this.open(yearPage);
                        return;
                    }
                    if (!on(e)) return;
                    if (line != null && line.equals(eve)) enough = true;
                    line = null;
                    cure = null;
                    setCursor(null);
                    arrange();
                }

                @Override
                public void mouseMoved(MouseEvent e) { setCursor(on(e) || you(e.getPoint()) ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : null); }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
            ToolTipManager.sharedInstance().registerComponent(this);
        }

        /** Whether that is on yourself. */
        private boolean you(Point p) { return share < 0 && code == null && chosen != null && !talk.contains(p) && Math.abs(p.x - getWidth() / 2) < Math.min(tall(), 210) * 0.24 && p.y < floor() && p.y > floor() - Math.min(tall(), 210) * 0.95; }

        @Override
        public String getToolTipText(MouseEvent e) { return you(e.getPoint()) ? "Your year in Minecraft" : null; }

        void fill() {
            for (JComponent c : List.of(play, worldsAll, serversAll, world, server)) add(c); // the first ones are on top
            with.values().forEach(this::add);
            for (JComponent c : List.of(modpacks, change, boost, less, more, mods, looks, worlds, photos)) add(c);
            for (JComponent c : List.of(copy, page, stop, account, fix)) {
                c.setVisible(false);
                add(c);
            }
        }

        private int bar() { return getHeight() - BAR; }

        /** The bank: below it are Play, the loaders, the version and the bar. */
        private int floor() { return bar() - 14 - ROW - 8 - ROW - NEXT - PLAY_H - 14; }

        /** The size of the name: smaller on low screens, so that there is room for somebody under it, and larger in a large window. */
        private int logo() {
            int f = floor();
            return f >= 600 ? 6 : f >= 480 ? 5 : f >= 284 ? 4 : f >= 195 ? 3 : 2;
        }

        /** How tall somebody on the bank can be. */
        private int tall() { return code == null ? floor() - 20 * logo() - 6 : 0; }

        @Override
        public void doLayout() { arrange(); }

        /** Puts everything into its place, and the glass under it. */
        void arrange() {
            int all = getWidth(), mid = all / 2, w = Math.min(all, 1180), left = mid - w / 2, y = bar();
            if (all < 100) return;
            glass.clear();
            Dimension d = account.getPreferredSize();
            account.setBounds(all - d.width, 2, d.width, d.height);

            // the bar
            int[] part = {206, 232, 146, 158, 146, 146};
            int whole = 0, x = left, done = 0;
            for (int p : part) whole += p;
            Rectangle[] r = new Rectangle[part.length];
            for (int i = 0; i < part.length; i++) {
                int from = left + w * done / whole;
                done += part[i];
                r[i] = new Rectangle(from + 6, y + 6, left + w * done / whole - from - 12, BAR - 12);
            }
            boost.setBounds(r[0]);
            memory = r[1];
            more.setBounds(memory.x + memory.width - 8 - 32, y + (BAR - 32) / 2, 32, 32);
            less.setBounds(memory.x + memory.width - 8 - 32 - 6 - 32, y + (BAR - 32) / 2, 32, 32);
            mods.setBounds(r[2]);
            looks.setBounds(r[3]);
            worlds.setBounds(r[4]);
            photos.setBounds(r[5]);
            pane(new Rectangle(left, y, w, BAR), 20);

            // Play, what to play with, and the version; while something is being started, how far it is
            boolean works = share >= 0;
            y = floor() + 14;
            play.setBounds(mid - PLAY_W / 2, y, PLAY_W, PLAY_H);
            int side = Math.min(272, mid - PLAY_W / 2 - 14);
            boolean beside = code == null && !works && side >= 190 && chosen != null;
            world.setBounds(mid - PLAY_W / 2 - 12 - side, y, side, Look.Go.H);
            server.setBounds(mid + PLAY_W / 2 + 12, y, side, Look.Go.H);
            worldsAll.setBounds(world.getX() + side - 38, y + 17, 30, 30);
            serversAll.setBounds(server.getX() + side - 38, y + 17, 30, 30);
            world.setVisible(beside && latest != null);
            server.setVisible(beside);
            worldsAll.setVisible(world.isVisible());
            serversAll.setVisible(server.isVisible());
            for (JComponent c : List.of(world, server)) if (c.isVisible()) pane(c.getBounds(), 16);
            y += PLAY_H + NEXT;
            List<Look.Pick> row = new ArrayList<>(with.values());
            row.add(modpacks);
            int need = -8;
            for (Look.Pick p : row) need += p.getPreferredSize().width + 8;
            double tight = Math.min(1, all / (double) need);
            x = mid - (int) (need * tight) / 2;
            for (Look.Pick p : row) {
                p.setVisible(code == null && !works);
                p.setBounds(x, y, (int) (p.getPreferredSize().width * tight), ROW);
                if (p.isVisible()) pane(p.getBounds(), 14);
                x += (int) ((p.getPreferredSize().width + 8) * tight);
            }
            d = change.getPreferredSize();
            change.setVisible(code == null && !works);
            change.setBounds(mid - d.width / 2, y + ROW + 8, d.width, d.height);
            if (change.isVisible()) pane(change.getBounds(), d.height / 2);

            // what there is to say: next to you, or below Play how far it is
            said = line == null || code != null ? List.of() : works ? List.of(line) : wrap(line, SAY, Math.min(300, all - mid - 78 - 60));
            if (said.isEmpty()) talk = new Rectangle();
            else if (works) talk = new Rectangle(mid - 210, y + (2 * ROW + 8 - 58) / 2, 420, 58);
            else {
                int wide = 0, high = Math.min(9, said.size()) * 20 + 22;
                for (String s : said) wide = Math.max(wide, Look.wide(this, Look.BODY, SAY, s));
                if (cure != null) wide = Math.max(wide, fix.getPreferredSize().width);
                talk = new Rectangle(mid + 78, Math.max(20 * logo() + 4, floor() - Math.min(tall(), 200) + 4), wide + 54, high + (cure == null ? 0 : 54));
            }
            fix.setVisible(cure != null && !works && !talk.isEmpty());
            d = fix.getPreferredSize();
            fix.setBounds(talk.x + 20, talk.y + talk.height - 17 - d.height, d.width, d.height);
            if (!talk.isEmpty()) pane(talk, 18);

            // news, or the code for Microsoft's page
            fresh = new ArrayList<>();
            freshAt.clear();
            int down = 53;
            for (String s : news) {
                for (String t : wrap(s, 13f, NEWS_W - 36)) {
                    fresh.add(t);
                    freshAt.add(down);
                    down += 18;
                }
                down += 6;
            }
            notes = new Rectangle(all - NEWS_W, account.isVisible() ? 50 : 2, NEWS_W, down - 7);
            if (code != null || news.isEmpty() || works || notes.y + notes.height > bar() - 20 || notes.x < mid + 48 * logo() || !talk.isEmpty() && notes.intersects(talk)) notes = new Rectangle();
            else pane(notes, 18);
            card = code == null ? new Rectangle() : new Rectangle(mid - CARD_W / 2, 20 * logo() + 22, CARD_W, CARD_H);
            if (code != null) pane(card, 20);
            x = card.x + IN;
            for (Look.Btn b : List.of(copy, page, stop)) {
                d = b.getPreferredSize();
                b.setBounds(x, card.y + CARD_H - d.height - IN, d.width, d.height);
                x += d.width + 8;
            }

            Point at = SwingUtilities.convertPoint(this, mid, floor(), Window.this.all);
            Window.this.all.place(at.x, at.y, at.x - 165, tall());
            Window.this.all.glass(glass);
            repaint();
        }

        private void pane(Rectangle r, int round) { glass.add(new Look.Air.Glass(SwingUtilities.convertRectangle(this, r, all), round)); }

        /** Instead of you and Play: the code for Microsoft's page. */
        private void signIn(Look.Pen p) {
            int x = card.x, y = card.y;
            p.text("Sign in with Microsoft", Look.BOLD, 18f, x + IN, y + 38, Look.TEXT, 0);
            int ty = y + 64;
            for (String s : wrap("Microsoft's page just opened in your browser. If it asks for a code, use this one:", SAY, CARD_W - 2 * IN)) {
                p.text(s, Look.BODY, SAY, x + IN, ty, Look.white(225), 0);
                ty += 20;
            }
            p.round(x + IN, y + 98, CARD_W - 2 * IN, 58, 14, Look.night(110));
            p.lit(x + IN, y + 98, CARD_W - 2 * IN, 58, 14, 0.16f, 1f);
            p.text(String.join(" ", code.code().split("")), Look.BOLD, 26f, x + CARD_W / 2.0, y + 136, Look.TEXT, 0.5);
            p.text("OXYGEN never sees your password.", Look.BODY, 13f, x + IN, y + 180, Look.MUTED, 0);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            p.picture(Look.WORDMARK, getWidth() / 2, -3.5 * logo(), logo());
            if (code != null) signIn(p);
            if (!notes.isEmpty()) {
                p.text("New", Look.BOLD, 17f, notes.x + 18, notes.y + 30, Look.TEXT, 0);
                for (int i = 0; i < fresh.size(); i++) p.text(fresh.get(i), Look.BODY, 13f, notes.x + 18, notes.y + freshAt.get(i), Look.white(215), 0);
            }
            if (!talk.isEmpty() && share >= 0) {
                p.text(p.trim(line, Look.BODY, SAY, talk.width - 40), Look.BODY, SAY, talk.x + talk.width / 2.0, talk.y + 26, Look.TEXT, 0.5);
                p.round(talk.x + 20, talk.y + 38, talk.width - 40, 6, 3, Look.white(44));
                double full = (talk.width - 40) * Math.min(1, share);
                if (full >= 6) p.round(talk.x + 20, talk.y + 38, full, 6, 3, p.sunrise(talk.x + 20, talk.width - 40, 1f));
            } else if (!talk.isEmpty()) {
                p.tail(talk.x, talk.y + 24, 9);
                for (int i = 0; i < Math.min(9, said.size()); i++) p.text(said.get(i), Look.BODY, SAY, talk.x + 20, talk.y + 26 + i * 20, bad ? Look.WARN : Look.white(236), 0);
                if (chosen != null) p.icon(Look.Icon.CROSS, talk.x + talk.width - 17, talk.y + 19, 12, Look.white(130));
            }
            for (JComponent c : List.of(boost, mods, looks, worlds)) p.down(c.getX() + c.getWidth() + 6, bar() + 16, BAR - 32, Look.white(30));
            p.down(memory.x + memory.width + 6, bar() + 16, BAR - 32, Look.white(30));
            p.move(memory.x, memory.y);
            Look.face(p, Look.Icon.CHIP, "Memory", gb() == 0 ? "Automatic" : gb() + " GB", memory.width, memory.height, less.isEnabled(), false, 80);
            p.done();
        }

        private List<String> wrap(String s, float size, int w) {
            List<String> out = new ArrayList<>();
            StringBuilder b = new StringBuilder();
            for (String word : s.replace("\\", "\\\u200b").split(" |(?<=\u200b)")) { // a long path may go on in the next line
                boolean joined = b.length() > 0 && b.charAt(b.length() - 1) == '\u200b';
                if (b.length() > 0 && Look.wide(this, Look.BODY, size, (b + (joined ? "" : " ") + word).replace("\u200b", "")) > w) {
                    out.add(b.toString().replace("\u200b", ""));
                    b.setLength(0);
                    joined = false;
                }
                b.append(b.length() == 0 || joined ? "" : " ").append(word);
            }
            out.add(b.toString().replace("\u200b", ""));
            return out;
        }
    }

    // ------------------------------------------------------------------ doing things

    void load() {
        new Thread(() -> {
            try {
                Catalog c = Catalog.load();
                Pack p = "pack".equals(Kit.get("loader", null)) ? Pack.find(Kit.get("pack", "")) : null;
                SwingUtilities.invokeLater(() -> {
                    catalog = c;
                    Versions.colors(c);
                    news(c);
                    whoText();
                    if (p != null && c.find(p.mc) != null) {
                        choose(new Setup(c.find(p.mc), p.loader, p), null);
                        before(chosen);
                        year();
                        return;
                    }
                    Loader l = Loader.of(Kit.get("loader", null), null);
                    if (l == null || l == Loader.QUILT) l = before(c);
                    Catalog.Version v = last(l);
                    if (v == null) {
                        l = Loader.VANILLA;
                        v = last(l);
                    }
                    if (v == null) return;
                    choose(new Setup(v, l), c.reached ? null : "OXYGEN's own files can't be reached right now, so its menus are missing. Try again in a few minutes.");
                    before(chosen);
                    year();
                });
                Pack.all(); // large packs of the CurseForge app take a moment the first time; later the page is there at once
            } catch (Exception e) {
                e.printStackTrace();
                say("The version list can't be loaded. Check your internet, then open OXYGEN again.", -1, true);
            }
        }, "versions").start();
    }

    /** OXYGEN 0.4 and older only had one version for everything. */
    private static Loader before(Catalog c) {
        Catalog.Version v = c.find(Kit.get("version", ""));
        Loader l = v == null || v.menu ? Loader.OXYGEN : v.fabric ? Loader.FABRIC : Loader.VANILLA;
        if (v != null && l != Loader.OXYGEN) Kit.set("version." + l.id(), v.id);
        Kit.set("version", null);
        return l;
    }

    private void say(String s, double part, boolean wrong) {
        SwingUtilities.invokeLater(() -> {
            line = s;
            share = part;
            bad = wrong;
            cure = null;
            hero.arrange();
        });
    }

    // ------------------------------------------------------------------ when Minecraft crashed

    /** Remembers when it was started, so that a crash can be explained, also the next time OXYGEN opens. */
    private static long started(Setup s) {
        long now = System.currentTimeMillis() - 2000;
        Kit.set("started", now + " " + s.key() + (s.pack == null ? " " + s.loader.id() + " " + s.game.id : ""));
        return now;
    }

    /** Whether the last game crashed after OXYGEN was gone already. Says it once. */
    private void before(Setup s) {
        String[] last = Kit.get("started", "").split(" ");
        if (last.length < 2) return;
        Catalog.Version v = last.length < 4 ? null : catalog.find(last[3]); // it may have been the version that a server wanted
        Setup was = last[1].equals(s.key()) ? s : v == null ? null : new Setup(v, Loader.of(last[2], Loader.VANILLA));
        if (was == null) return;
        new Thread(() -> {
            Crash.Found f = Crash.look(was, Long.parseLong(last[0]), Crash.Sure.NO);
            try {
                if (f != null && !f.mark().equals(Kit.get("crash", null))) crashed(was, f);
            } catch (InterruptedException ignored) { }
        }, "crash").start();
    }

    /** Says why, and offers to mend it with one click. What OXYGEN itself has put there it takes out right away. */
    private void crashed(Setup s, Crash.Found f) throws InterruptedException {
        Kit.set("crash", f.mark());
        int had = gb() > 0 ? gb() : Speed.memory(s, true), more = Math.min(Math.max(4, (had > 0 ? had : Math.min(4, Speed.total() / 4)) + 2), Speed.total() * 3 / 4);
        if (!f.off().isEmpty() && f.off().stream().allMatch(m -> m.ours)) {
            try {
                Set<String> all = new LinkedHashSet<>(List.of(Kit.get("crashed." + s.key(), "").split("\\|")));
                f.off().forEach(m -> all.add(m.plain()));
                Kit.set("crashed." + s.key(), String.join("|", all));
                for (Mods.Mod m : f.off()) Mods.turn(m, false);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        say(f.said(), -1, true);
        SwingUtilities.invokeLater(() -> {
            if (busy) return;
            if (!s.equals(chosen)) { // it was the version that a server or a world wanted
                show(new Setup(s.game, s.loader, s.pack), null);
                line = f.said();
                bad = true;
                hero.arrange();
            }
            if (!f.off().isEmpty() && f.off().stream().anyMatch(m -> !m.ours)) offer(f.off().size() == 1 ? "Switch it off" : "Switch them off", () -> {
                try {
                    for (Mods.Mod m : f.off()) Mods.turn(m, false);
                    say("Done. Press Play again. Under Mods it can be switched on again.", -1, false);
                } catch (IOException e) {
                    say(trouble(e), -1, true);
                }
            });
            else if (f.missing() != null && s.mods() != null) offer("Look for it", () -> {
                getRootPane().setDefaultButton(null);
                modPage.open(this, s, f.missing());
            });
            else if (f.memory() && more > had) offer("Give it " + more + " GB", () -> {
                Kit.set("memory", String.valueOf(more));
                settings();
                say("Done. Press Play again.", -1, false);
            });
        });
    }

    private void offer(String name, Runnable what) {
        fix.setText(name);
        cure = what;
        hero.arrange();
    }

    private void fix() {
        Runnable what = cure;
        line = null;
        cure = null;
        hero.arrange();
        if (what != null) what.run();
    }

    private void play() { if (chosen != null) go(chosen, null); }

    /** Starts this, after a copy of {@code first} if there is one to make. */
    private void go(Setup s, Worlds.World first) {
        if (busy) return;
        if (first != null) {
            work(true);
            new Thread(() -> {
                boolean done = false;
                try {
                    Worlds.save(s, first, d -> say("Making a backup of " + first.name + " first", d, false));
                    done = true;
                } catch (IOException e) {
                    say(trouble(e), -1, true);
                }
                boolean ok = done;
                SwingUtilities.invokeLater(() -> {
                    work(false);
                    if (ok) go(s, null);
                });
            }, "backup").start();
            return;
        }
        play.below = s.jump != null && s.game != chosen.game ? s.jump.name() + ", " + s.game.id : s.jump != null ? s.jump.name() : s.below();
        if (SignIn.possible() && !unlisted) direct(s);
        else official(s);
    }

    private void work(boolean on) {
        busy = on;
        if (!on && chosen != null) play.below = chosen.below();
        all.calm(on);
        able(!on && chosen != null);
        account.setEnabled(!on);
        whoText();
    }

    /** Starts the game itself, once the player is signed in. The Minecraft Launcher stays closed. */
    private void direct(Setup s) {
        boolean fast = boost.isSelected();
        work(true);
        new Thread(() -> {
            Runnable next = null;
            try {
                say("Checking your account", 0, false);
                SignIn.Account who = who();
                if (who == null) say("Press Play when you want to sign in.", -1, false);
                else {
                    Setup ready = Prepare.run(catalog, s, fast, (t, d) -> say(t, d * 0.4, false));
                    if (ready.pack != null) ready.pack.playedNow();
                    Process p = Game.start(ready, who, fast, gb(), (t, d) -> say(t, 0.4 + d * 0.6, false));
                    watch(p, new Game.Ear(p, who), ready, started(ready));
                }
            } catch (SignIn.Refused e) {
                if (e.why == SignIn.Why.NOT_LISTED) {
                    unlisted = true;
                    next = () -> official(s);
                } else say(e.getMessage(), -1, true);
            } catch (Exception e) {
                e.printStackTrace();
                if (offline(e)) next = () -> official(s); // it can start games it already has without the internet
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
        if (e instanceof java.nio.file.FileSystemException) return "Something still has these files open. Close Minecraft, then try again.";
        if (offline(e)) return "There's no internet right now, and something for this is still missing.";
        return e.getMessage() == null ? e.toString() : e.getMessage();
    }

    /** Somebody who may play, after signing in if that is needed; null when the player gave up. */
    private SignIn.Account who() throws IOException, InterruptedException {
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
        copy.setText("Copy code");
        hero.arrange();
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
            hero.arrange();
        }
    }

    private void whoText() {
        SignIn.Account a = SignIn.possible() ? SignIn.last() : null;
        account.setText(a == null ? "Sign in" : a.name());
        account.setVisible(SignIn.possible() && !unlisted);
        hero.arrange();
    }

    /** The button with the player's name. */
    private void account() {
        if (busy) return;
        if (SignIn.last() != null) {
            if (!Look.ask(this, "You're signed in as " + SignIn.last().name() + ".", "Sign out", "Stay signed in", false)) return;
            try {
                SignIn.out();
                say("Signed out. Press Play to sign in again.", -1, false);
            } catch (IOException e) {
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

    /** How long it stays in the background to see whether the game survives its start, in seconds. Many mods need a while. */
    private static int stay(Setup s) { return Integer.getInteger("oxygen.stay", s.apart() ? 300 : 90); }

    /** Goes away once the game is there. If the game closes right away instead, this comes back and says so. */
    private void watch(Process p, Game.Ear ear, Setup s, long since) throws InterruptedException {
        say(s.said() + " is opening", 1, false);
        boolean there = false;
        for (int i = 0, n = 0; i < 1500 && n < stay(s) * 5; i++) { // looks 5 times a second
            if (p.waitFor(200, java.util.concurrent.TimeUnit.MILLISECONDS)) break;
            if (!there && (Sys.able() ? Sys.window(p.pid()) != 0 : ear.opened())) {
                there = true;
                SwingUtilities.invokeLater(() -> setVisible(false));
                Prepare.forget(s);
            }
            if (there) n++;
        }
        if (p.isAlive()) System.exit(0);
        Crash.Found f = Crash.look(s, since, p.exitValue() == 0 ? Crash.Sure.NO : Crash.Sure.FAILED);
        if (f != null) {
            SwingUtilities.invokeLater(() -> work(false));
            crashed(s, f);
            again();
            return;
        }
        if (p.exitValue() == 0) System.exit(0);
        String where = "";
        try {
            Path at = Kit.HOME.resolve("last-problem.txt");
            Files.write(at, ear.heard());
            where = " What it said last is in " + at + ".";
        } catch (IOException ignored) { }
        say("Minecraft closed with a problem (" + p.exitValue() + "). If you added mods of your own, take the newest one out and try again." + where, -1, true);
        again();
    }

    private void again() {
        SwingUtilities.invokeLater(() -> {
            setVisible(true);
            toFront();
        });
    }

    /** The game is there, so this goes away, and the Minecraft Launcher too. */
    private void follow(Hands hands, Hands.End e, Setup s, long since) throws InterruptedException {
        SwingUtilities.invokeLater(() -> setVisible(false));
        Sys.front(e.window());
        Prepare.forget(s);
        for (int i = 0; i < 40; i++) {
            Thread.sleep(250);
            if (e.game().isAlive()) continue;
            Crash.Found f = Crash.look(s, since, Crash.Sure.CLOSED);
            if (f != null) sorry(hands, s, f);
            else {
                hands.sorry();
                say("Minecraft closed right away. If the Minecraft Launcher shows a problem, that is why.", -1, true);
                again();
            }
            return;
        }
        hands.leave();
        for (int i = 0; i < 12 && e.game().isAlive(); i++) Thread.sleep(250);
        boolean on = e.game().isAlive();
        for (int i = 0; i < stay(s) && e.game().isAlive(); i++) Thread.sleep(1000);
        if (e.game().isAlive()) System.exit(0);
        Crash.Found f = Crash.look(s, since, Crash.Sure.NO);
        if (f != null) {
            sorry(hands, s, f);
            return;
        }
        if (on) System.exit(0); // the player has closed it
        Kit.set("close", "no"); // here the game doesn't survive without the Minecraft Launcher, so that stays from now on
        say("Minecraft closed together with the Minecraft Launcher. Press Play again: from now on OXYGEN leaves that one in the task bar.", -1, true);
        again();
    }

    /** It crashed, and OXYGEN can say why. The Minecraft Launcher isn't needed for that, and would only be in the way of the next start. */
    private void sorry(Hands hands, Setup s, Crash.Found f) throws InterruptedException {
        hands.leave();
        SwingUtilities.invokeLater(() -> work(false));
        crashed(s, f);
        again();
    }

    /** The way that always works: the Minecraft Launcher starts the game, with the account that is signed in there. */
    private void official(Setup s) {
        if (!Official.everOpened()) {
            say("Open the Minecraft Launcher once and sign in, then press Play here again.", -1, true);
            Official.open();
            return;
        }
        List<ProcessHandle> open = Official.running();
        if (!open.isEmpty() && (!Sys.able() || Hands.open())) { // without a window there is nothing to interrupt
            if (!Look.ask(this, "The Minecraft Launcher is open. It only notices OXYGEN when it starts, so it has to close first.\nA game that is already running keeps running.", "Close it for me", "Cancel", true)) return;
        }
        boolean fast = boost.isSelected();
        work(true);
        new Thread(() -> {
            try {
                if (!open.isEmpty() && !Official.close(open)) throw new IOException("The Minecraft Launcher didn't close. Close it yourself, then press Play again.");
                boolean alone = Hands.possible();
                Setup ready = Prepare.run(catalog, s, fast, (t, d) -> say(t, alone ? d * 0.3 : d, false));
                java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
                java.awt.image.BufferedImage small = new java.awt.image.BufferedImage(128, 128, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = small.createGraphics(); // half as large: every square of the icon stays whole
                g.drawImage(Look.ICON, 0, 0, 128, 128, null);
                g.dispose();
                javax.imageio.ImageIO.write(small, "png", png);
                Official.addProfile(ready, Speed.java(ready, fast, gb()), png.toByteArray());
                if (ready.pack != null) ready.pack.playedNow();
                Hands hands = alone ? Hands.ready(ready, (t, d) -> say(t, d, false)) : null;
                long since = started(ready);
                if (!Boolean.getBoolean("oxygen.noopen") && !Official.open()) throw new IOException("Everything is ready, but the Minecraft Launcher wasn't found. Open it yourself and choose " + ready.entry() + ".");
                if (hands == null) say("The Minecraft Launcher is opening. Press Play there. It should say " + ready.entry() + " next to the button; if not, pick it from that list.", -1, false);
                else {
                    Hands.End e = hands.play();
                    if (e.why() == null) follow(hands, e, ready, since);
                    else if (e.crash() != null) sorry(hands, ready, e.crash());
                    else say(e.why(), -1, false);
                }
            } catch (Exception e) {
                e.printStackTrace();
                say(trouble(e), -1, true);
            }
            SwingUtilities.invokeLater(() -> {
                work(false);
                count();
            });
        }, "play").start();
    }
}
