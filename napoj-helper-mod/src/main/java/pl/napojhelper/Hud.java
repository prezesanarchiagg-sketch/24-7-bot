package pl.napojhelper;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Hud {
    private Hud() {}

    static final int WHITE = 0xFFFFFFFF, GRAY = 0xFFAAAAAA, DARK = 0xFF777777, GOLD = 0xFFFFAA00, GREEN = 0xFF55FF55,
            RED = 0xFFFF5555, AQUA = 0xFF55FFFF, YELLOW = 0xFFFFFF55, PINK = 0xFFFF55FF;
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    /** Ostatni prostokąt HUD na ekranie (do przeciągania w ustawieniach). */
    public static int lastX, lastY, lastW, lastH;

    private static List<Route.Stop> cachedRoute = List.of();
    private static long cachedAt = 0;
    private static final Map<String, ItemStack> ICONS = new HashMap<>();

    // ---------------------------------------------------------------- model wierszy

    private interface Row {
        int width(TextRenderer tr);
        int height();
        void draw(DrawContext ctx, TextRenderer tr, int x, int y, int w);
    }

    private record Text(String text, int color) implements Row {
        public int width(TextRenderer tr) { return tr.getWidth(text); }
        public int height() { return 10; }
        public void draw(DrawContext ctx, TextRenderer tr, int x, int y, int w) { ctx.drawTextWithShadow(tr, text, x, y, color); }
    }

    /** Dwie kolumny: etykieta po lewej, wartość po prawej. */
    private record Pair(String label, int lc, String value, int vc) implements Row {
        public int width(TextRenderer tr) { return tr.getWidth(label) + 8 + tr.getWidth(value); }
        public int height() { return 10; }
        public void draw(DrawContext ctx, TextRenderer tr, int x, int y, int w) {
            ctx.drawTextWithShadow(tr, label, x, y, lc);
            ctx.drawTextWithShadow(tr, value, x + w - tr.getWidth(value), y, vc);
        }
    }

    private record Sep() implements Row {
        public int width(TextRenderer tr) { return 0; }
        public int height() { return 5; }
        public void draw(DrawContext ctx, TextRenderer tr, int x, int y, int w) { ctx.fill(x, y + 2, x + w, y + 3, 0x40FFFFFF); }
    }

    private record Card(ItemStack icon, String name, int color, String status, int statusColor,
                        float progress, String desc, String reward, boolean compact, boolean line) implements Row {
        public int width(TextRenderer tr) {
            if (line) return 14 + tr.getWidth(name) + 10 + tr.getWidth(status);
            int top = 20 + tr.getWidth(name) + 10 + tr.getWidth(status);
            if (compact) return top;
            return Math.max(top, 20 + Math.max(tr.getWidth(desc), tr.getWidth(reward)));
        }
        public int height() {
            if (line) return 11;
            if (compact) return 18;
            int h = 10 + 5;
            if (!desc.isEmpty()) h += 10;
            if (!reward.isEmpty()) h += 10;
            return Math.max(h, 18) + 3;
        }
        public void draw(DrawContext ctx, TextRenderer tr, int x, int y, int w) {
            if (line) {
                ctx.fill(x - 2, y, x, y + 10, color);
                var m = ctx.getMatrices();
                m.pushMatrix();
                m.translate(x + 1, y + 1);
                m.scale(0.5f, 0.5f);
                ctx.drawItem(icon, 0, 0);
                m.popMatrix();
                ctx.drawTextWithShadow(tr, name, x + 12, y + 1, color);
                ctx.drawTextWithShadow(tr, status, x + w - tr.getWidth(status), y + 1, statusColor);
                return;
            }
            int h = height() - (compact ? 0 : 3);
            ctx.fill(x - 2, y - 1, x + w + 2, y + h, 0x30000000 | (color & 0x00FFFFFF));
            ctx.fill(x - 2, y - 1, x, y + h, color);
            ctx.drawItem(icon, x + 1, y + (compact ? 0 : 1));
            int tx = x + 20, ty = y + (compact ? 4 : 1);
            ctx.drawTextWithShadow(tr, name, tx, ty, color);
            ctx.drawTextWithShadow(tr, status, x + w - tr.getWidth(status), ty, statusColor);
            if (compact) return;
            int by = ty + 10;
            ctx.fill(tx, by, x + w, by + 3, 0x60000000);
            ctx.fill(tx, by, tx + (int) ((x + w - tx) * MathHelper.clamp(progress, 0f, 1f)), by + 3, statusColor);
            int ly = by + 5;
            if (!desc.isEmpty()) { ctx.drawTextWithShadow(tr, desc, tx, ly, GRAY); ly += 10; }
            if (!reward.isEmpty()) ctx.drawTextWithShadow(tr, "★ " + reward, tx, ly, GOLD);
        }
    }

    // ---------------------------------------------------------------- pomocnicze

    static ItemStack icon(String id) {
        return ICONS.computeIfAbsent(id, k -> {
            try {
                var item = Registries.ITEM.get(Identifier.of(k));
                return new ItemStack(item == Items.AIR ? Items.CLOCK : item);
            } catch (Exception e) {
                return new ItemStack(Items.CLOCK);
            }
        });
    }

    static List<Route.Stop> route(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        if (now - cachedAt > 500) {
            Config cfg = NapojHelper.cfg;
            int left = Math.max(0, cfg.maxCatchesPerEvent - cfg.caughtThisEvent);
            cachedRoute = Route.plan(cfg, NapojHelper.dim(mc), mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                    now, Math.max(left, 1), 5 * 60_000L);
            cachedAt = now;
        }
        return cachedRoute;
    }

    static String arrow(MinecraftClient mc, double tx, double tz) {
        double dx = tx - mc.player.getX(), dz = tz - mc.player.getZ();
        float target = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float rel = MathHelper.wrapDegrees(target - mc.player.getYaw());
        return ARROWS[Math.floorMod(Math.round(rel / 45f), 8)];
    }

    private static Card eventCard(Config cfg, Config.EventDef e, ZonedDateTime now, boolean line) {
        long nowMs = now.toInstant().toEpochMilli();
        boolean active = Schedule.active(now, e);
        ZonedDateTime next = Schedule.next(now, e);
        ZonedDateTime last = Schedule.last(now, e);
        String status;
        int sc;
        float prog;
        if (active) {
            status = "TRWA!";
            if (e.id.equals("puszki")) status = "TRWA · " + cfg.caughtThisEvent + "/" + cfg.maxCatchesPerEvent;
            sc = GREEN;
            long since = last == null ? 0 : nowMs - last.toInstant().toEpochMilli();
            prog = 1f - since / (float) (e.durationMin * 60_000L);
        } else if (next != null) {
            long left = next.toInstant().toEpochMilli() - nowMs;
            status = "za " + Schedule.fmt(left / 1000) + " · " + next.format(NapojHelper.HM);
            sc = left <= cfg.alertSeconds * 1000L ? YELLOW : WHITE;
            long period = last == null ? 30 * 60_000L : next.toInstant().toEpochMilli() - last.toInstant().toEpochMilli();
            prog = 1f - left / (float) Math.max(1, period);
        } else {
            status = "godziny nieznane";
            sc = DARK;
            prog = 0;
        }
        return new Card(icon(e.icon), e.name, e.color, status, sc, prog, e.desc, e.reward, cfg.hudCompact, line);
    }

    // ---------------------------------------------------------------- budowanie

    private static List<Row> build(MinecraftClient mc, Config cfg) {
        List<Row> rows = new ArrayList<>();
        ZonedDateTime now = Schedule.now();
        long nowMs = now.toInstant().toEpochMilli();

        if (cfg.showClock) {
            rows.add(new Pair("☕ STREFA NAPOJOWA", GOLD, now.format(NapojHelper.HM), WHITE));
        }

        if (cfg.showEvents) {
            // który event jest „najważniejszy”: trwający albo najbliższy
            Config.EventDef focus = null;
            long best = Long.MAX_VALUE;
            List<Config.EventDef> visible = new ArrayList<>();
            for (Config.EventDef e : cfg.events) {
                if (!e.show) continue;
                boolean active = Schedule.active(now, e);
                ZonedDateTime n = Schedule.next(now, e);
                if (!active && n == null && !cfg.showUnknownEvents) continue;
                visible.add(e);
                long key = active ? Long.MIN_VALUE : n.toInstant().toEpochMilli();
                if (key < best) { best = key; focus = e; }
            }
            boolean any = false;
            for (Config.EventDef e : visible) {
                if (!any && !rows.isEmpty()) rows.add(new Sep());
                boolean line = cfg.hudCompact || (cfg.expandOnlyNext && e != focus);
                rows.add(eventCard(cfg, e, now, line));
                any = true;
            }
            if (any && cfg.bossSet && cfg.bossDim.equals(NapojHelper.dim(mc))) {
                double dx = cfg.bossX + 0.5 - mc.player.getX(), dz = cfg.bossZ + 0.5 - mc.player.getZ();
                rows.add(new Pair("  Spawn bossa", GRAY, arrow(mc, cfg.bossX + 0.5, cfg.bossZ + 0.5) + " " + (int) Math.sqrt(dx * dx + dz * dz) + " m", RED));
            }
        }

        boolean sep = false;
        if (cfg.showSession) {
            rows.add(new Sep()); sep = true;
            if (cfg.sessionStart > 0) {
                long left = (cfg.sessionStart + cfg.sessionMinutes * 60_000L - nowMs) / 1000;
                rows.add(new Pair("⌛ Twój czas w strefie", GRAY, Schedule.fmt(left), left <= 300 ? RED : GREEN));
            } else {
                rows.add(new Pair("⌛ Twój czas w strefie", GRAY, "wciśnij I po wejściu", DARK));
            }
        }

        if (cfg.showDrinks) {
            if (!sep) rows.add(new Sep());
            rows.add(new Pair("◆ Napoje", GRAY, cfg.drinks + (ScoreboardReader.drinks != null ? " ✔" : ""), AQUA));
            for (Config.Target t : cfg.targets) {
                if (t.price > cfg.drinks) {
                    rows.add(new Pair("   do: " + t.name, DARK, "brakuje " + (t.price - cfg.drinks), YELLOW));
                    break;
                }
            }
        }

        if (cfg.showLlama) {
            if (ScoreboardReader.llamaFound) {
                double dx = ScoreboardReader.llamaX + 0.5 - mc.player.getX(), dz = ScoreboardReader.llamaZ + 0.5 - mc.player.getZ();
                String y = "";
                if (ScoreboardReader.llamaHasY) {
                    double dy = ScoreboardReader.llamaY - mc.player.getY();
                    y = dy > 3 ? " ▲" : dy < -3 ? " ▼" : "";
                }
                rows.add(new Pair("♞ Lama", GRAY, arrow(mc, ScoreboardReader.llamaX + 0.5, ScoreboardReader.llamaZ + 0.5) + " "
                        + (int) Math.sqrt(dx * dx + dz * dz) + " m" + y, PINK));
            } else if (ScoreboardReader.llamaLine != null) {
                rows.add(new Pair("♞ Lama", GRAY, ScoreboardReader.llamaLine, DARK));
            }
        }
        if (cfg.sbShowWatched && !cfg.hudCompact) {
            for (String w : ScoreboardReader.watched) rows.add(new Text("  » " + w, DARK));
        }

        if (cfg.showRoute) {
            rows.add(new Sep());
            String dim = NapojHelper.dim(mc);
            long total = cfg.pallets.stream().filter(p -> p.dim.equals(dim)).count();
            long ready = cfg.pallets.stream().filter(p -> p.dim.equals(dim) && Route.readyAt(cfg, p) <= nowMs).count();
            if (total == 0) {
                rows.add(new Text("▣ Palety: jeszcze żadnej nie widziałem", DARK));
                if (!cfg.hudCompact) rows.add(new Text("   podejdź do palety albo celuj w nią + J", DARK));
            } else {
                rows.add(new Pair("▣ Palety", GRAY, ready + " dostępne / " + total, ready > 0 ? GREEN : YELLOW));
                List<Route.Stop> r = route(mc);
                int shown = Math.min(cfg.hudCompact ? 1 : cfg.hudMaxPallets, r.size());
                for (int i = 0; i < shown; i++) {
                    Route.Stop st = r.get(i);
                    Config.Pallet p = st.pallet();
                    long rl = Route.readyAt(cfg, p) - nowMs;
                    String status = rl <= 0 ? "dostępna" : "wraca za " + Schedule.fmt(rl / 1000);
                    if (i == 0) {
                        double dx = p.x + 0.5 - mc.player.getX(), dy = p.y + 0.5 - mc.player.getY(), dz = p.z + 0.5 - mc.player.getZ();
                        int d = (int) Math.sqrt(dx * dx + dy * dy + dz * dz);
                        rows.add(new Pair(" ➜ Idź: " + p.name, rl <= 0 ? GREEN : YELLOW,
                                arrow(mc, p.x + 0.5, p.z + 0.5) + " " + d + " m" + (dy > 2 ? " ▲" : dy < -2 ? " ▼" : "") + " · " + status,
                                rl <= 0 ? GREEN : YELLOW));
                    } else {
                        rows.add(new Pair("   potem " + p.name, DARK, "+" + (int) st.distFromPrev() + " m · " + status, rl <= 0 ? WHITE : DARK));
                    }
                }
                if (!cfg.hudCompact) {
                    int sec = cfg.palletRespawnSec > 0 ? cfg.palletRespawnSec : cfg.learnedRespawnSec;
                    rows.add(new Text("   odnowienie palety: " + (sec > 0 ? "~" + Schedule.fmt(sec) + (cfg.palletRespawnSec > 0 ? "" : " (zmierzone)") : "jeszcze nie zmierzone"), DARK));
                }
            }
        }
        if (!rows.isEmpty() && rows.get(0) instanceof Sep) rows.remove(0);
        return rows;
    }

    // ---------------------------------------------------------------- rysowanie

    public static void render(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Config cfg = NapojHelper.cfg;
        if (mc.player == null || cfg == null || !cfg.hudVisible || mc.options.hudHidden) return;
        if (mc.currentScreen instanceof SettingsScreen) return; // ustawienia rysują podgląd same
        draw(ctx, mc, cfg, false);
    }

    public static void draw(DrawContext ctx, MinecraftClient mc, Config cfg, boolean highlight) {
        if (mc.player == null) return;
        TextRenderer tr = mc.textRenderer;
        List<Row> rows = build(mc, cfg);
        int w = 170;
        int h = 0;
        for (Row r : rows) { w = Math.max(w, r.width(tr)); h += r.height(); }
        float s = (float) MathHelper.clamp(cfg.hudScale, 0.4, 2.0);
        int pad = 4;
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        // nie mieści się — zmniejsz, żeby nie wychodził poza ekran
        float fit = Math.min((sh - 4f) / (h + pad * 2), (sw * 0.6f) / (w + pad * 2));
        if (fit < s) s = Math.max(0.3f, fit);
        int boxW = (int) ((w + pad * 2) * s), boxH = (int) ((h + pad * 2) * s);
        int x = MathHelper.clamp(cfg.hudX, 0, Math.max(0, sw - boxW));
        int y = MathHelper.clamp(cfg.hudY, 0, Math.max(0, sh - boxH));
        lastX = x; lastY = y; lastW = boxW; lastH = boxH;

        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(s, s);
        int bg = (MathHelper.clamp(cfg.hudBgAlpha, 0, 255) << 24);
        ctx.fill(0, 0, w + pad * 2, h + pad * 2, bg);
        if (highlight) ctx.drawStrokedRectangle(0, 0, w + pad * 2, h + pad * 2, 0xFFFFFF55);
        int cy = pad;
        for (Row r : rows) {
            r.draw(ctx, tr, pad, cy, w);
            cy += r.height();
        }
        m.popMatrix();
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
              .append(" §7+").append((int) st.distFromPrev()).append("m, będziesz za ").append(Schedule.fmt(st.etaMs() / 1000));
            if (st.waitMs() > 0) sb.append(" (poczekasz ").append(Schedule.fmt(st.waitMs() / 1000)).append(")");
        }
        return sb.toString();
    }
}
