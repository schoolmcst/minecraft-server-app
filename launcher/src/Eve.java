import java.time.Duration;
import java.time.LocalDateTime;

/** What you say on New Year's Eve and the day after, while there is nothing else to say. */
final class Eve {
    private static final long OPENED = System.nanoTime();

    private Eve() { }

    /** The clock of the computer. For tests it can start anywhere: -Doxygen.now=2026-12-31T23:59:50 */
    static LocalDateTime now() {
        String s = System.getProperty("oxygen.now");
        return s == null ? LocalDateTime.now() : LocalDateTime.parse(s).plusNanos(System.nanoTime() - OPENED);
    }

    static String line(LocalDateTime d) {
        if (d.getDayOfYear() == 1) return "Happy New Year!";
        if (d.getMonthValue() != 12 || d.getDayOfMonth() != 31) return null;
        int next = d.getYear() + 1;
        long s = (Duration.between(d, LocalDateTime.of(next, 1, 1, 0, 0)).toMillis() + 999) / 1000, m = (s + 59) / 60;
        if (s <= 60) return s + (s == 1 ? " second" : " seconds") + " until " + next + "!";
        if (m < 60) return m + " minutes until " + next + "!";
        return m / 60 + (m / 60 == 1 ? " hour" : " hours") + (m % 60 == 0 ? "" : " and " + m % 60 + (m % 60 == 1 ? " minute" : " minutes")) + " until " + next + "!";
    }
}
