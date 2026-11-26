package pl.napojhelper;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

/** Liczy kolejne eventy wg minut w godzinie i okna godzin (czas polski). */
public final class Schedule {
    public static final ZoneId PL = ZoneId.of("Europe/Warsaw");

    private Schedule() {}

    public static ZonedDateTime now() { return ZonedDateTime.now(PL); }

    /** Najbliższy start eventu ściśle po {@code after}. */
    public static ZonedDateTime next(ZonedDateTime after, List<Integer> minutes, String from, String to) {
        LocalTime f = LocalTime.parse(from), t = LocalTime.parse(to);
        ZonedDateTime c = after.withSecond(0).withNano(0);
        for (int i = 0; i < 60 * 24 * 2; i++) {
            c = c.plusMinutes(1);
            if (!minutes.contains(c.getMinute())) continue;
            LocalTime lt = c.toLocalTime();
            if (!lt.isBefore(f) && !lt.isAfter(t)) return c;
        }
        return null;
    }

    /** Ostatni start eventu <= now (do sprawdzenia, czy event właśnie trwa). */
    public static ZonedDateTime last(ZonedDateTime now, List<Integer> minutes, String from, String to) {
        LocalTime f = LocalTime.parse(from), t = LocalTime.parse(to);
        ZonedDateTime c = now.withSecond(0).withNano(0);
        for (int i = 0; i < 60 * 24 * 2; i++) {
            if (minutes.contains(c.getMinute())) {
                LocalTime lt = c.toLocalTime();
                if (!lt.isBefore(f) && !lt.isAfter(t)) return c;
            }
            c = c.minusMinutes(1);
        }
        return null;
    }

    public static ZonedDateTime next(ZonedDateTime after, Config.EventDef e) {
        if (e == null || e.minutes == null || e.minutes.isEmpty()) return null;
        return next(after, e.minutes, e.from, e.to);
    }

    public static ZonedDateTime last(ZonedDateTime now, Config.EventDef e) {
        if (e == null || e.minutes == null || e.minutes.isEmpty()) return null;
        return last(now, e.minutes, e.from, e.to);
    }

    /** Czy event właśnie trwa: wg harmonogramu albo wg scoreboarda. */
    public static boolean active(ZonedDateTime now, Config.EventDef e) {
        if (e == null) return false;
        if (e.sbKeyword != null && !e.sbKeyword.isBlank()) {
            String kw = e.sbKeyword.toLowerCase(java.util.Locale.ROOT);
            for (String l : ScoreboardReader.lines) {
                String ll = l.toLowerCase(java.util.Locale.ROOT);
                if (ll.contains(kw) && (ll.contains("trwa") || ll.contains("aktywn") || ll.contains("teraz") || ll.contains("event:"))) return true;
            }
        }
        ZonedDateTime l = last(now, e);
        return l != null && now.toInstant().toEpochMilli() - l.toInstant().toEpochMilli() < e.durationMin * 60_000L;
    }

    public static String fmt(long seconds) {
        if (seconds < 0) seconds = 0;
        long h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
    }
}
