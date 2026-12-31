import static java.lang.foreign.MemorySegment.NULL;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_CHAR;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToIntFunction;

/** The few things that only Windows itself can do, asked directly. */
final class Sys {
    private Sys() { }

    static boolean able() { return Kit.WINDOWS; }

    private static final Map<String, MethodHandle> FOUND = new ConcurrentHashMap<>();

    /** A function of Windows. Addresses are passed as MemorySegment, windows too. */
    private static MethodHandle find(String library, String name, FunctionDescriptor how) {
        return FOUND.computeIfAbsent(name, n -> Linker.nativeLinker().downcallHandle(SymbolLookup.libraryLookup(library, Arena.global()).find(n).orElseThrow(), how));
    }

    private static MemorySegment text(Arena a, String s) {
        MemorySegment m = a.allocate(2L * s.length() + 2, 2);
        for (int i = 0; i < s.length(); i++) m.setAtIndex(JAVA_CHAR, i, s.charAt(i));
        return m;
    }

    // ------------------------------------------------------------------ keeping something safe

    /** Locks something so that only this person on this computer can open it again. Null when that isn't possible here. */
    static byte[] lock(byte[] b) { return data("CryptProtectData", b); }

    static byte[] unlock(byte[] b) { return data("CryptUnprotectData", b); }

    private static byte[] data(String how, byte[] b) {
        if (!Kit.WINDOWS) return null;
        try (Arena a = Arena.ofConfined()) {
            MemorySegment in = a.allocate(16, 8), out = a.allocate(16, 8), text = a.allocate(Math.max(1, b.length));
            MemorySegment.copy(b, 0, text, JAVA_BYTE, 0, b.length);
            in.set(JAVA_INT, 0, b.length);
            in.set(ADDRESS, 8, text);
            MethodHandle h = find("crypt32", how, FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, JAVA_INT, ADDRESS));
            if ((int) h.invokeExact(in, NULL, NULL, NULL, NULL, 1, out) == 0) return null; // 1: never ask the player anything
            MemorySegment p = out.get(ADDRESS, 8);
            byte[] r = p.reinterpret(out.get(JAVA_INT, 0)).toArray(JAVA_BYTE);
            MemorySegment gone = (MemorySegment) find("kernel32", "LocalFree", FunctionDescriptor.of(ADDRESS, ADDRESS)).invokeExact(p);
            return gone.equals(NULL) ? r : null;
        } catch (Throwable t) {
            System.err.println(how + ": " + t);
            return null;
        }
    }

    // ------------------------------------------------------------------ windows

    private static MemorySegment next(MemorySegment in, MemorySegment after, MemorySegment kind) throws Throwable {
        return (MemorySegment) find("user32", "FindWindowExW", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS)).invokeExact(in, after, kind, NULL);
    }

    private static boolean yes(String question, MemorySegment w) throws Throwable {
        return (int) find("user32", question, FunctionDescriptor.of(JAVA_INT, ADDRESS)).invokeExact(w) != 0;
    }

    private static String named(String how, MemorySegment w) throws Throwable {
        try (Arena a = Arena.ofConfined()) {
            MemorySegment b = a.allocate(600, 2);
            int n = (int) find("user32", how, FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_INT)).invokeExact(w, b, 299);
            return new String(b.asSlice(0, 2L * Math.max(0, n)).toArray(JAVA_CHAR));
        }
    }

    private static long owner(MemorySegment w) throws Throwable {
        try (Arena a = Arena.ofConfined()) {
            MemorySegment id = a.allocate(4, 4);
            int thread = (int) find("user32", "GetWindowThreadProcessId", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS)).invokeExact(w, id);
            return thread == 0 ? 0 : Integer.toUnsignedLong(id.get(JAVA_INT, 0));
        }
    }

    /** The windows of one kind that are open right now, the one in front first. */
    static List<Hands.Win> windows(String kind) {
        List<Hands.Win> out = new ArrayList<>();
        if (!Kit.WINDOWS) return out;
        try (Arena a = Arena.ofConfined()) {
            MemorySegment k = text(a, kind), w = NULL;
            for (int i = 0; i < 999; i++) {
                w = next(NULL, w, k);
                if (w.equals(NULL)) break;
                out.add(new Hands.Win(w.address(), kind, named("GetWindowTextW", w), owner(w), yes("IsWindowVisible", w)));
            }
        } catch (Throwable t) {
            System.err.println("windows: " + t);
        }
        return out;
    }

    /** All windows on the screen that are called something with this at the start, of any program. */
    static List<Hands.Win> titled(String start) {
        List<Hands.Win> out = new ArrayList<>();
        if (!Kit.WINDOWS) return out;
        try {
            MemorySegment w = NULL;
            for (int i = 0; i < 9999; i++) {
                w = next(NULL, w, NULL);
                if (w.equals(NULL)) break;
                if (!yes("IsWindowVisible", w)) continue;
                String t = named("GetWindowTextW", w);
                if (t.startsWith(start)) out.add(new Hands.Win(w.address(), named("GetClassNameW", w), t, owner(w), true));
            }
        } catch (Throwable t) {
            System.err.println("titled: " + t);
        }
        return out;
    }

    /** The window of a program on the screen, or 0. */
    static long window(long pid) {
        if (!Kit.WINDOWS) return 0;
        try {
            MemorySegment w = NULL;
            for (int i = 0; i < 9999; i++) {
                w = next(NULL, w, NULL);
                if (w.equals(NULL)) return 0;
                if (owner(w) == pid && yes("IsWindowVisible", w)) return w.address();
            }
        } catch (Throwable t) {
            System.err.println("window: " + t);
        }
        return 0;
    }

    private static final int STYLE = -20, LAYERED = 0x80000, THROUGH = 0x20;

    /** Makes a window see-through, for clicks too, or brings it back. It keeps working either way. */
    static void sight(long window, boolean on) {
        try {
            MemorySegment w = MemorySegment.ofAddress(window);
            long s = (long) find("user32", "GetWindowLongPtrW", FunctionDescriptor.of(JAVA_LONG, ADDRESS, JAVA_INT)).invokeExact(w, STYLE);
            MethodHandle set = find("user32", "SetWindowLongPtrW", FunctionDescriptor.of(JAVA_LONG, ADDRESS, JAVA_INT, JAVA_LONG));
            MethodHandle light = find("user32", "SetLayeredWindowAttributes", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_BYTE, JAVA_INT));
            long before;
            int ok;
            if (on) {
                ok = (int) light.invokeExact(w, 0, (byte) 255, 2);
                before = (long) set.invokeExact(w, STYLE, s & ~(LAYERED | THROUGH));
            } else {
                before = (long) set.invokeExact(w, STYLE, s | LAYERED | THROUGH);
                ok = (int) light.invokeExact(w, 0, (byte) 0, 2);
            }
            if (before == 0 && ok == 0 && yes("IsWindow", w)) System.err.println("sight: Windows didn't let it");
            if (!on && yes("IsIconic", w)) show(w, 4); // a small window has no contents; 4: open it without going there
        } catch (Throwable t) {
            System.err.println("sight: " + t);
        }
    }

    /** Whether it is see-through right now. */
    static boolean gone(long window) {
        try {
            return ((long) find("user32", "GetWindowLongPtrW", FunctionDescriptor.of(JAVA_LONG, ADDRESS, JAVA_INT)).invokeExact(MemorySegment.ofAddress(window), STYLE) & LAYERED) != 0;
        } catch (Throwable t) {
            return true;
        }
    }

    /** Puts a window into the task bar or takes it out. */
    static void bar(long window, boolean on) {
        try {
            bar(MemorySegment.ofAddress(window), on);
        } catch (Throwable t) {
            System.err.println("bar: " + t);
        }
    }

    private static void show(MemorySegment w, int how) throws Throwable {
        int was = (int) find("user32", "ShowWindow", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT)).invokeExact(w, how);
        if (was < 0) throw new IllegalStateException();
    }

    static void front(long window) {
        try {
            MemorySegment w = MemorySegment.ofAddress(window);
            if (yes("IsIconic", w)) show(w, 9);
            boolean done = yes("SetForegroundWindow", w);
            if (!done) System.err.println("front: another window is in use");
        } catch (Throwable t) {
            System.err.println("front: " + t);
        }
    }

    /** Puts a window away into the task bar. */
    static void small(long window) {
        try {
            show(MemorySegment.ofAddress(window), 7);
        } catch (Throwable t) {
            System.err.println("small: " + t);
        }
    }

    /** Asks a window to close, the same as its own X. */
    static void close(long window) {
        try {
            int ok = (int) find("user32", "PostMessageW", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_LONG, JAVA_LONG)).invokeExact(MemorySegment.ofAddress(window), 0x10, 0L, 0L);
            if (ok == 0) System.err.println("close: Windows didn't let it");
        } catch (Throwable t) {
            System.err.println("close: " + t);
        }
    }

    // ------------------------------------------------------------------ objects of other programs (COM)

    private static final StructLayout VARIANT = MemoryLayout.structLayout(JAVA_SHORT, JAVA_SHORT, JAVA_SHORT, JAVA_SHORT, JAVA_LONG, JAVA_LONG);
    private static final Linker LINKER = Linker.nativeLinker();

    private static MemorySegment id(Arena a, String guid) {
        String h = guid.replace("-", "");
        MemorySegment m = a.allocate(16, 8);
        m.set(JAVA_INT, 0, (int) Long.parseLong(h.substring(0, 8), 16));
        m.set(JAVA_SHORT, 4, (short) Integer.parseInt(h.substring(8, 12), 16));
        m.set(JAVA_SHORT, 6, (short) Integer.parseInt(h.substring(12, 16), 16));
        for (int i = 0; i < 8; i++) m.set(JAVA_BYTE, 8 + i, (byte) Integer.parseInt(h.substring(16 + 2 * i, 18 + 2 * i), 16));
        return m;
    }

    /** The address of one of an object's functions. */
    private static MemorySegment at(MemorySegment object, int number) {
        return object.reinterpret(8).get(ADDRESS, 0).reinterpret(8L * number + 8).get(ADDRESS, 8L * number);
    }

    private static final MethodHandle PLAIN = LINKER.downcallHandle(FunctionDescriptor.of(JAVA_INT, ADDRESS)), ONE = LINKER.downcallHandle(FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS)),
            TWO = LINKER.downcallHandle(FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS)), OF = LINKER.downcallHandle(FunctionDescriptor.of(JAVA_INT, ADDRESS, VARIANT, ADDRESS)),
            DO = LINKER.downcallHandle(FunctionDescriptor.of(JAVA_INT, ADDRESS, VARIANT)), WHERE = LINKER.downcallHandle(FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS, VARIANT));

    private static void release(MemorySegment object) throws Throwable {
        int left = (int) PLAIN.invokeExact(at(object, 2), object);
        if (left < 0) throw new IllegalStateException();
    }

    private static boolean com() throws Throwable {
        int r = (int) find("ole32", "CoInitializeEx", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT)).invokeExact(NULL, 0);
        return r >= 0; // otherwise this thread already has it, in another way
    }

    private static void done() throws Throwable { find("ole32", "CoUninitialize", FunctionDescriptor.ofVoid()).invokeExact(); }

    private static void bar(MemorySegment w, boolean on) throws Throwable {
        boolean mine = com();
        try (Arena a = Arena.ofConfined()) {
            MemorySegment out = a.allocate(8, 8);
            int r = (int) find("ole32", "CoCreateInstance", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS))
                    .invokeExact(id(a, "56FDF344-FD6D-11d0-958A-006097C9A090"), NULL, 1, id(a, "56FDF342-FD6D-11d0-958A-006097C9A090"), out);
            if (r < 0) return;
            MemorySegment bar = out.get(ADDRESS, 0);
            r = (int) PLAIN.invokeExact(at(bar, 3), bar);
            if (r >= 0) r = (int) ONE.invokeExact(at(bar, on ? 4 : 5), bar, w);
            release(bar);
        } finally {
            if (mine) done();
        }
    }

    private static MemorySegment inside(MemorySegment w, String kind) throws Throwable {
        MemorySegment k = NULL;
        for (int i = 0; i < 99; i++) {
            k = next(w, k, NULL);
            if (k.equals(NULL)) return NULL;
            if (named("GetClassNameW", k).equals(kind)) return k;
            MemorySegment d = inside(k, kind);
            if (!d.equals(NULL)) return d;
        }
        return NULL;
    }

    private static MemorySegment root(Arena a, MemorySegment w) throws Throwable {
        MemorySegment out = a.allocate(8, 8);
        int r = (int) find("oleacc", "AccessibleObjectFromWindow", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, ADDRESS)).invokeExact(w, 0xFFFFFFFC, id(a, READ), out);
        return r < 0 ? NULL : out.get(ADDRESS, 0);
    }

    private static final String READ = "618736e0-3c3d-11cf-810c-00aa00389b71";

    /**
     * Reads what is in a window with a web page inside, the way programs for blind people do: every part with its name.
     * {@code choose} gets all of them and says which one to press, or -1. Returns the parts; none while the page isn't ready.
     */
    static List<Hands.Thing> read(long window, ToIntFunction<List<Hands.Thing>> choose) {
        List<Hands.Thing> things = new ArrayList<>();
        List<MemorySegment> objects = new ArrayList<>();
        try (Arena a = Arena.ofConfined()) {
            boolean mine = com();
            try {
                MemorySegment w = MemorySegment.ofAddress(window), page = inside(w, "Chrome_RenderWidgetHostHWND"), frame = inside(w, "Chrome_WidgetWin_1");
                if (page.equals(NULL)) return things;
                if (frame.equals(NULL)) frame = w;
                // The page only describes itself after somebody asked for it like this, and for the name of its window.
                long said = (long) find("user32", "SendMessageTimeoutW", FunctionDescriptor.of(JAVA_LONG, ADDRESS, JAVA_INT, JAVA_LONG, JAVA_LONG, JAVA_INT, JAVA_INT, ADDRESS)).invokeExact(page, 0x3D, 0L, 1L, 2, 2000, a.allocate(8, 8));
                if (said == 0) return things;
                MemorySegment f = root(a, frame);
                if (!f.equals(NULL)) {
                    name(a, f);
                    release(f);
                }
                MemorySegment r = root(a, page);
                if (r.equals(NULL)) return things;
                walk(r, 0, things, objects);
                int press = choose == null ? -1 : choose.applyAsInt(things);
                if (press >= 0) {
                    MemorySegment o = objects.get(press);
                    int ok = (int) DO.invokeExact(at(o, 25), o, self(a));
                    if (ok < 0) System.err.println("press: " + Integer.toHexString(ok));
                }
            } finally {
                for (MemorySegment o : objects) release(o);
                if (mine) done();
            }
        } catch (Throwable t) {
            System.err.println("read: " + t);
        }
        return things;
    }

    private static MemorySegment self(Arena a) {
        MemorySegment v = a.allocate(VARIANT);
        v.set(JAVA_SHORT, 0, (short) 3);
        return v;
    }

    private static String name(Arena a, MemorySegment o) throws Throwable {
        MemorySegment out = a.allocate(8, 8);
        int r = (int) OF.invokeExact(at(o, 10), o, self(a), out);
        MemorySegment s = out.get(ADDRESS, 0);
        if (r != 0 || s.equals(NULL)) return "";
        int n = (int) find("oleaut32", "SysStringLen", FunctionDescriptor.of(JAVA_INT, ADDRESS)).invokeExact(s);
        String t = new String(s.reinterpret(2L * n).toArray(JAVA_CHAR));
        find("oleaut32", "SysFreeString", FunctionDescriptor.ofVoid(ADDRESS)).invokeExact(s);
        return t;
    }

    private static int number(Arena a, MemorySegment o, int what) throws Throwable {
        MemorySegment out = a.allocate(VARIANT);
        int r = (int) OF.invokeExact(at(o, what), o, self(a), out);
        return r == 0 && out.get(JAVA_SHORT, 0) == 3 ? out.get(JAVA_INT, 8) : 0;
    }

    private static void walk(MemorySegment o, int depth, List<Hands.Thing> things, List<MemorySegment> objects) throws Throwable {
        objects.add(o); // released at the end
        int n;
        List<MemorySegment> kids = new ArrayList<>();
        try (Arena a = Arena.ofConfined()) {
            MemorySegment p = a.allocate(16, 4);
            int r = (int) WHERE.invokeExact(at(o, 22), o, p, p.asSlice(4), p.asSlice(8), p.asSlice(12), self(a));
            things.add(new Hands.Thing(depth, number(a, o, 13), name(a, o).strip().replaceAll("\\s+", " "), number(a, o, 14), r == 0 ? p.get(JAVA_INT, 0) : 0, r == 0 ? p.get(JAVA_INT, 4) : 0, r == 0 ? p.get(JAVA_INT, 8) : 0, r == 0 ? p.get(JAVA_INT, 12) : 0));
            MemorySegment count = a.allocate(4, 4);
            r = (int) ONE.invokeExact(at(o, 8), o, count);
            n = r == 0 ? Math.min(500, count.get(JAVA_INT, 0)) : 0;
            if (n <= 0 || depth > 60 || things.size() > 1500) return;
            MemorySegment list = a.allocate(24L * n, 8);
            r = (int) find("oleacc", "AccessibleChildren", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS)).invokeExact(o, 0, n, list, count);
            if (r < 0) return;
            for (int i = 0; i < count.get(JAVA_INT, 0); i++) {
                if (list.get(JAVA_SHORT, 24L * i) != 9) continue; // 9: an object
                MemorySegment d = list.get(ADDRESS, 24L * i + 8), out = a.allocate(8, 8);
                if (d.equals(NULL)) continue;
                r = (int) TWO.invokeExact(at(d, 0), d, id(a, READ), out);
                release(d);
                if (r >= 0) kids.add(out.get(ADDRESS, 0));
            }
        }
        for (MemorySegment k : kids) walk(k, depth + 1, things, objects);
    }

    // ------------------------------------------------------------------ the internet

    /** Where a service of this name is ("SRV record"), as host:port; null when nobody says. Windows asks the name server that it always asks. */
    static String service(String name) {
        if (!Kit.WINDOWS) return null;
        try (Arena a = Arena.ofConfined()) {
            MemorySegment out = a.allocate(8, 8);
            int r = (int) find("dnsapi", "DnsQuery_W", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_SHORT, JAVA_INT, ADDRESS, ADDRESS, ADDRESS)).invokeExact(text(a, name), (short) 33, 0, NULL, out, NULL);
            MemorySegment first = out.get(ADDRESS, 0);
            if (r != 0 || first.equals(NULL)) return null;
            String got = null;
            for (MemorySegment at = first; got == null && !at.equals(NULL); ) {
                MemorySegment one = at.reinterpret(48); // where the next one is, its name, kind, length, flags, two numbers; then for this kind: its host, priority, weight, port
                if (one.get(JAVA_SHORT, 16) == 33) got = until0(one.get(ADDRESS, 32)) + ":" + (one.get(JAVA_SHORT, 44) & 0xffff);
                at = one.get(ADDRESS, 0);
            }
            find("dnsapi", "DnsFree", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT)).invokeExact(first, 1);
            return got;
        } catch (Throwable t) {
            System.err.println("service: " + t);
            return null;
        }
    }

    private static String until0(MemorySegment p) {
        MemorySegment all = p.reinterpret(600);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            char c = all.getAtIndex(JAVA_CHAR, i);
            if (c == 0) break;
            b.append(c);
        }
        return b.toString();
    }
}
