package dev.pocketphone.client;

import java.util.UUID;

/**
 * Builds the 3D, animated cosmetic models. Everything is in model pixels (1/16 block):
 * head space has the neck at 0 and the top of the head at y = -8; body space has the shoulders at 0
 * and the back at z = +2; root space has the feet at y = +24 (-y is up everywhere).
 */
public final class CosmeticRender {
    private CosmeticRender() {}

    public static double time(UUID id) {
        return System.nanoTime() / 1e9 + (id == null ? 0 : (id.getLeastSignificantBits() & 0xFFFF) / 997.0);
    }

    private static int hue(double h, int alpha) {
        return (alpha << 24) | (java.awt.Color.HSBtoRGB((float) (h - Math.floor(h)), 0.8f, 1f) & 0xFFFFFF);
    }

    private static int alpha(int argb, float a) {
        return ((int) (Math.max(0, Math.min(1, a)) * 255) << 24) | (argb & 0xFFFFFF);
    }

    // ------------------------------------------------------------------ head

    public static void head(String hat, double t, Mesh solid, Mesh glow) {
        switch (hat) {
            case "crown" -> {
                int gold = 0xFFFFC83D, dark = 0xFFD89A1C;
                solid.box(-4.6f, -10f, -4.6f, 4.6f, -8f, -4.1f, gold).box(-4.6f, -10f, 4.1f, 4.6f, -8f, 4.6f, gold)
                        .box(-4.6f, -10f, -4.1f, -4.1f, -8f, 4.1f, gold).box(4.1f, -10f, -4.1f, 4.6f, -8f, 4.1f, gold);
                for (int i = -1; i <= 1; i++) {
                    float p = i * 3.4f;
                    solid.box(p - 0.6f, -12f, -4.6f, p + 0.6f, -10f, -4.1f, dark).box(p - 0.6f, -12f, 4.1f, p + 0.6f, -10f, 4.6f, dark)
                            .box(-4.6f, -12f, p - 0.6f, -4.1f, -10f, p + 0.6f, dark).box(4.1f, -12f, p - 0.6f, 4.6f, -10f, p + 0.6f, dark);
                }
                float pulse = (float) (0.65 + 0.35 * Math.sin(t * 3));
                glow.box(-0.8f, -9.6f, -4.9f, 0.8f, -8.4f, -4.5f, alpha(0xFF1744, pulse))
                        .box(-3.4f, -9.4f, -4.85f, -2.4f, -8.6f, -4.5f, alpha(0x2979FF, pulse))
                        .box(2.4f, -9.4f, -4.85f, 3.4f, -8.6f, -4.5f, alpha(0x00E676, pulse));
            }
            case "halo" -> {
                float y = (float) (-12.5 - Math.sin(t * 2) * 0.7);
                glow.push().move(0, y, 0).rotY((float) (t * 40));
                for (int i = 0; i < 20; i++) {
                    glow.push().rotY(i * 18f).box(-0.9f, -0.35f, 4.7f, 0.9f, 0.35f, 5.5f, 0xE8FFF3A6).pop();
                }
                glow.pop();
            }
            case "horns" -> {
                for (int s = -1; s <= 1; s += 2) {
                    for (int k = 0; k < 5; k++) {
                        float w = 1.9f - k * 0.32f;
                        float x = s * (3.1f + k * 0.45f), y = -8.3f - k * 1.25f, z = -1.2f + k * 0.35f;
                        int c = k < 3 ? 0xFF9E1B1B : 0xFF5A0E0E;
                        solid.box(x - w / 2, y - 1.3f, z - w / 2, x + w / 2, y, z + w / 2, c);
                    }
                }
            }
            case "tophat" -> {
                float tilt = (float) (Math.sin(t * 1.3) * 3);
                solid.push().move(0, -8, 0).rotZ(tilt)
                        .box(-5.6f, -0.7f, -5.6f, 5.6f, 0, 5.6f, 0xFF1C1C20)
                        .box(-3.6f, -7.5f, -3.6f, 3.6f, -0.7f, 3.6f, 0xFF232328)
                        .box(-3.75f, -2.2f, -3.75f, 3.75f, -0.7f, 3.75f, 0xFFB71C1C)
                        .pop();
            }
            case "catears" -> {
                double cycle = t % 4.0;
                for (int s = -1; s <= 1; s += 2) {
                    float twitch = (s > 0 ? cycle > 3.6 : cycle > 1.6 && cycle < 2.0) ? 18 : 0;
                    solid.push().move(s * 2.6f, -8, 0).rotZ(s * (10 + twitch))
                            .box(-1.6f, -1.2f, -0.6f, 1.6f, 0, 0.6f, 0xFF3A3A40)
                            .box(-1.1f, -2.4f, -0.6f, 1.1f, -1.2f, 0.6f, 0xFF3A3A40)
                            .box(-0.5f, -3.4f, -0.6f, 0.5f, -2.4f, 0.6f, 0xFF3A3A40)
                            .box(-0.9f, -2.2f, -0.75f, 0.9f, -0.3f, -0.6f, 0xFFFF9EC4)
                            .pop();
                }
            }
            case "headphones" -> {
                int band = 0xFF2B2B30;
                solid.box(-4.6f, -8.9f, -0.6f, 4.6f, -8.2f, 0.6f, band)
                        .box(-5.1f, -8.9f, -0.6f, -4.4f, -4f, 0.6f, band).box(4.4f, -8.9f, -0.6f, 5.1f, -4f, 0.6f, band)
                        .box(-5.8f, -5.2f, -1.9f, -4.1f, -1.4f, 1.9f, 0xFF18181C).box(4.1f, -5.2f, -1.9f, 5.8f, -1.4f, 1.9f, 0xFF18181C);
                int c = hue(t * 0.25, 0xFF);
                glow.box(-6.0f, -4.6f, -1.3f, -5.75f, -2.0f, 1.3f, c).box(5.75f, -4.6f, -1.3f, 6.0f, -2.0f, 1.3f, c);
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ back

    public static void back(String back, double t, Mesh solid, Mesh glow) {
        switch (back) {
            case "angel" -> {
                float flap = (float) (Math.sin(t * 2.6) * 18);
                for (int s = -1; s <= 1; s += 2) {
                    solid.push().move(s * 1.2f, 2.5f, 2.3f).rotY(s * (-28 + flap)).rotZ(s * -8f);
                    for (int i = 0; i < 6; i++) {
                        float x1 = s * i * 2.1f, x2 = s * (i * 2.1f + 2.3f);
                        int c = i < 4 ? 0xFFF8F8FF : 0xFFE3E8F4;
                        solid.box(Math.min(x1, x2), -1.5f - i * 0.6f, 0, Math.max(x1, x2), 5 + i * 1.6f, 0.9f, c);
                    }
                    solid.pop();
                }
            }
            case "demon" -> {
                float flap = (float) (Math.sin(t * 1.8) * 22);
                for (int s = -1; s <= 1; s += 2) {
                    solid.push().move(s * 1.2f, 2.5f, 2.3f).rotY(s * (-25 + flap)).rotZ(s * -14f);
                    solid.box(Math.min(0, s * 13f), -1.2f, 0, Math.max(0, s * 13f), -0.2f, 0.8f, 0xFF2A0A12);
                    for (int k = 0; k < 3; k++) {
                        float bx = s * (4 + k * 4.2f);
                        solid.box(Math.min(bx, bx + s * 0.8f), -0.5f, 0, Math.max(bx, bx + s * 0.8f), 7 + k * 2, 0.7f, 0xFF2A0A12);
                    }
                    glow.quad(0, 0, 0.35f, s * 13f, -0.7f, 0.35f, s * 12.5f, 13f, 0.35f, 0, 8f, 0.35f, 0x707A1020);
                    solid.quad(0, 0, 0.4f, s * 13f, -0.7f, 0.4f, s * 12.5f, 13f, 0.4f, 0, 8f, 0.4f, 0xCC5A0E18);
                    solid.pop();
                }
            }
            case "butterfly" -> {
                float flap = (float) (Math.abs(Math.sin(t * 5)) * 55);
                for (int s = -1; s <= 1; s += 2) {
                    glow.push().move(s * 0.8f, 4f, 2.3f).rotY(s * (-10 + flap));
                    int c1 = hue(t * 0.15 + (s > 0 ? 0 : 0.5), 0xC8), c2 = hue(t * 0.15 + 0.3, 0xC8);
                    glow.quad(0, 0, 0, s * 9f, -7f, 0, s * 12f, -2f, 0, s * 3f, 2f, 0, c1);
                    glow.quad(0, 1f, 0, s * 3f, 2f, 0, s * 8f, 8f, 0, s * 2f, 9f, 0, c2);
                    glow.pop();
                }
            }
            case "jetpack" -> {
                solid.box(-3.6f, 1f, 2f, -0.4f, 9.5f, 5.2f, 0xFF8A8F99).box(0.4f, 1f, 2f, 3.6f, 9.5f, 5.2f, 0xFF8A8F99)
                        .box(-3.4f, 0.2f, 2.2f, -0.6f, 1f, 5f, 0xFFD32F2F).box(0.6f, 0.2f, 2.2f, 3.4f, 1f, 5f, 0xFFD32F2F)
                        .box(-0.4f, 3f, 2.4f, 0.4f, 7f, 4.6f, 0xFF5A5F69)
                        .box(-3f, 9.5f, 2.6f, -1f, 10.8f, 4.6f, 0xFF3A3F49).box(1f, 9.5f, 2.6f, 3f, 10.8f, 4.6f, 0xFF3A3F49);
                for (int s = -1; s <= 1; s += 2) {
                    float len = (float) (2.5 + Math.abs(Math.sin(t * 23 + s)) * 2.5);
                    float cx = s * 2f;
                    glow.box(cx - 0.9f, 10.8f, 2.8f, cx + 0.9f, 10.8f + len, 4.4f, 0xE0FF9100)
                            .box(cx - 0.5f, 10.8f, 3.2f, cx + 0.5f, 10.8f + len * 0.6f, 4.0f, 0xF0FFEA00);
                }
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ aura (around the feet / body)

    public static void aura(String aura, double t, Mesh solid, Mesh glow) {
        switch (aura) {
            case "flame" -> {
                for (int i = 0; i < 16; i++) {
                    double a = i * Math.PI / 8 + t * 1.2;
                    float h = (float) (Math.abs(Math.sin(t * 6 + i * 1.7)) * 2.5);
                    int c = i % 2 == 0 ? 0xE0FF6D00 : 0xE0FFAB00;
                    glow.cube((float) Math.cos(a) * 12, 23.2f - h / 2, (float) Math.sin(a) * 12, 1.4f + h * 0.3f, c);
                }
            }
            case "galaxy" -> {
                int[] cols = {0xF0FFFFFF, 0xF080DEEA, 0xF0B388FF};
                for (int o = 0; o < 3; o++) {
                    glow.push().move(0, 12, 0).rotX(70 + o * 12).rotZ(o * 55 - 55).rotY((float) (t * (40 + o * 15)));
                    for (int i = 0; i < 6; i++) {
                        double a = i * Math.PI / 3;
                        glow.cube((float) Math.cos(a) * 13, 0, (float) Math.sin(a) * 13, i % 3 == 0 ? 1.3f : 0.8f, cols[(i + o) % 3]);
                    }
                    glow.pop();
                }
            }
            case "hearts" -> {
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3 + t * 0.8;
                    float y = (float) (16 + Math.sin(t * 2 + i) * 6);
                    glow.push().move((float) Math.cos(a) * 11, y, (float) Math.sin(a) * 11).rotY((float) Math.toDegrees(-a) + 90)
                            .box(-1.6f, -1.4f, -0.3f, -0.1f, 0.2f, 0.3f, 0xE0FF4F8B).box(0.1f, -1.4f, -0.3f, 1.6f, 0.2f, 0.3f, 0xE0FF4F8B)
                            .box(-1.0f, 0.2f, -0.3f, 1.0f, 1.2f, 0.3f, 0xE0FF4F8B).box(-0.4f, 1.2f, -0.3f, 0.4f, 1.9f, 0.3f, 0xE0FF4F8B)
                            .pop();
                }
            }
            case "electric" -> {
                long seed = (long) (t * 12);
                java.util.Random r = new java.util.Random(seed);
                float flick = 0.6f + r.nextFloat() * 0.4f;
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI / 12;
                    float y = 23 - r.nextFloat() * 3, x = (float) Math.cos(a) * 12.5f, z = (float) Math.sin(a) * 12.5f;
                    glow.cube(x, y, z, 0.9f, alpha(i % 3 == 0 ? 0xFFFFFF : 0x40C4FF, flick));
                }
                for (int k = 0; k < 2; k++) { // little arcs jumping up the body
                    double a = r.nextDouble() * Math.PI * 2;
                    float x = (float) Math.cos(a) * 9, z = (float) Math.sin(a) * 9, y = 22;
                    for (int j = 0; j < 6; j++) {
                        x += (r.nextFloat() - 0.5f) * 3; z += (r.nextFloat() - 0.5f) * 3; y -= 2.5f;
                        glow.cube(x, y, z, 0.7f, 0xF0B3E5FC);
                    }
                }
            }
            case "rainbow" -> {
                for (int ring = 0; ring < 2; ring++) {
                    glow.push().move(0, ring == 0 ? 23.4f : 12, 0).rotX(ring == 0 ? 0 : 20).rotY((float) (t * (ring == 0 ? 50 : -70)));
                    for (int i = 0; i < 24; i++) {
                        glow.push().rotY(i * 15f).box(-1.6f, -0.4f, 11.5f - ring * 1.5f, 1.6f, 0.4f, 12.4f - ring * 1.5f, hue(i / 24.0 + t * 0.2, 0xD8)).pop();
                    }
                    glow.pop();
                }
            }
            case "shadow" -> {
                for (int i = 0; i < 12; i++) {
                    double ph = (t * 0.5 + i / 12.0) % 1.0;
                    double a = i * 2.4 + Math.floor(t * 0.5 + i / 12.0) * 1.3;
                    float y = (float) (24 - ph * 20), rr = (float) (8 + ph * 3);
                    solid.cube((float) Math.cos(a) * rr, y, (float) Math.sin(a) * rr, 1.6f, alpha(0x1A0A2E, (float) (0.8 * (1 - ph))));
                }
                for (int i = 0; i < 20; i++) {
                    double a = i * Math.PI / 10 - t;
                    glow.cube((float) Math.cos(a) * 11, 23.6f, (float) Math.sin(a) * 11, 0.9f, 0xC06A1B9A);
                }
            }
            case "snow" -> {
                float bob = (float) (Math.sin(t * 1.5) * 0.8);
                int w = 0xF0F5F9FF, g = 0xF0DCE4EE;
                solid.push().move(0, -14 + bob, 0)
                        .box(-5, -1.5f, -3, 5, 1.5f, 3, w).box(-3, -3.2f, -2.5f, 2, -1.5f, 2.5f, w)
                        .box(-6.5f, -0.5f, -2, -5, 1.2f, 2, g).box(5, -0.8f, -2, 6.5f, 1.2f, 2, g)
                        .box(1, -2.6f, -2, 4, -1.5f, 2, g).pop();
            }
            default -> {}
        }
    }
}
