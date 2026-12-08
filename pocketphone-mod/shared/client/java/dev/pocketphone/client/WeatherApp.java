package dev.pocketphone.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.ClientStatusC2SPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.stat.Stats;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;

import java.util.Locale;

/** Weather, game time, when night comes, the moon phase and whether phantoms will come for you. */
public final class WeatherApp extends MiniApp {
    static final String[] MOONS = {"Full moon", "Waning gibbous", "Last quarter", "Waning crescent", "New moon", "Waxing crescent", "First quarter", "Waxing gibbous"};
    private long asked;

    @Override public boolean dark() { return true; }

    @Override
    public void opened(PhoneScreen.Ui ui) { requestStats(); }

    void requestStats() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() != null && System.currentTimeMillis() - asked > 5000) {
            asked = System.currentTimeMillis();
            mc.getNetworkHandler().sendPacket(new ClientStatusC2SPacket(ClientStatusC2SPacket.Mode.REQUEST_STATS));
        }
    }

    static String clock(long t) {
        int h = (int) ((t / 1000 + 6) % 24), m = (int) ((t % 1000) * 60 / 1000);
        return String.format(Locale.ROOT, "%02d:%02d", h, m);
    }

    static String mins(long ticks) {
        long s = ticks / 20;
        if (s >= 60) return (s / 60) + " min " + (s % 60) + " s";
        return s + " s";
    }

    @Override
    public void draw(PhoneScreen.Ui ui) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) { ui.header("Weather"); return; }
        long tod = mc.world.getTimeOfDay();
        long t = Math.floorMod(tod, 24000L);
        boolean night = t >= 13000 && t < 23000;
        boolean rain = mc.world.isRaining(), thunder = mc.world.isThundering();
        String dim = ClientPhone.dimension();
        boolean overworld = dim.equals("overworld");
        BlockPos pos = mc.player.getBlockPos();
        RegistryEntry<Biome> b = mc.world.getBiome(pos);
        String biome = b.getKey().map(k -> k.getValue().getPath()).orElse("unknown").replace('_', ' ');
        boolean snow = b.value().hasPrecipitation() && b.value().getTemperature() < 0.15f;
        boolean dry = !b.value().hasPrecipitation();

        // sky
        int top, bot;
        if (!overworld) { top = dim.equals("the_nether") ? 0xFF4A0A0A : 0xFF1A1030; bot = 0xFF000000; }
        else if (thunder) { top = 0xFF2A2A35; bot = 0xFF101015; }
        else if (rain) { top = 0xFF46546A; bot = 0xFF1C2430; }
        else if (night) { top = 0xFF0B1030; bot = 0xFF02030A; }
        else if (t > 11500) { top = 0xFFE0703A; bot = 0xFF3A2050; }
        else if (t > 22500 || t < 500) { top = 0xFFF2A65A; bot = 0xFF4A6FA5; }
        else { top = 0xFF3D8FE0; bot = 0xFF9FD2FF; }
        ui.gradient(ui.x, ui.y, ui.x + ui.w, ui.y + ui.h, top, bot);
        ui.header("Weather");

        int cx = ui.x + ui.w / 2;
        int y = ui.top + 18;
        ui.center(biome.substring(0, 1).toUpperCase(Locale.ROOT) + biome.substring(1), cx, y, 0xFFFFFFFF, 0.9f);
        y += 14;
        // big icon
        if (!overworld) {
            ui.big(dim.equals("the_nether") ? "🔥" : "✦", cx, y, 0xFFFF7043, 2.5f, true);
        } else if (thunder) {
            cloud(ui, cx, y + 10, 0xFF606070);
            ui.big("⚡", cx, y + 14, 0xFFFFEB3B, 1.6f, true);
        } else if (rain) {
            cloud(ui, cx, y + 10, 0xFFB0B8C4);
            long f = System.currentTimeMillis() / 80;
            for (int i = 0; i < 6; i++) {
                int dx = cx - 15 + i * 6, dy = y + 22 + (int) ((f + i * 3) % 10);
                ui.fill(dx, dy, dx + 1, dy + 3, snow ? 0xFFFFFFFF : 0xFF64B5F6);
            }
        } else if (night) {
            moon(ui, cx, y + 12, 11, (int) ((tod / 24000L) % 8));
        } else {
            ui.circle(cx, y + 12, 11, 0xFFFFD54F);
            ui.circle(cx, y + 12, 8, 0xFFFFEB3B);
        }
        y += 34;
        String cond = !overworld ? (dim.equals("the_nether") ? "Always hot" : "Endless night")
                : thunder ? "Thunderstorm" : rain ? (snow ? "Snowing" : dry ? "Cloudy (no rain here)" : "Raining") : night ? "Clear night" : "Clear";
        ui.big(cond, cx, y, 0xFFFFFFFF, 1.2f, true);
        y += 14;
        ui.center("Day " + (tod / 24000L + 1) + " · " + clock(t), cx, y, 0xDDFFFFFF, 0.8f);
        y += 16;

        // cards
        int x0 = ui.x + 6, w = ui.w - 12;
        String nightText;
        if (!overworld) nightText = "No day or night here";
        else if (night) nightText = "Night · sunrise in " + mins(23000 - t);
        else nightText = "Night in " + mins(t < 13000 ? 13000 - t : 24000 - t + 13000);
        card(ui, x0, y, w, "☾", "NIGHT", nightText); y += 24;
        boolean canSleep = overworld && (t >= 12542 && t <= 23459 || thunder);
        card(ui, x0, y, w, "▭", "BED", !overworld ? "Beds explode here!" : canSleep ? "You can sleep now" : "Sleep after " + clock(12542)); y += 24;
        int phase = (int) ((tod / 24000L) % 8);
        card(ui, x0, y, w, "◐", "MOON", MOONS[phase] + (phase == 0 ? " · most slimes" : phase == 4 ? " · fewest slimes" : "")); y += 24;

        // phantoms
        requestStats();
        int rest = mc.player.getStatHandler().getStat(Stats.CUSTOM.getOrCreateStat(Stats.TIME_SINCE_REST));
        String ph;
        int phCol = 0xFFFFFFFF;
        if (rest >= 72000) { ph = "Phantoms can come! Sleep soon"; phCol = 0xFFFF6E6E; }
        else ph = "Safe for " + (72000 - rest) / 24000 + " d " + mins((72000 - rest) % 24000).replaceAll(" \\d+ s$", "") + " more";
        card(ui, x0, y, w, "☠", "PHANTOMS", ph, phCol); y += 24;
        if (rain && overworld) card(ui, x0, y, w, "♒", "FISHING", "Rain = faster bites");
    }

    private static void card(PhoneScreen.Ui ui, int x, int y, int w, String icon, String title, String text) { card(ui, x, y, w, icon, title, text, 0xFFFFFFFF); }

    private static void card(PhoneScreen.Ui ui, int x, int y, int w, String icon, String title, String text, int color) {
        ui.round(x, y, x + w, y + 21, 7, 0x40FFFFFF);
        ui.big(icon, x + 10, y + 6, 0xFFFFFFFF, 1f, true);
        ui.text(title, x + 20, y + 3, 0xAAFFFFFF, 0.55f);
        ui.text(ui.trim(text, (int) ((w - 24) / 0.72f)), x + 20, y + 11, color, 0.72f);
    }

    private static void cloud(PhoneScreen.Ui ui, int cx, int cy, int c) {
        ui.circle(cx - 8, cy + 2, 7, c);
        ui.circle(cx + 2, cy - 2, 9, c);
        ui.circle(cx + 10, cy + 3, 6, c);
        ui.fill(cx - 8, cy + 3, cx + 11, cy + 9, c);
    }

    /** Moon with its phase: 0 full … 4 new. */
    static void moon(PhoneScreen.Ui ui, int cx, int cy, int r, int phase) {
        ui.circle(cx, cy, r, 0xFF2A2F45);
        double xt = r * Math.cos(phase * Math.PI / 4); // where light meets shadow
        for (int dx = -r; dx <= r; dx++) {
            int hh = (int) Math.sqrt(r * r - dx * dx);
            boolean on = phase <= 4 ? dx <= xt : dx >= -xt; // waning: lit on the left, waxing: lit on the right
            if (on) ui.fill(cx + dx, cy - hh, cx + dx + 1, cy + hh, 0xFFE8E8D0);
        }
    }
}
