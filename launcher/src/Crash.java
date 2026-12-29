// When Minecraft crashed: why, in plain words, as far as its report and its log say so, and which mods to switch off so that it starts again.

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class Crash {
    private Crash() { }

    /** What to say about it. {@code off} are the mods that did it, {@code missing} is one that has to be added, and {@code memory} says that it ran out of that. {@code mark} is the same for the same crash. */
    record Found(String said, List<Mods.Mod> off, String missing, boolean memory, String mark) { }

    /** Fabric: "Mod 'Iris' (iris) 1.6.4 requires version 0.4.10 of mod 'Sodium' (sodium), but only the wrong version is present: 0.5.0!" */
    private static final Pattern FABRIC = Pattern.compile("(?m)^\\s*- Mod '(.+?)' \\(([\\w-]+)\\) \\S+ (requires|is incompatible with) (.*?) of (?:mod )?(?:'(.+?)' \\(([\\w-]+)\\)|([\\w-]+)),\\s*(.*)$");
    /** Forge and NeoForge: "Mod ID: 'flywheel', Requested by: 'create', Expected range: '[0.6.8,)', Actual version: '[MISSING]'" */
    private static final Pattern FORGE = Pattern.compile("Mod ID: '(\\w+)', Requested by: '(\\w+)', Expected range: '(.*?)', Actual version: '(.*?)'");
    private static final Pattern TWICE = Pattern.compile("(?i)found a duplicate mod (\\w+)|Mod (\\w+) is present in multiple files|duplicate mod(?:id)?s?:? '?(\\w+)'?");
    /** Lines that name the mod which didn't work. */
    private static final List<Pattern> BLAME = List.of(Pattern.compile("Could not execute entrypoint stage .* provided by '([\\w-]+)'"), Pattern.compile("Mixin apply for mod ([\\w-]+) failed"),
            Pattern.compile("(?:Critical injection failure|InvalidInjectionException|InvalidMixinException|InjectionError|MixinApplyError|MixinPreProcessorException).*? from mod ([\\w-]+)"),
            Pattern.compile("Failure message: .+? \\((\\w+)\\) (?:has failed|encountered an error)"), Pattern.compile("(?m)^\\s*Suspected Mods?:.*?\\(([\\w-]+)\\)"));
    private static final Pattern DRIVER = Pattern.compile("(?m)^# C\\s+\\[([\\w.-]+?)\\.(?:dll|so)");

    /** What is known already: nothing, that it closed while it was starting (maybe the player did that), or that it ended with an error. */
    enum Sure { NO, CLOSED, FAILED }

    /** What went wrong with this since that moment, or null when nothing did or nobody can tell. */
    static Found look(Setup s, long since, Sure sure) {
        Path report = newest(s.place().resolve("crash-reports"), "crash-.*\\.txt", since), java = newest(s.place(), "hs_err_pid\\d+\\.log", since), log = s.place().resolve("logs").resolve("latest.log");
        String text = report == null ? "" : read(report), said = changed(log) < since ? "" : read(log);
        Matcher which = Pattern.compile("Launched Version: (\\S+)").matcher(text);
        if (which.find() && !which.group(1).equals(s.file()) && !which.group(1).startsWith("$")) text = ""; // another launcher in the same folder
        boolean refused = FORGE.matcher(said).find() || FABRIC.matcher(said).find() && !said.contains("Sound engine started"); // it closes or shows a page of its own then, without a report
        if (text.isEmpty() && java == null && !refused && sure == Sure.NO) return null;
        Path file = !text.isEmpty() ? report : java != null ? java : log;
        String mark = file.getFileName() + " " + changed(file);
        List<Mods.Mod> all = Mods.in(s).stream().filter(m -> m.on).toList();
        boolean known = !text.isEmpty() || java != null || refused;
        return why(s, all, said + "\n" + text, java == null ? "" : read(java), mark, sure != Sure.NO || changed(file) - since < 300_000, known || sure == Sure.FAILED);
    }

    /** {@code guess}: say something even if there is no reason to be found. */
    private static Found why(Setup s, List<Mods.Mod> all, String text, String java, String mark, boolean early, boolean guess) {
        Matcher m = FABRIC.matcher(text);
        if (m.find()) {
            String a = m.group(1), b = m.group(5) != null ? m.group(5) : m.group(7), id = m.group(6) != null ? m.group(6) : m.group(7);
            List<Mods.Mod> one = by(all, m.group(2));
            if (!m.group(3).equals("requires")) return new Found(a + " and " + b + " can't be used together, so Minecraft didn't start." + off(one, false), one, null, false, mark);
            if (id.equals("minecraft")) return new Found(a + " is made for another Minecraft version." + off(one, true), one, null, false, mark);
            if (m.group(8).contains("missing")) return new Found(a + " needs another mod, and that isn't here: " + b + ".", List.of(), b, false, mark);
            return new Found(a + " needs another version of " + b + "." + off(one, false), one, null, false, mark);
        }
        m = FORGE.matcher(text);
        if (m.find()) {
            List<Mods.Mod> one = by(all, m.group(2));
            String a = one.isEmpty() ? m.group(2) : one.get(0).name, b = m.group(1);
            if (b.equals("minecraft")) return new Found(a + " is made for another Minecraft version." + off(one, true), one, null, false, mark);
            if (m.group(4).contains("MISSING") && !Set.of("forge", "neoforge").contains(b)) return new Found(a + " needs another mod, and that isn't here: " + b + ".", List.of(), b, false, mark);
            return new Found(a + " needs another version of " + (b.equals("forge") ? "Forge" : b.equals("neoforge") ? "NeoForge" : b) + "." + off(one, false), one, null, false, mark);
        }
        if (early && (s.loader == Loader.FORGE || s.loader == Loader.NEOFORGE)) { // some crash before Forge gets to say that
            Map.Entry<Mods.Mod, String> gap = Mods.missing(all);
            if (gap != null) return new Found(gap.getKey().name + " needs another mod, and that isn't here: " + gap.getValue() + ".", List.of(), gap.getValue(), false, mark);
        }
        m = TWICE.matcher(text);
        if (m.find()) {
            String id = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            List<Mods.Mod> same = by(all, id);
            if (same.size() > 1) return new Found(same.get(0).name + " is in here twice, and Minecraft can't start like that. Switch one off, then press Play again.", List.of(same.get(0)), null, false, mark);
        }
        if (text.contains("java.lang.OutOfMemoryError")) return new Found("Minecraft ran out of memory.", List.of(), null, true, mark);
        if (text.contains("Pixel format not accelerated") || text.contains("driver does not appear to support OpenGL"))
            return new Found("The driver of your graphics card is missing or too old. Get the newest one from the page of NVIDIA, AMD or Intel.", List.of(), null, false, mark);
        m = DRIVER.matcher(java);
        if (m.find()) {
            String d = m.group(1).toLowerCase(Locale.ROOT), who = d.startsWith("nv") ? "NVIDIA" : d.startsWith("ati") || d.startsWith("amd") ? "AMD" : d.matches("ig.*icd.*|ig(c|d|x).*") ? "Intel" : null;
            if (who != null) return new Found("Your graphics driver crashed, and Minecraft with it. Get the newest driver from the page of " + who + ".", List.of(), null, false, mark);
        }
        Set<Mods.Mod> guilty = new LinkedHashSet<>();
        for (Pattern p : BLAME) {
            for (m = p.matcher(text); m.find(); ) guilty.addAll(by(all, m.group(1)));
            if (!guilty.isEmpty()) break;
        }
        if (!guilty.isEmpty()) {
            List<Mods.Mod> these = List.copyOf(guilty).subList(0, Math.min(3, guilty.size()));
            return new Found(names(these) + " made Minecraft crash." + off(these, true), these, null, false, mark);
        }
        if (!guess) return null;
        if (!early) return new Found("Minecraft crashed last time, and its report doesn't say why.", List.of(), null, false, mark);
        List<Mods.Mod> own = all.stream().filter(x -> !x.ours).toList(), quick = all.stream().filter(x -> x.ours && !needed(x)).toList();
        if ((own.isEmpty() || s.pack != null) && !quick.isEmpty()) return new Found("Minecraft crashed while it was starting. I switched the speed mods off. Press Play again.", quick, null, false, mark);
        if (!own.isEmpty() && s.pack == null) { // most of the time it is the one that was added last
            Mods.Mod last = own.stream().max(Comparator.comparingLong(x -> changed(x.file))).get();
            return new Found("Minecraft crashed while it was starting. The mod that was added last is " + last.name + "." + off(List.of(last), true), List.of(last), null, false, mark);
        }
        return new Found("Minecraft crashed while it was starting, and its report doesn't say why.", List.of(), null, false, mark);
    }

    /** OXYGEN itself, and the library that nearly every Fabric mod needs. */
    private static boolean needed(Mods.Mod m) { return m.plain().startsWith("oxygen") || m.plain().startsWith("fabric-api"); }

    private static List<Mods.Mod> by(List<Mods.Mod> all, String id) {
        List<Mods.Mod> out = new ArrayList<>(all.stream().filter(m -> m.ids.contains(id) && !needed(m)).toList());
        out.sort(Comparator.comparingLong(m -> changed(m.file))); // the older file first
        return out;
    }

    /** The end of the sentence. What OXYGEN has put there itself, it takes away without asking. {@code clear}: only one mod was named before, so "it" is enough. */
    private static String off(List<Mods.Mod> these, boolean clear) {
        if (these.isEmpty()) return "";
        String it = these.size() > 1 ? "them" : clear ? "it" : these.get(0).name;
        return these.stream().allMatch(m -> m.ours) ? " I switched " + it + " off. Press Play again." : " Switch " + it + " off, then press Play again.";
    }

    private static String names(List<Mods.Mod> these) {
        List<String> n = these.stream().map(m -> m.name).distinct().toList();
        return n.size() == 1 ? n.get(0) : String.join(", ", n.subList(0, n.size() - 1)) + " or " + n.get(n.size() - 1);
    }

    // ------------------------------------------------------------------ files

    private static long changed(Path f) {
        try {
            return Files.getLastModifiedTime(f).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    private static Path newest(Path folder, String name, long since) {
        if (!Files.isDirectory(folder)) return null;
        try (Stream<Path> s = Files.list(folder)) {
            return s.filter(p -> p.getFileName().toString().matches(name) && changed(p) >= since).max(Comparator.comparingLong(Crash::changed)).orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    /** The beginning and the end of it, if it is long. */
    private static String read(Path f) {
        try (var c = Files.newByteChannel(f)) {
            long size = c.size();
            int part = 1 << 20;
            var b = java.nio.ByteBuffer.allocate((int) Math.min(size, 2 * part));
            if (size > 2 * part) {
                b.limit(part);
                while (b.hasRemaining() && c.read(b) > 0) { }
                b.limit(2 * part);
                c.position(size - part);
            }
            while (b.hasRemaining() && c.read(b) > 0) { }
            return new String(b.array(), 0, b.position(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }
}
