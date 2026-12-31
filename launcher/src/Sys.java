import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The few things that only Windows itself can do. This is the stand-in for Java 21 and for other systems; src22 has the real
 * one, which newer Javas pick by themselves (the installed OXYGEN brings such a Java along).
 */
final class Sys {
    private Sys() { }

    static boolean able() { return false; }

    /** Locks something so that only this person on this computer can open it again. Null when that isn't possible here. */
    static byte[] lock(byte[] b) { return null; }

    static byte[] unlock(byte[] b) { return null; }

    /** The windows of one kind that are open right now, the one in front first. */
    static List<Hands.Win> windows(String kind) { return List.of(); }

    /** All windows on the screen that are called something with this at the start, of any program. */
    static List<Hands.Win> titled(String start) { return List.of(); }

    /** The window of a program on the screen, or 0. */
    static long window(long pid) { return 0; }

    /** Makes a window see-through, for clicks too, or brings it back. It keeps working either way. */
    static void sight(long window, boolean on) { }

    /** Whether it is see-through right now. */
    static boolean gone(long window) { return true; }

    /** Puts a window into the task bar or takes it out. */
    static void bar(long window, boolean on) { }

    static void front(long window) { }

    /** Puts a window away into the task bar. */
    static void small(long window) { }

    /** Asks a window to close, the same as its own X. */
    static void close(long window) { }

    /**
     * Reads what is in a window with a web page inside, the way programs for blind people do: every part with its name.
     * {@code choose} gets all of them and says which one to press, or -1. Returns the parts; none while the page isn't ready.
     */
    static List<Hands.Thing> read(long window, ToIntFunction<List<Hands.Thing>> choose) { return List.of(); }

    /** Where a service of this name is ("SRV record"), as host:port; null when nobody says. */
    static String service(String name) { return null; }
}
