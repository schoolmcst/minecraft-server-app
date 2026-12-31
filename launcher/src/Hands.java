// Starts the game through the Minecraft Launcher without its window in the way: opens it see-through, reads what is on its
// page the way programs for blind people do, and presses Play there when OXYGEN's entry is the chosen one. That launcher
// still does everything else: its sign-in, its files, its own questions. Whatever isn't exactly as expected brings its window
// back, so that the player can go on by hand.

import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.util.*;
import java.util.function.BiConsumer;

final class Hands {
    /** A window of another program. */
    record Win(long id, String kind, String title, long pid, boolean visible) { }

    /** One part of a page: what kind it is (Windows' own numbers), its name, its state and its place on the screen. */
    record Thing(int depth, int role, String name, int state, int x, int y, int w, int h) {
        boolean tab() { return role == 37; }

        boolean button() { return role == 43 || role == 56 || role == 57 || role == 58 || role == 62; }

        boolean off() { return (state & 1) != 0; }

        boolean selected() { return (state & 2) != 0; }

        /** One that opens a list. */
        boolean list() { return button() && ((state & 0x600) != 0 || role != 43) || role == 46; }

        int middle() { return y + h / 2; }
    }

    /** What to do with a page. */
    enum Page { EMPTY, STRANGE, OTHER_GAME, OTHER_TAB, OTHER_ENTRY, WAIT, PLAY }

    record Step(Page page, int press) { }

    private static final String KIND = System.getProperty("oxygen.window", "MCLWindow"), TITLE = "Minecraft Launcher";

    /** The way a page names OXYGEN's entry: its name, then the version file. For Mojang's own versions nobody has seen yet what stands there. */
    static String entry(Setup s) { return s.entry() + " " + (s.file().equals(s.game.id) ? "" : s.file()); }

    /** Finds out where in the Minecraft Launcher this is, and what to press to get to Play. */
    static Step look(List<Thing> page, String entry) {
        if (page.size() < 8) return new Step(Page.EMPTY, -1);
        int list = -1, java = -1;
        for (int i = 0; i < page.size(); i++) {
            Thing t = page.get(i);
            if (t.list() && t.name().startsWith(entry)) list = i;
            if (t.tab() && java < 0 && t.name().toUpperCase(Locale.ROOT).contains("JAVA EDITION")) java = i;
        }
        if (list >= 0) { // Play is the wide button to the right of the chosen entry, whatever it is called in the player's language
            Thing l = page.get(list);
            for (int i = list + 1; i < page.size(); i++) {
                Thing t = page.get(i);
                if (t.button() && !t.name().isEmpty() && t.x() > l.x() + l.w() / 2 && t.w() > 2 * t.h() && Math.abs(t.middle() - l.middle()) < l.h() * 3 / 2) return new Step(t.off() ? Page.WAIT : Page.PLAY, i);
            }
            return new Step(Page.WAIT, -1);
        }
        if (java < 0) return new Step(Page.STRANGE, -1);
        if (!page.get(java).selected()) return new Step(Page.OTHER_GAME, java);
        Thing side = page.get(java);
        for (int i = 0; i < page.size(); i++) { // the first one of the tabs along the top
            Thing t = page.get(i);
            if (t.tab() && t.x() >= side.x() + side.w()) return t.selected() ? new Step(Page.OTHER_ENTRY, -1) : new Step(Page.OTHER_TAB, i);
        }
        return new Step(Page.WAIT, -1);
    }

    private final BiConsumer<String, Double> tell;
    private final Setup setup;
    private final String entry, name, said; // what its page calls the entry, its name in the list, and its name in a sentence
    private final Map<Long, Double> hidden = new LinkedHashMap<>(); // and since when they are on the screen
    private final StringBuilder diary = new StringBuilder();
    private final long start = System.nanoTime();
    private final Instant since = Instant.now().minusMillis(1500);
    private final Set<Long> earlier = new HashSet<>();
    private String kind = KIND;
    private long owner; // the program whose windows of that kind are meant; 0: all of them
    private final Thread rescue = new Thread(this::back);
    private String last = "";

    private Hands(Setup s, BiConsumer<String, Double> tell) {
        this.tell = tell;
        setup = s;
        entry = entry(s);
        name = s.entry();
        said = s.said();
        for (Win w : games()) earlier.add(w.id());
    }

    /** Windows that can be the game: by their title, and because modpacks like to change that, by the kind of window that Minecraft opens. */
    private static List<Win> games() {
        Map<Long, Win> all = new LinkedHashMap<>();
        for (Win w : Sys.titled("Minecraft")) all.put(w.id(), w);
        for (String k : List.of("GLFW30", "LWJGL")) for (Win w : Sys.windows(k)) if (w.visible()) all.putIfAbsent(w.id(), w);
        return List.copyOf(all.values());
    }

    /** The game that is running now, or why it isn't: the player has to go on by hand, or it crashed. */
    record End(ProcessHandle game, long window, String why, Crash.Found crash) { }

    /** Call this right before the Minecraft Launcher opens; then {@link #play} right after. */
    static Hands ready(Setup s, BiConsumer<String, Double> tell) { return new Hands(s, tell); }

    static boolean possible() { return Sys.able() && !"no".equals(Kit.get("hands", "yes")); }

    End play() throws InterruptedException {
        Runtime.getRuntime().addShutdownHook(rescue);
        End e = null;
        try {
            e = go();
        } finally {
            if (e == null || e.why != null && e.crash == null) back();
            note(e == null ? "stopped" : e.why == null ? "the game is there" : e.why);
        }
        return e;
    }

    private double seconds() { return (System.nanoTime() - start) / 1e9; }

    private void note(String s) {
        if (s.equals(last)) return;
        last = s;
        diary.append(String.format(Locale.ROOT, "%6.1f  %s%n", seconds(), s));
        write();
    }

    private void write() {
        try {
            Files.createDirectories(Kit.HOME);
            Files.writeString(Kit.HOME.resolve("last-start.txt"), diary);
        } catch (IOException ignored) { }
    }

    /** The windows of the Minecraft Launcher. */
    private List<Win> theirs() {
        List<Win> all = Sys.windows(kind);
        return owner == 0 ? all : all.stream().filter(w -> w.pid() == owner).toList();
    }

    /** Whether somebody has the Minecraft Launcher open on the screen. */
    static boolean open() { return Sys.windows(KIND).stream().anyMatch(Win::visible) || Sys.titled(TITLE).stream().anyMatch(Hands::byName); }

    /** Another build of it may call its kind of window something else. */
    private static boolean byName(Win w) { return w.title().equals(TITLE) && !w.kind().equals(KIND) && !w.kind().matches("CabinetWClass|Chrome_.*|Mozilla.*|ApplicationFrameWindow"); }

    /** Every window of the Minecraft Launcher becomes see-through as soon as it is there. Returns the main one. */
    private Win hide() {
        Win main = null;
        for (Win w : theirs()) {
            if (!hidden.containsKey(w.id())) {
                hidden.put(w.id(), -1.0);
                note("window \"" + w.title() + "\"" + (w.visible() ? "" : ", not shown yet"));
            }
            if (!Sys.gone(w.id())) Sys.sight(w.id(), false);
            if (!w.visible()) continue;
            double t = hidden.get(w.id());
            if (t < 0) hidden.put(w.id(), t = seconds());
            if (seconds() - t < 5) Sys.bar(w.id(), false); // the task bar notices new windows a little later
            if (main == null || w.title().equals(TITLE)) main = w;
        }
        return main;
    }

    private synchronized void back() {
        for (long w : hidden.keySet()) {
            Sys.sight(w, true);
            Sys.bar(w, true);
        }
        hidden.clear();
    }

    private boolean shown; // its window is there to see, because it needs the player
    private String message = "";

    /** Brings the window back, because only the player can do the next thing. OXYGEN keeps looking and goes on after that. */
    private void show(String why) {
        if (!why.equals(message)) note("shown: " + why);
        message = why;
        if (shown) return;
        shown = true;
        back();
        for (Win w : theirs()) if (w.visible()) Sys.front(w.id());
    }

    private static End stop(String why) { return new End(null, 0, why, null); }

    private End go() throws InterruptedException {
        tell.accept("Starting " + said, share());
        for (int i = 1; hide() == null; i++) {
            if (seconds() > 60) return stop("The Minecraft Launcher didn't open. Open it yourself and press Play there.");
            if (i % 12 == 0) for (Win w : Sys.titled(TITLE)) if (byName(w)) {
                kind = w.kind();
                owner = w.pid();
                note("its window is a " + kind);
            }
            Thread.sleep(25);
        }
        double pressed = -9, played = -1, odd = -1, lost = -1, moved = seconds(), ran = -1; // ran: when the game's program was there last
        int presses = 0;
        boolean twice = false, asked = false;
        String button = "", before = "", done = "", ready = ""; // done: what was pressed last; ready: what was there to press a moment ago
        Set<String> known = Set.of(); // questions that were there before Play
        while (seconds() < 1800) {
            if (shown) tell.accept(message, -1.0);
            else tell.accept(played >= 0 && seconds() - played > 25 ? "Still getting ready. The first start takes longer" : "Starting " + said, share());
            pause(350);

            // the game
            for (Win g : games()) {
                Optional<ProcessHandle> p = ProcessHandle.of(g.pid());
                if (p.isPresent() && game(g, p.get())) return new End(p.get(), g.id(), null, null);
            }
            if (played >= 0 && running()) {
                note("the game's program is running");
                lost = -1;
                ran = moved = seconds();
                continue;
            }
            if (ran >= 0 && !shown && seconds() - ran > 3) {
                Crash.Found f = Crash.look(setup, since.toEpochMilli(), Crash.Sure.CLOSED);
                if (f != null) return new End(null, 0, f.said(), f);
                show("Minecraft closed while it was starting. Look in the Minecraft Launcher, it may say why.");
            }

            // the launcher
            Win w = null;
            for (Win x : theirs()) if (x.visible() && x.title().equals(TITLE)) w = x;
            if (w == null) { // closed by the player, by itself for the game, or for an update of its own
                if (lost < 0) lost = seconds();
                if (seconds() - lost > (played >= 0 && !asked ? 60 : shown ? 5 : 30)) return stop("Press Play when you want to try again.");
                continue;
            }
            lost = -1;
            if (theirs().stream().anyMatch(x -> x.visible() && !x.title().isEmpty() && !x.title().equals(TITLE))) {
                show("Sign in to the Minecraft Launcher first. After that OXYGEN goes on by itself.");
                continue;
            }

            // its page
            Step[] found = {new Step(Page.EMPTY, -1)};
            boolean late = seconds() - pressed > 2.5, first = played < 0; // leaves the last press some time to do something
            boolean again = played >= 0 && ran < 0 && !twice && !shown && seconds() - played > 15;
            boolean[] go = {false};
            String same = button, last = done, seen = ready;
            List<Thing> page = Sys.read(w.id(), all -> {
                found[0] = look(all, entry);
                Step s = found[0];
                if (s.page == Page.WAIT || s.press < 0) return -1;
                String n = all.get(s.press).name();
                go[0] = first ? n.equals(seen) && (late || !n.equals(last)) : again && s.page == Page.PLAY && n.equals(same);
                return go[0] ? s.press : -1;
            });
            Step s = found[0];
            String there = s.press >= 0 ? page.get(s.press).name() : "";
            note(s.page + (s.press >= 0 ? " \"" + there + "\"" : "") + ", " + page.size() + " parts");
            Set<String> questions = new HashSet<>();
            for (Thing t : page) if (t.role() == 18 || t.role() == 44) questions.add(t.role() + t.name()); // a dialog, or a box to tick
            ready = there;

            if (played < 0) {
                if (go[0]) {
                    pressed = seconds();
                    done = there;
                    if (s.page == Page.PLAY) {
                        played = moved = pressed;
                        button = there;
                        known = questions;
                    } else if (++presses > 6) show("Press Play in the Minecraft Launcher. It should say " + name + " next to the button.");
                }
                if (s.page != Page.STRANGE && s.page != Page.OTHER_ENTRY && s.page != Page.EMPTY) odd = -1;
                else if (odd < 0) odd = seconds();
                else if (!shown && seconds() - odd > (s.page == Page.EMPTY ? 45 : 8)) {
                    sketch(page);
                    show(s.page == Page.STRANGE ? "The Minecraft Launcher needs something from you, maybe a sign-in. After that OXYGEN goes on by itself."
                            : s.page == Page.OTHER_ENTRY ? "Pick " + name + " from the list next to the Play button. OXYGEN does the rest."
                            : "Press Play in the Minecraft Launcher.");
                }
                continue;
            }
            if (!known.containsAll(questions)) {
                if (!asked) sketch(page);
                asked = true;
                moved = seconds();
                show("The Minecraft Launcher has a question for you. Answer it there.");
                continue;
            }
            String all = page.stream().map(Thing::name).toList().toString();
            if (!all.equals(before)) moved = seconds(); // it is doing something, for example downloading
            before = all;
            boolean idle = s.page == Page.PLAY && there.equals(button);
            if (go[0]) {
                note("pressed once more");
                twice = true;
                moved = seconds();
            }
            if (idle && (asked || ran >= 0) && seconds() - moved > 20) return stop(ran >= 0 ? message : "Press Play when you want to start.");
            if (idle && twice && seconds() - moved > 15) show("Press Play in the Minecraft Launcher.");
            if (!shown && seconds() - moved > 90) {
                sketch(page);
                show("This takes unusually long. Look in the Minecraft Launcher.");
            }
        }
        return stop("Press Play when you want to try again.");
    }

    /** Waits, but notices a new window of the Minecraft Launcher at once. */
    private void pause(int ms) throws InterruptedException {
        for (int i = 0; i < ms; i += 50) {
            Thread.sleep(50);
            if (!shown) hide();
        }
    }

    /** How far it is, as good as anybody can know: quick at first, then slower and slower. */
    private double share() { return 0.3 + 0.65 * (1 - Math.exp(-seconds() / 14)); }

    /** Whether a window is the game that was just started, and not a browser that shows a page about Minecraft, for example. */
    private boolean game(Win w, ProcessHandle p) {
        if (earlier.contains(w.id()) || hidden.containsKey(w.id()) || w.title().startsWith("Minecraft Launcher") || w.title().startsWith("Minecraft Server")) return false;
        return !w.kind().matches("Chrome_.*|Mozilla.*|ApplicationFrameWindow|CabinetWClass|ConsoleWindowClass|CASCADIA.*") && p.info().startInstant().map(t -> t.isAfter(since)).orElse(true);
    }

    /** Whether a Java program started since then, which has no window at first. On Windows it can be called javaw or MinecraftJava. */
    private boolean running() {
        long me = ProcessHandle.current().pid();
        return ProcessHandle.allProcesses().anyMatch(p -> p.pid() != me && p.info().command().map(c -> c.substring(c.lastIndexOf('\\') + 1).toLowerCase(Locale.ROOT).contains("java")).orElse(false)
                && p.info().startInstant().map(t -> t.isAfter(since)).orElse(false));
    }

    /** For finding out later why it didn't work: kinds, names and places, only in the player's own folder. */
    private void sketch(List<Thing> page) {
        for (Thing t : page) if (!t.name().isEmpty()) diary.append(" ".repeat(8 + t.depth())).append(t.role()).append(" \"").append(t.name()).append("\" ").append(Integer.toHexString(t.state())).append(' ').append(t.x()).append(',').append(t.y()).append(' ').append(t.w()).append('x').append(t.h()).append('\n');
    }

    /** The game is on the screen: the Minecraft Launcher isn't needed any more. If it doesn't close, it is at least visible again. */
    void leave() throws InterruptedException {
        if ("no".equals(Kit.get("close", "yes"))) {
            for (Win w : theirs()) if (w.visible()) Sys.small(w.id());
            back();
            note("left the Minecraft Launcher in the task bar");
            return;
        }
        for (Win w : theirs()) if (w.visible()) Sys.close(w.id());
        for (int i = 0; i < 40 && theirs().stream().anyMatch(Win::visible); i++) Thread.sleep(250);
        back();
        note("closed the Minecraft Launcher: " + theirs().stream().noneMatch(Win::visible));
    }

    /** The game closed right away. The Minecraft Launcher knows why, so it comes back. */
    void sorry() {
        back();
        for (Win w : theirs()) if (w.visible()) Sys.front(w.id());
    }
}
