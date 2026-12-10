package dev.pocketphone.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

import java.util.Locale;

/** A compass that turns with you, plus where you are: coordinates, biome, light and height. */
public final class CompassApp extends MiniApp {
    private static final String[] DIRS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    @Override
    public void draw(PhoneScreen.Ui ui) {
        ui.header("Compass");
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;
        int cx = ui.x + ui.w / 2, x0 = ui.x + 5, x1 = ui.x + ui.w - 5;
        int r = Math.min(40, (ui.w - 20) / 2), cy = ui.top + 20 + r;
        float yaw = mc.player.getYaw();
        ui.circle(cx, cy, r + 3, 0xFF3A3A3C);
        ui.circle(cx, cy, r, 0xFF1C1C1E);
        // ticks and letters: the dial turns so that the way you face is at the top
        for (int i = 0; i < 72; i++) {
            double a = Math.toRadians(i * 5 - yaw + 180);
            int len = i % 18 == 0 ? 6 : i % 9 == 0 ? 4 : 2;
            for (int k = 0; k < len; k++) {
                int px = cx + (int) Math.round(Math.sin(a) * (r - 2 - k)), py = cy - (int) Math.round(Math.cos(a) * (r - 2 - k));
                ui.fill(px, py, px + 1, py + 1, i % 18 == 0 ? 0xFFFFFFFF : 0xFF8E8E93);
            }
        }
        String[] main = {"N", "E", "S", "W"};
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(i * 90 - yaw + 180);
            int px = cx + (int) Math.round(Math.sin(a) * (r - 13)), py = cy - (int) Math.round(Math.cos(a) * (r - 13));
            ui.big(main[i], px, py - 4, i == 0 ? 0xFFFF453A : 0xFFFFFFFF, 0.9f, true);
        }
        // the needle: you always face up
        for (int k = 0; k < r - 18; k++) ui.fill(cx, cy - k, cx + 1, cy - k + 1, 0xFFFF453A);
        ui.circle(cx, cy, 3, 0xFFFFFFFF);
        float f = ((yaw % 360) + 360) % 360;
        String dir = DIRS[Math.round(f / 45f) % 8];
        int y = cy + r + 6;
        ui.big(dir + "  " + Math.round(f) + "°", cx, y, ui.text(), 1.2f, true);
        y += 16;
        BlockPos p = mc.player.getBlockPos();
        String biome = mc.world.getBiome(p).getKey().map(k -> k.getValue().getPath().replace('_', ' ')).orElse("?");
        String[][] rows = {
                {"Position", p.getX() + ", " + p.getY() + ", " + p.getZ()},
                {"Chunk", (p.getX() >> 4) + ", " + (p.getZ() >> 4) + "  (in chunk " + (p.getX() & 15) + ", " + (p.getZ() & 15) + ")"},
                {"Biome", Character.toUpperCase(biome.charAt(0)) + biome.substring(1)},
                {"Light", mc.world.getLightLevel(p) + (mc.world.getLightLevel(p) < 8 ? "  (mobs can spawn)" : "")},
                {"Dimension", ClientPhone.dimension().replace('_', ' ')},
                {"Nether", String.format(Locale.ROOT, "%d, %d", Math.floorDiv(p.getX(), 8), Math.floorDiv(p.getZ(), 8))}};
        for (String[] row : rows) {
            ui.round(x0, y, x1, y + 13, 5, ui.card());
            ui.text(row[0], x0 + 5, y + 3, ui.sub(), 0.62f);
            String v = ui.trim(row[1], (int) ((x1 - x0 - 50) / 0.62f));
            ui.text(v, x1 - 5 - (int) (ui.width(v) * 0.62f), y + 3, ui.text(), 0.62f);
            y += 15;
        }
    }
}
