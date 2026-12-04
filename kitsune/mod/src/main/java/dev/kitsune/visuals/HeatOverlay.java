package dev.kitsune.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.world.World;

/** Hot edges and rising shimmer lines when you burn, stand in lava, or (optionally) are in the Nether. */
public final class HeatOverlay {
    private HeatOverlay() {}

    private static float level; // smoothed 0..1

    public static void render(DrawContext ctx, float tickDelta) {
        VisualsConfig cfg = VisualsConfig.get();
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null) return;

        float target = 0f;
        if (cfg.enabled && cfg.heat.enabled) {
            if (cfg.heat.onFire && (p.isOnFire() || p.isSubmergedIn(FluidTags.LAVA))) target = 1f;
            else if (cfg.heat.inNether && p.getWorld().getRegistryKey() == World.NETHER) target = 0.35f;
        }
        level += (target - level) * 0.08f;
        if (level < 0.01f) return;

        float k = level * Math.max(0f, Math.min(1f, cfg.heat.intensity));
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        long now = System.currentTimeMillis();
        float pulse = 0.85f + 0.15f * (float) Math.sin(now / 180.0);

        int hot = Colors.argb(new float[]{1f, 0.42f, 0.08f}, 0.55f * k * pulse);
        int clear = Colors.argb(new float[]{1f, 0.42f, 0.08f}, 0f);
        int band = Math.max(8, h / 4);
        ctx.fillGradient(0, 0, w, band, hot, clear);
        ctx.fillGradient(0, h - band, w, h, clear, hot);

        // Side glow, drawn as thin vertical slices fading inward.
        int side = Math.max(6, w / 10);
        for (int i = 0; i < side; i += 2) {
            float a = 0.4f * k * pulse * (1f - (float) i / side);
            int col = Colors.argb(new float[]{1f, 0.35f, 0.05f}, a);
            ctx.fill(i, 0, i + 2, h, col);
            ctx.fill(w - i - 2, 0, w - i, h, col);
        }

        // Heat-haze shimmer: wavy translucent lines drifting upward.
        int lines = 14;
        for (int i = 0; i < lines; i++) {
            double phase = (now / 22.0 + i * (h / (double) lines)) % (h + 20);
            int y = (int) (h - phase);
            int x0 = (int) (Math.sin(now / 300.0 + i) * 30);
            int col = Colors.argb(new float[]{1f, 0.8f, 0.55f}, 0.10f * k);
            ctx.fill(x0, y, w + x0, y + 1, col);
        }
    }
}
