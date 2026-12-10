package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** About the server you're on: ping, how fast it runs (TPS), who's online and how long you've played. */
public final class ServerApp extends MiniApp {
    private static long lastTicks = -1, lastNanos, joinedAt;
    private static double tps = 20;
    private static Object world;

    /** Measures the server's speed from how fast the world clock moves (every client tick). */
    public static void tick(MinecraftClient mc) {
        if (mc.world == null) { world = null; lastTicks = -1; return; }
        if (mc.world != world) { world = mc.world; lastTicks = -1; joinedAt = System.currentTimeMillis(); tps = 20; }
        long now = System.nanoTime(), ticks = mc.world.getTime();
        if (lastTicks < 0) { lastTicks = ticks; lastNanos = now; return; }
        double secs = (now - lastNanos) / 1e9;
        if (secs >= 3) {
            double m = (ticks - lastTicks) / secs;
            tps = Math.max(0, Math.min(20, tps * 0.5 + m * 0.5));
            lastTicks = ticks;
            lastNanos = now;
        }
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        ui.header("Server");
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.getNetworkHandler() == null) return;
        int x0 = ui.x + 5, x1 = ui.x + ui.w - 5, y = ui.top + 16;
        boolean single = mc.isInSingleplayer();
        String name = single ? "Singleplayer" : mc.getCurrentServerEntry() != null ? mc.getCurrentServerEntry().name : "Server";
        String addr = single ? "This computer" : mc.getCurrentServerEntry() != null ? mc.getCurrentServerEntry().address : "";
        PlayerListEntry me = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        int ping = me == null ? 0 : me.getLatency();
        ui.round(x0, y, x1, y + 30, 8, 0xFF1C1C1E);
        ui.text(ui.trim(name, (int) ((x1 - x0 - 12) / 0.85f)), x0 + 6, y + 5, 0xFFFFFFFF, 0.85f);
        ui.text(ui.trim(addr, (int) ((x1 - x0 - 12) / 0.6f)), x0 + 6, y + 18, 0xFF8E8E93, 0.6f);
        y += 34;
        int bw = (x1 - x0 - 6) / 3;
        stat(ui, x0, y, bw, single ? "–" : ping + "ms", "Ping", ping < 80 ? 0xFF34C759 : ping < 200 ? 0xFFFF9F0A : 0xFFFF453A);
        stat(ui, x0 + bw + 3, y, bw, String.format(Locale.ROOT, "%.1f", tps), "TPS", tps > 18 ? 0xFF34C759 : tps > 12 ? 0xFFFF9F0A : 0xFFFF453A);
        List<PlayerListEntry> list = new ArrayList<>(mc.getNetworkHandler().getPlayerList());
        stat(ui, x0 + 2 * (bw + 3), y, bw, Integer.toString(list.size()), "Online", 0xFF0A84FF);
        y += 32;
        long mins = (System.currentTimeMillis() - joinedAt) / 60000;
        ui.text("Playing for " + (mins >= 60 ? mins / 60 + "h " : "") + mins % 60 + "m · day " + (mc.world.getTimeOfDay() / 24000 + 1), x0 + 2, y, ui.sub(), 0.6f);
        y += 11;
        ui.text("PLAYERS", x0 + 2, y, ui.sub(), 0.6f);
        y += 9;
        int listTop = y;
        ui.clip(ui.x, listTop, ui.x + ui.w, ui.bottom);
        int ry = listTop - ui.scroll(), start = ry;
        list.sort((a, b) -> Compat.name(a.getProfile()).compareToIgnoreCase(Compat.name(b.getProfile())));
        for (PlayerListEntry e : list) {
            ui.round(x0, ry, x1, ry + 16, 5, ui.card());
            ui.head(Compat.id(e.getProfile()), x0 + 3, ry + 2, 12);
            ui.text(ui.trim(Compat.name(e.getProfile()), (int) ((x1 - x0 - 60) / 0.7f)), x0 + 19, ry + 4, ui.text(), 0.7f);
            String p = e.getLatency() + "ms";
            ui.text(p, x1 - 5 - (int) (ui.width(p) * 0.6f), ry + 5, e.getLatency() < 150 ? 0xFF34C759 : 0xFFFF9F0A, 0.6f);
            ry += 18;
        }
        ui.unclip();
        ui.maxScroll(ry - start - (ui.bottom - listTop));
    }

    private static void stat(PhoneScreen.Ui ui, int x, int y, int w, String v, String label, int color) {
        ui.round(x, y, x + w, y + 28, 7, ui.card());
        ui.big(v, x + w / 2f, y + 5, color, 0.95f, true);
        ui.center(label, x + w / 2, y + 18, ui.sub(), 0.55f);
    }
}
