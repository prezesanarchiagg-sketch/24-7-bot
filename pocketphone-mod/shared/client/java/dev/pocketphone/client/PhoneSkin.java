package dev.pocketphone.client;

import net.minecraft.client.gui.DrawContext;

/** Draws the phone's body in the chosen design (the screen is drawn on top afterwards). */
public final class PhoneSkin {
    private PhoneSkin() {}

    private static int hue(double h) {
        return 0xFF000000 | (java.awt.Color.HSBtoRGB((float) (h - Math.floor(h)), 0.9f, 1f) & 0xFFFFFF);
    }

    /**
     * @param edgeOverride colour for the outline (e.g. blue while dragging), or 0 for the design's own
     * @param alpha body opacity, 0..255
     */
    public static void draw(DrawContext ctx, int design, int PW, int PH, int edgeOverride, int alpha) {
        double t = System.currentTimeMillis() / 1000.0;
        int edge, body;
        switch (Cosmetics.PHONES.get(Math.max(0, Math.min(Cosmetics.PHONES.size() - 1, design))).id()) {
            case "arctic" -> { edge = 0xFFC8C8D0; body = 0xFFF2F2F5; }
            case "gold" -> { edge = 0xFFB8860B; body = 0xFFE6B84A; }
            case "rose" -> { edge = 0xFFD98A9F; body = 0xFFF4B6C6; }
            case "ocean" -> { edge = 0xFF0B3D6B; body = 0xFF1565C0; }
            case "neon" -> { edge = hue(t * 0.25); body = 0xFF111114; }
            case "creeper" -> { edge = 0xFF1B5E20; body = 0xFF4CAF50; }
            case "galaxy" -> { edge = 0xFF4A2A7A; body = 0xFF140A2A; }
            default -> { edge = 0xFF3A3A40; body = 0xFF0E0E10; }
        }
        if (edgeOverride != 0) edge = edgeOverride;
        body = (alpha << 24) | (body & 0xFFFFFF);
        Gfx.roundRect(ctx, -1, -1, PW + 1, PH + 1, 15, edge);
        Gfx.roundRect(ctx, 0, 0, PW, PH, 14, body);
        String id = Cosmetics.PHONES.get(Math.max(0, Math.min(Cosmetics.PHONES.size() - 1, design))).id();
        switch (id) {
            case "gold" -> runner(ctx, PW, PH, t * 0.35, 10, 0xFFFFF3C4, false);
            case "neon" -> runner(ctx, PW, PH, t * 0.5, 26, 0, true);
            case "ocean" -> runner(ctx, PW, PH, t * 0.2, 6, 0xFF64B5F6, false);
            case "creeper" -> {
                java.util.Random r = new java.util.Random(42);
                for (int i = 0; i < 70; i++) {
                    float[] p = perimeter(PW, PH, r.nextDouble());
                    ctx.fill((int) p[0] - 1, (int) p[1] - 1, (int) p[0] + 1, (int) p[1] + 1, r.nextBoolean() ? 0xFF388E3C : 0xFF2E7D32);
                }
            }
            case "galaxy" -> {
                java.util.Random r = new java.util.Random(7);
                for (int i = 0; i < 40; i++) {
                    float[] p = perimeter(PW, PH, r.nextDouble());
                    double tw = Math.sin(t * (1.5 + r.nextDouble() * 2) + i);
                    if (tw > 0.2) ctx.fill((int) p[0], (int) p[1], (int) p[0] + 1, (int) p[1] + 1, r.nextBoolean() ? 0xFFFFFFFF : 0xFFCE93D8);
                }
            }
            default -> {}
        }
    }

    /** A point on a loop around the bezel, 0..1. */
    private static float[] perimeter(int PW, int PH, double f) {
        float in = 2.5f;
        float w = PW - 2 * in, h = PH - 2 * in, total = 2 * (w + h);
        double d = (f - Math.floor(f)) * total;
        if (d < w) return new float[]{(float) (in + d), in};
        d -= w;
        if (d < h) return new float[]{PW - in, (float) (in + d)};
        d -= h;
        if (d < w) return new float[]{(float) (PW - in - d), PH - in};
        d -= w;
        return new float[]{in, (float) (PH - in - d)};
    }

    /** Lights running around the bezel. */
    private static void runner(DrawContext ctx, int PW, int PH, double pos, int count, int color, boolean rainbow) {
        for (int i = 0; i < count; i++) {
            double f = pos + i / (double) count;
            float[] p = perimeter(PW, PH, rainbow ? f : pos + i * 0.004);
            int c = rainbow ? hue(f) : color;
            int a = rainbow ? 255 : 255 - i * 255 / Math.max(1, count);
            ctx.fill((int) p[0] - 1, (int) p[1] - 1, (int) p[0] + 1, (int) p[1] + 1, (a << 24) | (c & 0xFFFFFF));
        }
    }
}
