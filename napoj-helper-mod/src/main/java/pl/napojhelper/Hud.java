package pl.napojhelper;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.math.MathHelper;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

public final class Hud {
    private Hud() {}

    private static final int WHITE = 0xFFFFFFFF, GRAY = 0xFFAAAAAA, GOLD = 0xFFFFAA00, GREEN = 0xFF55FF55,
            RED = 0xFFFF5555, AQUA = 0xFF55FFFF, YELLOW = 0xFFFFFF55;
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    private record Line(String text, int color) {}

    private static List<Route.Stop> cachedRoute = List.of();
    private static long cachedAt = 0;

    static List<Route.Stop> route(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        if (now - cachedAt > 500) {
            Config cfg = NapojHelper.cfg;
            int left = Math.max(0, cfg.maxCatchesPerEvent - cfg.caughtThisEvent);
            cachedRoute = Route.plan(cfg, NapojHelper.dim(mc), mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                    now, left, 5 * 60_000L);
            cachedAt = now;
        }
        return cachedRoute;
    }

    static String arrow(MinecraftClient mc, double tx, double tz) {
        double dx = tx - mc.player.getX(), dz = tz - mc.player.getZ();
        float target = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float rel = MathHelper.wrapDegrees(target - mc.player.getYaw());
        int i = Math.floorMod(Math.round(rel / 45f), 8);
        return ARROWS[i];
    }

    public static void render(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Config cfg = NapojHelper.cfg;
        if (mc.player == null || cfg == null || !cfg.hudVisible || mc.options.hudHidden) return;

        List<Line> lines = new ArrayList<>();
        ZonedDateTime now = Schedule.now();
        long nowMs = now.toInstant().toEpochMilli();
        lines.add(new Line("Strefa Napojowa  " + now.format(NapojHelper.HM), GOLD));

        // puszki
        ZonedDateTime lastCan = Schedule.last(now, cfg.canMinutes, cfg.canFrom, cfg.canTo);
        ZonedDateTime nextCan = Schedule.next(now, cfg.canMinutes, cfg.canFrom, cfg.canTo);
        boolean canActive = lastCan != null && nowMs - lastCan.toInstant().toEpochMilli() < cfg.eventActiveMinutes * 60_000L;
        String caught = " [" + cfg.caughtThisEvent + "/" + cfg.maxCatchesPerEvent + ", max " + cfg.maxActiveCans + " naraz]";
        if (canActive) lines.add(new Line("Puszki: TRWA" + caught, GREEN));
        else if (nextCan != null) {
            long s = (nextCan.toInstant().toEpochMilli() - nowMs) / 1000;
            lines.add(new Line("Puszki: za " + Schedule.fmt(s) + " (" + nextCan.format(NapojHelper.HM) + ")", s <= cfg.alertSeconds ? YELLOW : WHITE));
        } else lines.add(new Line("Puszki: brak w harmonogramie", GRAY));

        // boss
        ZonedDateTime nextBoss = Schedule.next(now, cfg.bossMinutes, cfg.bossFrom, cfg.bossTo);
        if (nextBoss != null) {
            long s = (nextBoss.toInstant().toEpochMilli() - nowMs) / 1000;
            String extra = "";
            if (cfg.bossSet && cfg.bossDim.equals(NapojHelper.dim(mc))) {
                double dx = cfg.bossX + 0.5 - mc.player.getX(), dz = cfg.bossZ + 0.5 - mc.player.getZ();
                extra = "  " + arrow(mc, cfg.bossX + 0.5, cfg.bossZ + 0.5) + " " + (int) Math.sqrt(dx * dx + dz * dz) + "m";
            }
            lines.add(new Line("Boss: za " + Schedule.fmt(s) + " (" + nextBoss.format(NapojHelper.HM) + ")" + extra + "  TOP3=64/48/32",
                    s <= cfg.alertSeconds ? YELLOW : WHITE));
        }

        // sesja
        if (cfg.sessionStart > 0) {
            long left = (cfg.sessionStart + cfg.sessionMinutes * 60_000L - nowMs) / 1000;
            lines.add(new Line("Sesja: zostało " + Schedule.fmt(left), left <= 300 ? RED : GREEN));
        } else {
            lines.add(new Line("Sesja: nieaktywna (I = start)", GRAY));
        }

        // napoje / cel
        String goal = "";
        for (Config.Target t : cfg.targets) {
            if (t.price > cfg.drinks) { goal = "  → " + t.name + " brakuje " + (t.price - cfg.drinks); break; }
        }
        if (goal.isEmpty() && !cfg.targets.isEmpty()) goal = "  → stać cię na wszystkie cele";
        lines.add(new Line("Napoje: " + cfg.drinks + (ScoreboardReader.drinks != null ? " (scoreboard)" : "") + goal, AQUA));

        // lama ze scoreboarda
        if (ScoreboardReader.llamaFound) {
            double dx = ScoreboardReader.llamaX + 0.5 - mc.player.getX(), dz = ScoreboardReader.llamaZ + 0.5 - mc.player.getZ();
            String y = "";
            if (ScoreboardReader.llamaHasY) {
                double dy = ScoreboardReader.llamaY - mc.player.getY();
                y = dy > 3 ? " ▲" : dy < -3 ? " ▼" : "";
            }
            lines.add(new Line("Lama: " + arrow(mc, ScoreboardReader.llamaX + 0.5, ScoreboardReader.llamaZ + 0.5) + " "
                    + (int) Math.sqrt(dx * dx + dz * dz) + "m" + y + "  (" + ScoreboardReader.llamaX
                    + (ScoreboardReader.llamaHasY ? " " + ScoreboardReader.llamaY : "") + " " + ScoreboardReader.llamaZ + ")", 0xFFFF55FF));
        } else if (ScoreboardReader.llamaLine != null) {
            lines.add(new Line("Lama: " + ScoreboardReader.llamaLine, GRAY));
        }
        if (cfg.sbShowWatched) {
            for (String w : ScoreboardReader.watched) lines.add(new Line("SB: " + w, GRAY));
        }

        // trasa
        if (!cfg.pallets.isEmpty()) {
            List<Route.Stop> r = route(mc);
            if (r.isEmpty()) {
                lines.add(new Line("Trasa: brak gotowych palet w ciągu 5 min", GRAY));
            } else {
                double total = 0;
                for (Route.Stop st : r) total += st.distFromPrev();
                lines.add(new Line("Trasa: " + r.size() + " palet, " + (int) total + "m, ~" + Schedule.fmt(r.get(r.size() - 1).etaMs() / 1000), WHITE));
                int shown = Math.min(cfg.hudMaxPallets, r.size());
                for (int i = 0; i < shown; i++) {
                    Route.Stop st = r.get(i);
                    Config.Pallet p = st.pallet();
                    long ready = Route.readyAt(cfg, p) - nowMs;
                    String status = ready <= 0 ? "GOTOWA" : "za " + Schedule.fmt(ready / 1000);
                    String txt;
                    if (i == 0) {
                        double dx = p.x + 0.5 - mc.player.getX(), dy = p.y + 0.5 - mc.player.getY(), dz = p.z + 0.5 - mc.player.getZ();
                        txt = "> " + p.name + " " + arrow(mc, p.x + 0.5, p.z + 0.5) + " " + (int) Math.sqrt(dx * dx + dy * dy + dz * dz) + "m " + status
                                + (dy > 2 ? " ▲" : dy < -2 ? " ▼" : "");
                    } else {
                        txt = "  " + (i + 1) + ". " + p.name + " +" + (int) st.distFromPrev() + "m " + status;
                    }
                    lines.add(new Line(txt, i == 0 ? (ready <= 0 ? GREEN : YELLOW) : (ready <= 0 ? WHITE : GRAY)));
                }
            }
            long readyCount = cfg.pallets.stream().filter(p -> Route.readyAt(cfg, p) <= nowMs).count();
            lines.add(new Line("Palety gotowe: " + readyCount + "/" + cfg.pallets.size(), GRAY));
        } else {
            lines.add(new Line("Brak palet — celuj w paletę i wciśnij P", GRAY));
        }

        TextRenderer tr = mc.textRenderer;
        int w = 0;
        for (Line l : lines) w = Math.max(w, tr.getWidth(l.text()));
        int x = cfg.hudX, y = cfg.hudY, lh = tr.fontHeight + 1;
        ctx.fill(x - 2, y - 2, x + w + 2, y + lines.size() * lh + 1, 0x80000000);
        for (Line l : lines) {
            ctx.drawTextWithShadow(tr, l.text(), x, y, l.color());
            y += lh;
        }
    }

    static String routeReport() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return "";
        List<Route.Stop> r = route(mc);
        if (r.isEmpty()) return "Brak palet do zebrania w ciągu 5 min.";
        StringBuilder sb = new StringBuilder("§6Trasa (" + r.size() + "):");
        for (int i = 0; i < r.size(); i++) {
            Route.Stop st = r.get(i);
            Config.Pallet p = st.pallet();
            sb.append("\n§e").append(i + 1).append(". §f").append(p.name).append(" ").append(p.x).append(" ").append(p.y).append(" ").append(p.z)
              .append(" §7+").append((int) st.distFromPrev()).append("m, ETA ").append(Schedule.fmt(st.etaMs() / 1000));
            if (st.waitMs() > 0) sb.append(" (czekasz ").append(Schedule.fmt(st.waitMs() / 1000)).append(")");
        }
        return sb.toString();
    }
}
