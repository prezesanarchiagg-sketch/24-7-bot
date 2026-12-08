package dev.pocketphone.client;

import java.util.Locale;

/** Your statistics on this server and the badges you've earned. */
public final class StatsApp extends MiniApp {
    private int tab;

    @Override
    public void opened(PhoneScreen.Ui ui) { Apps.WEATHER.requestStats(); }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        Apps.WEATHER.requestStats();
        ui.header("Stats");
        int y = ui.top + 16;
        ui.tabs(new String[]{"Badges", "Numbers"}, tab, y, 0xFF5856D6, i -> tab = i);
        Badges.Snapshot s = Badges.snapshot();
        int listTop = y + 16;
        ui.clip(ui.x, listTop, ui.x + ui.w, ui.bottom);
        int ry = listTop - ui.scroll(), start = ry;
        if (s == null) { ui.unclip(); return; }
        if (tab == 0) {
            long n = Badges.ALL.stream().filter(b -> Badges.has(b.code())).count();
            ui.center(n + " of " + Badges.ALL.size() + " earned · shown on your profile", ui.x + ui.w / 2, ry + 2, ui.sub(), 0.6f);
            ry += 12;
            for (Badges.Badge b : Badges.ALL) {
                boolean got = Badges.has(b.code());
                long v = Math.min(b.goal(), b.value().applyAsLong(s));
                ui.round(ui.x + 4, ry, ui.x + ui.w - 4, ry + 26, 6, ui.card());
                ui.circle(ui.x + 16, ry + 13, 9, got ? b.color() : ui.line());
                ui.big(b.glyph(), ui.x + 16, ry + 9, got ? 0xFFFFFFFF : ui.sub(), 0.9f, true);
                ui.text(b.name() + (got ? "  ✔" : ""), ui.x + 30, ry + 4, got ? ui.text() : ui.sub(), 0.8f);
                ui.text(b.how(), ui.x + 30, ry + 13, ui.sub(), 0.6f);
                int bw = ui.w - 42;
                if (!got) {
                    ui.fill(ui.x + 30, ry + 21, ui.x + 30 + bw, ry + 23, ui.line());
                    ui.fill(ui.x + 30, ry + 21, ui.x + 30 + (int) (bw * v / (double) b.goal()), ry + 23, b.color());
                    String prog = shortNum(v) + "/" + shortNum(b.goal());
                    ui.text(prog, ui.x + ui.w - 10 - (int) (ui.width(prog) * 0.5f), ry + 14, ui.sub(), 0.5f);
                }
                String unlock = Cosmetics.unlockText(b.code());
                if (unlock != null) ui.text("🎁", ui.x + ui.w - 16, ry + 4, got ? 0xFFFFB300 : ui.sub(), 0.7f);
                ry += 28;
            }
        } else {
            String[][] rows = {
                    {"Played", hours(s.playTicks())},
                    {"Walked", km(s.walkCm())},
                    {"Flown (elytra)", km(s.flyCm())},
                    {"Blocks mined", String.format(Locale.ROOT, "%,d", s.mined())},
                    {"Diamond ores", Long.toString(s.diamonds())},
                    {"Mobs defeated", String.format(Locale.ROOT, "%,d", s.mobKills())},
                    {"Players defeated", Long.toString(s.playerKills())},
                    {"Deaths", Long.toString(s.deaths())},
                    {"Alive for", hours(s.sinceDeath())},
                    {"Jumps", String.format(Locale.ROOT, "%,d", s.jumps())},
                    {"Phone friends", Integer.toString(s.friends())}};
            ui.round(ui.x + 4, ry, ui.x + ui.w - 4, ry + rows.length * 13 + 6, 6, ui.card());
            ry += 4;
            for (String[] r : rows) {
                ui.text(r[0], ui.x + 10, ry + 2, ui.sub(), 0.72f);
                ui.text(r[1], ui.x + ui.w - 10 - (int) (ui.width(r[1]) * 0.72f), ry + 2, ui.text(), 0.72f);
                ry += 13;
            }
            ry += 6;
            ui.center("Numbers are for this world / server.", ui.x + ui.w / 2, ry + 4, ui.sub(), 0.6f);
            ry += 14;
        }
        ui.unclip();
        ui.maxScroll(ry - start - (ui.bottom - listTop));
    }

    static String shortNum(long v) {
        if (v >= 10_000) return (v / 1000) + "k";
        if (v >= 1000) return String.format(Locale.ROOT, "%.1fk", v / 1000.0);
        return Long.toString(v);
    }

    static String hours(long ticks) {
        long m = ticks / 1200;
        return m >= 60 ? (m / 60) + " h " + (m % 60) + " min" : m + " min";
    }

    static String km(long cm) {
        return cm >= 100_000 ? String.format(Locale.ROOT, "%.1f km", cm / 100_000.0) : (cm / 100) + " m";
    }
}
