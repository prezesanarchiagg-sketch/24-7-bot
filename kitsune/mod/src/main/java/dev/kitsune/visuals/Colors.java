package dev.kitsune.visuals;

/** Colour helpers: chroma cycling and "#rrggbb" parsing. Colours are float[]{r, g, b}. */
public final class Colors {
    private Colors() {}

    /** Animated chroma colour. offset (0..1) shifts the phase so shapes can show a gradient. */
    public static float[] chroma(float offset) {
        VisualsConfig.Chroma c = VisualsConfig.get().chroma;
        double t = (System.currentTimeMillis() % 1_000_000L) / 4000.0 * Math.max(0.05, c.speed) + offset;
        float hue;
        float sat = 0.75f;
        if ("rainbow".equals(c.palette)) {
            hue = (float) (t - Math.floor(t));
        } else {
            // Sweep cyan (0.5) → blue (0.62) → violet (0.75) and back, like brushed chrome under coloured light.
            hue = 0.5f + 0.25f * (float) (0.5 + 0.5 * Math.sin(t * Math.PI * 2));
            sat = 0.65f;
        }
        return hsv(hue, sat, 1f);
    }

    public static float[] resolve(String spec, float offset) {
        if (spec == null || spec.equalsIgnoreCase("chroma")) return chroma(offset);
        return hex(spec);
    }

    public static float[] hex(String s) {
        try {
            String h = s.startsWith("#") ? s.substring(1) : s;
            int v = Integer.parseInt(h, 16);
            return new float[]{((v >> 16) & 255) / 255f, ((v >> 8) & 255) / 255f, (v & 255) / 255f};
        } catch (Exception e) {
            return new float[]{0.25f, 0.6f, 1f};
        }
    }

    public static float[] hsv(float h, float s, float v) {
        float r, g, b;
        int i = (int) Math.floor(h * 6);
        float f = h * 6 - i, p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
        switch (((i % 6) + 6) % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return new float[]{r, g, b};
    }

    /** Packs to ARGB for DrawContext. */
    public static int argb(float[] c, float alpha) {
        int a = Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        return (a << 24) | (Math.round(c[0] * 255) << 16) | (Math.round(c[1] * 255) << 8) | Math.round(c[2] * 255);
    }
}
