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
                int gold = 0xFFFFC83D, dark = 0xFFD89A1C, light = 0xFFFFE082;
                solid.box(-4.6f, -10f, -4.6f, 4.6f, -8f, -4.1f, gold).box(-4.6f, -10f, 4.1f, 4.6f, -8f, 4.6f, gold)
                        .box(-4.6f, -10f, -4.1f, -4.1f, -8f, 4.1f, gold).box(4.1f, -10f, -4.1f, 4.6f, -8f, 4.1f, gold)
                        .box(-4.8f, -8.5f, -4.8f, 4.8f, -8f, 4.8f, light)          // bottom rim sticks out
                        .box(-4.75f, -10.3f, -4.75f, 4.75f, -9.9f, 4.75f, light)   // top rim
                        .box(-4.1f, -11.2f, -4.1f, 4.1f, -8.1f, 4.1f, 0xFF8E1330)  // red velvet cap inside
                        .box(-2.6f, -12f, -2.6f, 2.6f, -11.2f, 2.6f, 0xFFA3173A)
                        .box(-0.5f, -13.4f, -0.5f, 0.5f, -12f, 0.5f, dark).box(-1.2f, -12.9f, -0.35f, 1.2f, -12.5f, 0.35f, dark); // little cross
                // engraved dots around the band
                for (int i = 0; i < 4; i++) {
                    float p = -3f + i * 2f;
                    solid.box(p - 0.25f, -9.1f, -4.72f, p + 0.25f, -8.7f, -4.6f, dark).box(p - 0.25f, -9.1f, 4.6f, p + 0.25f, -8.7f, 4.72f, dark);
                }
                for (int i = -1; i <= 1; i++) {
                    float p = i * 3.4f, hgt = i == 0 ? 13.2f : 12f;
                    solid.box(p - 0.6f, -hgt, -4.6f, p + 0.6f, -10f, -4.1f, dark).box(p - 0.6f, -hgt, 4.1f, p + 0.6f, -10f, 4.6f, dark)
                            .box(-4.6f, -hgt, p - 0.6f, -4.1f, -10f, p + 0.6f, dark).box(4.1f, -hgt, p - 0.6f, 4.6f, -10f, p + 0.6f, dark);
                    glow.cube(p, -hgt - 0.4f, -4.35f, 0.8f, alpha(0xFFF59D, (float) (0.6 + 0.4 * Math.sin(t * 4 + i))));
                }
                float pulse = (float) (0.65 + 0.35 * Math.sin(t * 3));
                glow.box(-0.8f, -9.6f, -4.9f, 0.8f, -8.4f, -4.5f, alpha(0xFF1744, pulse))
                        .box(-3.4f, -9.4f, -4.85f, -2.4f, -8.6f, -4.5f, alpha(0x2979FF, pulse))
                        .box(2.4f, -9.4f, -4.85f, 3.4f, -8.6f, -4.5f, alpha(0x00E676, pulse));
                // three little gems orbiting the crown
                glow.push().move(0, (float) (-14 - Math.sin(t * 1.7) * 0.6), 0).rotY((float) (t * 70));
                int[] gems = {0xFFFF1744, 0xFF2979FF, 0xFF00E676};
                for (int i = 0; i < 3; i++) glow.push().rotY(i * 120f).push().move(0, 0, 5.8f).rotY((float) (t * 200)).cube(0, 0, 0, 0.9f, gems[i]).pop().pop();
                glow.pop();
            }
            case "halo" -> {
                float y = (float) (-12.5 - Math.sin(t * 2) * 0.7);
                glow.push().move(0, y, 0).rotY((float) (t * 40));
                for (int i = 0; i < 24; i++) glow.push().rotY(i * 15f).box(-0.8f, -0.35f, 4.7f, 0.8f, 0.35f, 5.5f, 0xE8FFF3A6).pop();
                // a fainter outer glow ring, breathing
                float br = (float) (0.25 + 0.2 * Math.sin(t * 2.4));
                for (int i = 0; i < 24; i++) glow.push().rotY(i * 15f + 7.5f).box(-0.9f, -0.15f, 5.6f, 0.9f, 0.15f, 6.4f, alpha(0xFFF9C4, br)).pop();
                glow.pop();
                // sparkles going the other way
                glow.push().move(0, y, 0).rotY((float) (-t * 90));
                for (int i = 0; i < 4; i++) glow.push().rotY(i * 90f).cube(0, (float) Math.sin(t * 5 + i) * 0.8f, 5.1f, 0.45f, 0xFFFFFFFF).pop();
                glow.pop();
            }
            case "horns" -> {
                for (int s = -1; s <= 1; s += 2) {
                    for (int k = 0; k < 6; k++) {
                        float w = 1.9f - k * 0.28f;
                        float x = s * (3.1f + k * 0.45f), y = -8.3f - k * 1.15f, z = -1.2f + k * 0.4f;
                        int c = k < 3 ? 0xFF9E1B1B : 0xFF5A0E0E;
                        solid.box(x - w / 2, y - 1.2f, z - w / 2, x + w / 2, y, z + w / 2, c);
                        if (k == 1 || k == 3) glow.box(x - w / 2 - 0.05f, y - 0.5f, z - w / 2 - 0.05f, x + w / 2 + 0.05f, y - 0.3f, z + w / 2 + 0.05f, alpha(0xFF3D00, (float) (0.4 + 0.4 * Math.sin(t * 3 + k))));
                    }
                    // glowing ember tip
                    float tip = (float) (0.7 + 0.3 * Math.sin(t * 6 + s));
                    glow.cube(s * 5.8f, -15.4f, 1.2f, 0.7f, alpha(0xFF6E40, tip));
                }
            }
            case "tophat" -> {
                float tilt = (float) (Math.sin(t * 1.3) * 3);
                float hop = (float) Math.max(0, Math.sin(t * 0.9) - 0.92) * 20;
                solid.push().move(0, -8 - hop, 0).rotZ(tilt)
                        .box(-5.6f, -0.7f, -5.6f, 5.6f, 0, 5.6f, 0xFF1C1C20)
                        .box(-3.6f, -7.5f, -3.6f, 3.6f, -0.7f, 3.6f, 0xFF232328)
                        .box(-3.75f, -2.2f, -3.75f, 3.75f, -0.7f, 3.75f, 0xFFB71C1C)
                        .pop();
                // gold buckle that glints
                glow.push().move(0, -8 - hop, 0).rotZ(tilt)
                        .box(-1f, -2f, -3.95f, 1f, -0.9f, -3.75f, alpha(0xFFD54F, (float) (0.6 + 0.4 * Math.sin(t * 5))))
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
                            .pop();
                    glow.push().move(s * 2.6f, -8, 0).rotZ(s * (10 + twitch))
                            .box(-0.9f, -2.2f, -0.75f, 0.9f, -0.3f, -0.6f, alpha(0xFF9EC4, (float) (0.75 + 0.25 * Math.sin(t * 2))))
                            .pop();
                }
            }
            case "headphones" -> {
                int band = 0xFF4A4560, metal = 0xFFB0B4C0, cup = 0xFF3A3550, pad = 0xFF5E5878;
                solid.box(-4.6f, -8.9f, -0.6f, 4.6f, -8.2f, 0.6f, band)
                        .box(-3.2f, -9.3f, -0.8f, 3.2f, -8.8f, 0.8f, pad)        // cushion on top
                        .box(-5.1f, -8.9f, -0.5f, -4.4f, -5.4f, 0.5f, metal).box(4.4f, -8.9f, -0.5f, 5.1f, -5.4f, 0.5f, metal)
                        .box(-5.0f, -5.4f, -2.1f, -4.3f, -1.2f, 2.1f, pad).box(4.3f, -5.4f, -2.1f, 5.0f, -1.2f, 2.1f, pad)   // ear cushions
                        .box(-6.1f, -5.6f, -2.0f, -5.0f, -1.0f, 2.0f, cup).box(5.0f, -5.6f, -2.0f, 6.1f, -1.0f, 2.0f, cup)
                        .box(-6.3f, -4.9f, -1.3f, -6.0f, -1.7f, 1.3f, metal).box(6.0f, -4.9f, -1.3f, 6.3f, -1.7f, 1.3f, metal);
                // glowing ring around each cup
                for (int sd = -1; sd <= 1; sd += 2) {
                    float x0 = sd > 0 ? 6.1f : -6.35f, x1 = sd > 0 ? 6.35f : -6.1f;
                    int rc = hue(t * 0.3 + (sd > 0 ? 0 : 0.5), 0xFF);
                    glow.box(x0, -5.6f, -2.0f, x1, -5.3f, 2.0f, rc).box(x0, -1.3f, -2.0f, x1, -1.0f, 2.0f, rc)
                            .box(x0, -5.3f, -2.0f, x1, -1.3f, -1.7f, rc).box(x0, -5.3f, 1.7f, x1, -1.3f, 2.0f, rc);
                }
                // equalizer bars on each cup, jumping to a beat
                for (int s = -1; s <= 1; s += 2) {
                    for (int b = 0; b < 4; b++) {
                        float hgt = (float) (0.5 + 2.4 * Math.abs(Math.sin(t * (5 + b * 1.7) + b * 2 + s)));
                        float z0 = -1.4f + b * 0.75f;
                        glow.box(s > 0 ? 6.3f : -6.5f, -1.8f - hgt * 0.9f, z0 * 0.8f, s > 0 ? 6.5f : -6.3f, -1.8f, z0 * 0.8f + 0.4f, hue(t * 0.25 + b * 0.12, 0xFF));
                    }
                }
                glow.box(-4.6f, -9.0f, -0.65f, 4.6f, -8.85f, 0.65f, hue(t * 0.25 + 0.5, 0xC0));
            }
            case "party" -> {
                solid.push().move(1.5f, -8, -0.5f).rotZ(12);
                for (int i = 0; i < 6; i++) {
                    float w = 3.4f - i * 0.55f;
                    solid.box(-w, -1.4f * (i + 1), -w, w, -1.4f * i, w, i % 2 == 0 ? 0xFFFF4081 : 0xFF40C4FF);
                }
                // spinning propeller on top
                solid.push().move(0, -9.4f, 0).rotY((float) (t * 720)).box(-3.2f, -0.3f, -0.5f, 3.2f, 0, 0.5f, 0xFFFFEB3B).box(-0.5f, -0.3f, -3.2f, 0.5f, 0, 3.2f, 0xFF76FF03).pop();
                solid.pop();
                glow.push().move(1.5f, -8, -0.5f).rotZ(12).cube(0, -9.9f, 0, 1.4f, hue(t * 0.3, 0xFF));
                for (int i = 0; i < 5; i++) glow.cube((float) Math.sin(i * 2.4) * (3.2f - i * 0.5f), -1.4f * i - 0.7f, -(3.3f - i * 0.55f), 0.5f, hue(t * 0.5 + i * 0.2, 0xFF));
                glow.pop();
            }
            case "witch" -> {
                solid.box(-6.5f, -8.6f, -6.5f, 6.5f, -8f, 6.5f, 0xFF2A1240)
                        .box(-4f, -11f, -4f, 4f, -8.6f, 4f, 0xFF3A1A58)
                        .box(-4.1f, -9.6f, -4.1f, 4.1f, -8.6f, 4.1f, 0xFF7CB342);
                float sway = (float) Math.sin(t * 1.4) * 8;
                solid.push().move(0, -11, 0).rotX(-12 + sway)
                        .box(-2.8f, -2.5f, -2.8f, 2.8f, 0, 2.8f, 0xFF3A1A58)
                        .push().move(0, -2.5f, 0).rotX(-18 + sway).box(-1.6f, -2.5f, -1.6f, 1.6f, 0, 1.6f, 0xFF3A1A58)
                        .push().move(0, -2.5f, 0).rotX(-25 + sway).box(-0.7f, -2f, -0.7f, 0.7f, 0, 0.7f, 0xFF3A1A58).pop().pop().pop();
                glow.cube(2.8f, -9.1f, -4.2f, 0.8f, 0xFFFFD54F);
                // wisps circling the brim
                glow.push().move(0, -8.6f, 0).rotY((float) (t * 60));
                for (int i = 0; i < 3; i++) glow.push().rotY(i * 120f).cube(0, (float) Math.sin(t * 3 + i * 2) * 0.8f, 7.4f, 0.7f, alpha(i == 1 ? 0x76FF03 : 0xD500F9, 0.85f)).pop();
                glow.pop();
            }
            case "viking" -> {
                int steel = 0xFF9E9E9E, dark = 0xFF6D6D6D;
                solid.box(-4.5f, -9.6f, -4.5f, 4.5f, -6.5f, 4.5f, steel).box(-3.5f, -10.4f, -3.5f, 3.5f, -9.6f, 3.5f, steel)
                        .box(-4.6f, -7.2f, -4.6f, 4.6f, -6.4f, 4.6f, dark).box(-0.5f, -6.5f, -4.7f, 0.5f, -3.6f, -4.4f, dark);
                for (int sd = -1; sd <= 1; sd += 2) {
                    for (int k = 0; k < 4; k++) {
                        float w = 1.5f - k * 0.25f;
                        float x = sd * (5f + k * 1.1f), y = -8.4f - k * k * 0.55f;
                        solid.box(x - w / 2, y - w / 2, -w / 2, x + w / 2, y + w / 2, w / 2, 0xFFF5F0E1);
                    }
                }
                // runes on the band light up one after another
                for (int i = 0; i < 6; i++) {
                    float on = (float) Math.max(0, Math.sin(t * 2 - i * 0.8));
                    float x = -3.6f + i * 1.45f;
                    glow.box(x, -7.0f, -4.75f, x + 0.6f, -6.6f, -4.62f, alpha(0x40C4FF, 0.25f + 0.75f * on));
                }
            }
            case "flowers" -> {
                int[] cols = {0xFFFF5C8A, 0xFFFFEB3B, 0xFFFFFFFF, 0xFFBA68C8, 0xFF4FC3F7};
                for (int i = 0; i < 14; i++) {
                    double a = i * Math.PI * 2 / 14;
                    float x = (float) Math.sin(a) * 4.6f, z = (float) Math.cos(a) * 4.6f;
                    float sway = (float) Math.sin(t * 2 + i) * 0.35f;
                    solid.cube(x, -8.4f, z, 1.0f, 0xFF4CAF50);
                    if (i % 2 == 0) {
                        solid.cube(x + sway, -9.3f, z, 1.6f, cols[(i / 2) % cols.length]);
                        glow.cube(x + sway, -9.55f, z, 0.7f, 0xFFFFC107);
                    }
                }
                // a bee buzzing around
                glow.push().move(0, (float) (-11 + Math.sin(t * 4) * 0.8), 0).rotY((float) (t * 110))
                        .box(5.4f, -0.5f, -0.6f, 6.4f, 0.5f, 0.6f, 0xFFFFD600).box(5.6f, -0.5f, -0.6f, 5.9f, 0.5f, 0.6f, 0xFF212121)
                        .box(5.6f, -1.1f, -0.2f, 6.2f, -0.5f, 0.2f, 0xC0FFFFFF).pop();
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
                    glow.push().move(s * 1.2f, 2.5f, 2.3f).rotY(s * (-28 + flap)).rotZ(s * -8f);
                    for (int i = 0; i < 6; i++) {
                        float x1 = s * i * 2.1f, x2 = s * (i * 2.1f + 2.3f);
                        int c = i < 4 ? 0xFFF8F8FF : 0xFFE3E8F4;
                        // each feather row moves a little after the one before it
                        float lag = (float) Math.sin(t * 2.6 - i * 0.5) * 0.6f;
                        solid.box(Math.min(x1, x2), -1.5f - i * 0.6f, lag * 0.3f, Math.max(x1, x2), 5 + i * 1.6f, 0.9f + lag * 0.3f, c);
                        glow.box(Math.min(x1, x2), 5 + i * 1.6f - 0.4f, 0.95f, Math.max(x1, x2), 5 + i * 1.6f, 1.05f, alpha(0xFFF59D, 0.55f + 0.3f * (float) Math.sin(t * 3 + i)));
                    }
                    solid.pop();
                    glow.pop();
                }
            }
            case "demon" -> {
                float flap = (float) (Math.sin(t * 1.8) * 22);
                for (int s = -1; s <= 1; s += 2) {
                    solid.push().move(s * 1.2f, 2.5f, 2.3f).rotY(s * (-25 + flap)).rotZ(s * -14f);
                    glow.push().move(s * 1.2f, 2.5f, 2.3f).rotY(s * (-25 + flap)).rotZ(s * -14f);
                    solid.box(Math.min(0, s * 13f), -1.2f, 0, Math.max(0, s * 13f), -0.2f, 0.8f, 0xFF2A0A12);
                    for (int k = 0; k < 3; k++) {
                        float bx = s * (4 + k * 4.2f);
                        solid.box(Math.min(bx, bx + s * 0.8f), -0.5f, 0, Math.max(bx, bx + s * 0.8f), 7 + k * 2, 0.7f, 0xFF2A0A12);
                        // glowing veins pulse like a heartbeat
                        float beat = (float) Math.pow(Math.max(0, Math.sin(t * 3 - k * 0.4)), 6);
                        glow.box(Math.min(bx, bx + s * 0.3f), 0, 0.75f, Math.max(bx, bx + s * 0.3f), 6 + k * 2, 0.85f, alpha(0xFF1744, 0.35f + 0.65f * beat));
                    }
                    glow.cube(s * 13f, -1.6f, 0.4f, 0.8f, alpha(0xFF6E40, (float) (0.6 + 0.4 * Math.sin(t * 5))));
                    glow.quad(0, 0, 0.35f, s * 13f, -0.7f, 0.35f, s * 12.5f, 13f, 0.35f, 0, 8f, 0.35f, 0x10300008, alpha(0xFF1744, 0.25f + 0.2f * (float) Math.sin(t * 3)));
                    solid.quad(0, 0, 0.4f, s * 13f, -0.7f, 0.4f, s * 12.5f, 13f, 0.4f, 0, 8f, 0.4f, 0xEE1A0208, 0xD08E1A2A);
                    solid.pop();
                    glow.pop();
                }
            }
            case "butterfly" -> {
                float flap = (float) (Math.abs(Math.sin(t * 5)) * 55);
                for (int s = -1; s <= 1; s += 2) {
                    glow.push().move(s * 0.8f, 4f, 2.3f).rotY(s * (-10 + flap));
                    int c1 = hue(t * 0.15 + (s > 0 ? 0 : 0.5), 0xC8), c2 = hue(t * 0.15 + 0.3, 0xC8);
                    glow.quad(0, 0, 0, s * 9f, -7f, 0, s * 12f, -2f, 0, s * 3f, 2f, 0, Mesh.tone(c1, 0.55f), hue(t * 0.15 + (s > 0 ? 0.12 : 0.62), 0xD8));
                    glow.quad(0, 1f, 0, s * 3f, 2f, 0, s * 8f, 8f, 0, s * 2f, 9f, 0, Mesh.tone(c2, 0.55f), hue(t * 0.15 + 0.45, 0xD8));
                    // bright eye spots on the wings
                    glow.cube(s * 7f, -3f, -0.1f, 1.3f, 0xF0FFFFFF).cube(s * 7f, -3f, -0.2f, 0.7f, 0xFF212121).cube(s * 4.5f, 5f, -0.1f, 0.9f, 0xF0FFFFFF);
                    glow.pop();
                }
            }
            case "jetpack" -> {
                solid.box(-3.6f, 1f, 2f, -0.4f, 9.5f, 5.2f, 0xFF8A8F99).box(0.4f, 1f, 2f, 3.6f, 9.5f, 5.2f, 0xFF8A8F99)
                        .box(-3.4f, 0.2f, 2.2f, -0.6f, 1f, 5f, 0xFFD32F2F).box(0.6f, 0.2f, 2.2f, 3.4f, 1f, 5f, 0xFFD32F2F)
                        .box(-0.4f, 3f, 2.4f, 0.4f, 7f, 4.6f, 0xFF5A5F69)
                        .box(-3f, 9.5f, 2.6f, -1f, 10.8f, 4.6f, 0xFF3A3F49).box(1f, 9.5f, 2.6f, 3f, 10.8f, 4.6f, 0xFF3A3F49);
                // blinking status lights and a fuel gauge
                boolean blink = (t * 2) % 1 < 0.5;
                glow.cube(-2f, 2.5f, 5.3f, 0.6f, blink ? 0xFF00E676 : 0x6000E676).cube(2f, 2.5f, 5.3f, 0.6f, blink ? 0x60FF1744 : 0xFFFF1744);
                float fuel = (float) (0.5 + 0.5 * Math.sin(t * 0.4));
                glow.box(-0.3f, 7f - 3.5f * fuel, 4.65f, 0.3f, 7f, 4.8f, 0xFF40C4FF);
                for (int s = -1; s <= 1; s += 2) {
                    float len = (float) (2.5 + Math.abs(Math.sin(t * 23 + s)) * 2.5);
                    float cx = s * 2f;
                    glow.box(cx - 0.9f, 10.8f, 2.8f, cx + 0.9f, 10.8f + len, 4.4f, 0xE0FF9100)
                            .box(cx - 0.5f, 10.8f, 3.2f, cx + 0.5f, 10.8f + len * 0.6f, 4.0f, 0xF0FFEA00)
                            .box(cx - 0.25f, 10.8f, 3.45f, cx + 0.25f, 10.8f + len * 0.3f, 3.75f, 0xFFFFFFFF);
                }
            }
            case "dragon" -> {
                float flap = (float) (Math.sin(t * 1.5) * 20);
                for (int sd = -1; sd <= 1; sd += 2) {
                    solid.push().move(sd * 1.2f, 2f, 2.3f).rotY(sd * (-30 + flap)).rotZ(sd * -18f);
                    glow.push().move(sd * 1.2f, 2f, 2.3f).rotY(sd * (-30 + flap)).rotZ(sd * -18f);
                    solid.box(Math.min(0, sd * 16f), -1.4f, 0, Math.max(0, sd * 16f), -0.2f, 1f, 0xFF1B5E20);
                    for (int k = 0; k < 4; k++) {
                        float bx = sd * (3 + k * 4.2f);
                        solid.box(Math.min(bx, bx + sd * 0.9f), -0.5f, 0, Math.max(bx, bx + sd * 0.9f), 8 + k * 2.5f, 0.8f, 0xFF1B5E20);
                        solid.box(Math.min(bx, bx + sd * 0.6f), -2.6f, 0.1f, Math.max(bx, bx + sd * 0.6f), -1.4f, 0.7f, 0xFFE0E0C0);
                        glow.box(Math.min(bx, bx + sd * 0.4f), 1f, 0.82f, Math.max(bx, bx + sd * 0.4f), 6 + k * 2f, 0.9f, alpha(0x76FF03, (float) (0.3 + 0.3 * Math.sin(t * 2 + k))));
                    }
                    solid.quad(0, 0, 0.45f, sd * 16f, -0.7f, 0.45f, sd * 15f, 16f, 0.45f, 0, 10f, 0.45f, 0xF0103A14, 0xD07CB342);
                    solid.pop();
                    glow.pop();
                }
            }
            case "fairy" -> {
                float flap = (float) (Math.abs(Math.sin(t * 7)) * 40);
                for (int sd = -1; sd <= 1; sd += 2) {
                    glow.push().move(sd * 0.8f, 3f, 2.3f).rotY(sd * (-15 + flap));
                    glow.quad(0, 0, 0, sd * 7f, -9f, 0, sd * 10f, -6f, 0, sd * 3f, 1f, 0, 0xA026C6DA, 0x30FFFFFF);
                    glow.quad(0, 1f, 0, sd * 3f, 2f, 0, sd * 6f, 9f, 0, sd * 1f, 8f, 0, 0xA0EC407A, 0x30FFFFFF);
                    float tw = (float) (0.5 + 0.5 * Math.sin(t * 9 + sd));
                    glow.cube(sd * 6f, -6f, 0.2f, 0.6f, alpha(0xFFFFFF, tw));
                    glow.cube(sd * 3.5f, 5f, 0.2f, 0.5f, alpha(0xFFF59D, 1 - tw));
                    glow.pop();
                }
                // pixie dust circling behind you
                glow.push().move(0, 4f, 6f).rotZ((float) (t * 120));
                for (int i = 0; i < 5; i++) glow.push().rotZ(i * 72f).cube(0, 4f, 0, 0.4f, hue(t * 0.4 + i * 0.2, 0xFF)).pop();
                glow.pop();
            }
            case "phoenix" -> {
                float flap = (float) (Math.sin(t * 2.2) * 20);
                for (int sd = -1; sd <= 1; sd += 2) {
                    glow.push().move(sd * 1.2f, 2.5f, 2.3f).rotY(sd * (-25 + flap)).rotZ(sd * -10f);
                    for (int i = 0; i < 7; i++) {
                        float x1 = sd * i * 2f, x2 = sd * (i * 2f + 2.2f);
                        float flick = (float) Math.abs(Math.sin(t * 8 + i)) * 2f;
                        int c = i < 3 ? 0xE0FFD600 : i < 5 ? 0xE0FF9100 : 0xE0FF3D00;
                        glow.box(Math.min(x1, x2), -1.5f - i * 0.5f, 0, Math.max(x1, x2), 4 + i * 1.8f + flick, 0.8f, c);
                        glow.box(Math.min(x1, x2) + 0.4f, 4 + i * 1.8f + flick, 0.2f, Math.max(x1, x2) - 0.4f, 5.5f + i * 1.8f + flick * 1.6f, 0.6f, 0x90FFEB3B);
                    }
                    glow.pop();
                }
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ cape (body space, hangs from the shoulders)

    /** swing: 0 standing still … 1 running. */
    public static void cape(String cape, double t, float swing, Mesh solid, Mesh glow) {
        float angle = 6 + swing * 55 + (float) Math.sin(t * 2) * 3;
        solid.push().move(0, 0.2f, 2.6f).rotX(angle);
        glow.push().move(0, 0.2f, 2.6f).rotX(angle);
        int cols = 10, rows = 16;
        float pw = 1f;
        for (int r = 0; r < rows; r++) {
            float ripple = (float) Math.sin(t * 4 - r * 0.5) * swing * 0.3f;
            for (int c = 0; c < cols; c++) {
                int col = capeColor(cape, c, r, t);
                boolean glowing = (col >>> 24) == 0xFE;
                float x = -5 + c * pw;
                // soft cloth folds and a darker hem give the cape depth
                float fold = 0.86f + 0.16f * (float) Math.sin(c * 1.3 + r * 0.15 + t * 1.5) - r * 0.008f;
                if (!glowing) col = Mesh.tone(col, fold);
                float bulge = (float) Math.sin(c * 1.3 + r * 0.15 + t * 1.5) * 0.25f;
                (glowing ? glow : solid).box(x, r, ripple + bulge, x + pw, r + 1, ripple + bulge + 0.8f, col | 0xFF000000);
            }
        }
        solid.pop();
        glow.pop();
    }

    /** Colour of one cape pixel (alpha 0xFE = glowing). */
    private static int capeColor(String cape, int x, int y, double t) {
        boolean edge = x == 0 || x == 9 || y == 15;
        return switch (cape) {
            case "red" -> edge ? 0xFF8E0000 : 0xFFD32F2F;
            case "creeper" -> {
                boolean face = (y >= 3 && y <= 4 && (x == 2 || x == 3 || x == 6 || x == 7)) || (y >= 5 && y <= 6 && x >= 4 && x <= 5)
                        || (y >= 7 && y <= 8 && x >= 3 && x <= 6 && !(y == 8 && x >= 4 && x <= 5));
                yield face ? 0xFF0B1F0B : ((x * 7 + y * 13) % 5 == 0 ? 0xFF66BB6A : 0xFF4CAF50);
            }
            case "flame" -> {
                double f = y / 15.0 + Math.sin(t * 6 + x * 1.3 + y) * 0.12;
                yield 0xFE000000 | (f > 0.7 ? 0xFFD600 : f > 0.4 ? 0xFF9100 : 0xDD2C00);
            }
            case "rainbow" -> 0xFE000000 | (java.awt.Color.HSBtoRGB((float) ((y / 16.0 - t * 0.3) % 1 + 1) % 1, 0.75f, 1f) & 0xFFFFFF);
            case "ender" -> {
                boolean spark = ((x * 31 + y * 17 + (int) (t * 3)) % 23) == 0;
                yield spark ? 0xFEE1BEE7 : (edge ? 0xFF311B92 : 0xFF4A148C);
            }
            case "galaxy" -> {
                boolean star = ((x * 13 + y * 29) % 11) == 0 && Math.sin(t * 3 + x * y) > 0;
                yield star ? 0xFEFFFFFF : 0xFF000000 | (java.awt.Color.HSBtoRGB(0.7f + y * 0.01f, 0.8f, 0.25f + x * 0.02f) & 0xFFFFFF);
            }
            case "royal" -> edge ? 0xFEFFC83D : (x == 4 || x == 5) && y % 4 == 1 ? 0xFFFFFFFF : 0xFF6A1B9A;
            default -> 0xFF888888;
        };
    }

    // ------------------------------------------------------------------ pet (root space, floats by your shoulder)

    public static void pet(String pet, double t, Mesh solid, Mesh glow) {
        float bob = (float) Math.sin(t * 2.5) * 1.2f;
        solid.push().move(-11, -2 + bob, 3).rotY((float) Math.sin(t * 0.7) * 25).scale(0.8f);
        glow.push().move(-11, -2 + bob, 3).rotY((float) Math.sin(t * 0.7) * 25).scale(0.8f);
        switch (pet) {
            case "fox" -> {
                solid.box(-2.5f, -2, -3, 2.5f, 2, 3, 0xFFFF8A3D).box(-2f, 0.5f, -3.1f, 2f, 2f, 2f, 0xFFFFF3E0)
                        .box(-2, -6, -6, 2, -2, -2, 0xFFFF8A3D).box(-1, -4, -7.5f, 1, -2.5f, -6, 0xFFFFF3E0)
                        .box(-2, -7.5f, -4, -0.8f, -6, -3, 0xFFFF8A3D).box(0.8f, -7.5f, -4, 2, -6, -3, 0xFFFF8A3D)
                        .push().move(0, -1, 3).rotX(-35 + (float) Math.sin(t * 4) * 15).box(-1.2f, -1.2f, 0, 1.2f, 1.2f, 5, 0xFFFF8A3D).box(-1, -1, 5, 1, 1, 6.5f, 0xFFFFFFFF).pop()
                        .box(-0.4f, -3.4f, -7.6f, 0.4f, -2.8f, -7.4f, 0xFF000000);
                solid.box(-1.5f, -5f, -6.05f, -0.7f, -4.2f, -5.9f, 0xFF000000).box(0.7f, -5f, -6.05f, 1.5f, -4.2f, -5.9f, 0xFF000000);
                glow.box(-1.3f, -4.95f, -6.1f, -1.0f, -4.65f, -6.05f, 0xFFFFFFFF).box(0.9f, -4.95f, -6.1f, 1.2f, -4.65f, -6.05f, 0xFFFFFFFF);
                solid.box(-2.6f, -2.2f, -3.05f, 2.6f, -1.2f, 3.05f, 0xFFE0702A); // darker back stripe
            }
            case "slime" -> {
                float sq = (float) Math.abs(Math.sin(t * 3)) * 0.8f;
                solid.box(-3.5f - sq / 2, -7 + sq, -3.5f, 3.5f + sq / 2, 0, 3.5f, 0xB07CCB5B);
                solid.box(-1.8f, -5f + sq, -2, 1.8f, -1.5f, 1.8f, 0xFF5EA843)
                        .box(-2.2f, -5 + sq, -3.6f, -0.9f, -3.8f + sq, -3.5f, 0xFF1B3A12).box(0.9f, -5 + sq, -3.6f, 2.2f, -3.8f + sq, -3.5f, 0xFF1B3A12);
            }
            case "bee" -> {
                solid.box(-2, -2, -3, 2, 2, 3, 0xFFFFC107).box(-2.05f, -2.05f, -1, 2.05f, 2.05f, 0, 0xFF3E2723).box(-2.05f, -2.05f, 1.2f, 2.05f, 2.05f, 2.2f, 0xFF3E2723)
                        .box(-1.4f, -1, -3.1f, -0.6f, 0, -3f, 0xFF000000).box(0.6f, -1, -3.1f, 1.4f, 0, -3f, 0xFF000000).box(-0.3f, -0.3f, 3, 0.3f, 0.3f, 4, 0xFF3E2723);
                glow.box(-1.25f, -0.95f, -3.15f, -1.0f, -0.7f, -3.1f, 0xFFFFFFFF).box(0.75f, -0.95f, -3.15f, 1.0f, -0.7f, -3.1f, 0xFFFFFFFF);
                solid.box(-0.4f, -2.8f, -2.4f, -0.2f, -2f, -2.2f, 0xFF3E2723).box(0.2f, -2.8f, -2.4f, 0.4f, -2f, -2.2f, 0xFF3E2723); // antennae
                float w = (float) Math.sin(t * 40) * 30;
                for (int sd = -1; sd <= 1; sd += 2) glow.push().move(sd * 1f, -2, 0).rotZ(sd * (20 + w)).quad(0, 0, -1, sd * 4f, -1, -1, sd * 4f, -1, 1.5f, 0, 0, 1.5f, 0x90E3F2FD).pop();
            }
            case "ghost" -> {
                int c = alpha(0xECEFF1, (float) (0.6 + 0.2 * Math.sin(t * 2)));
                glow.box(-3, -7, -3, 3, 0, 3, c);
                for (int i = -1; i <= 1; i++) glow.box(i * 2 - 0.9f, 0, -3, i * 2 + 0.9f, 1.5f + (float) Math.abs(Math.sin(t * 3 + i)), 3, c);
                solid.box(-2f, -5f, -3.1f, -0.8f, -3.5f, -3f, 0xFF000000).box(0.8f, -5f, -3.1f, 2f, -3.5f, -3f, 0xFF000000).box(-0.6f, -2.6f, -3.1f, 0.6f, -1.6f, -3f, 0xFF000000);
            }
            case "robot" -> {
                solid.box(-3, -5, -3, 3, 0, 3, 0xFF90A4AE).box(-3.2f, -5.5f, -3.2f, 3.2f, -5, 3.2f, 0xFF607D8B)
                        .box(-0.3f, -8, -0.3f, 0.3f, -5.5f, 0.3f, 0xFF455A64)
                        .push().move(0, -8, 0).rotY((float) (t * 360)).box(-3, -0.3f, -0.4f, 3, 0, 0.4f, 0xFF455A64).pop();
                boolean blink = (t % 3) < 0.15;
                glow.box(-2.2f, -3.8f, -3.1f, -0.6f, blink ? -3.4f : -2.4f, -3f, 0xFF00E5FF).box(0.6f, -3.8f, -3.1f, 2.2f, blink ? -3.4f : -2.4f, -3f, 0xFF00E5FF);
                glow.cube(0, -8.4f, 0, 0.7f, (t % 1) < 0.5 ? 0xFFFF1744 : 0xFF00E676);
            }
            case "dragon" -> {
                int pur = 0xFF7E57C2, light = 0xFFB39DDB;
                solid.box(-2.5f, -3, -3, 2.5f, 1, 3, pur).box(-2, -6, -6, 2, -2.5f, -2.5f, pur).box(-1.2f, -4.5f, -8, 1.2f, -2.8f, -6, pur)
                        .box(-1.8f, -7.5f, -4, -1f, -6, -3.4f, light).box(1f, -7.5f, -4, 1.8f, -6, -3.4f, light)
                        .box(-1.6f, 0, -2.5f, 1.6f, 1.2f, 2, light)
                        .push().move(0, -1, 3).rotX(-15 + (float) Math.sin(t * 3) * 10).box(-1, -1, 0, 1, 1, 5, pur).pop();
                float flap = (float) Math.sin(t * 6) * 35;
                for (int sd = -1; sd <= 1; sd += 2) solid.push().move(sd * 2.5f, -2.5f, 0).rotZ(sd * (-20 + flap)).quad(0, 0, -2, sd * 6f, -2, -1, sd * 6f, -2, 2, 0, 0, 2, 0xE09575CD).pop();
                glow.box(-1.5f, -5.2f, -6.05f, -0.6f, -4.3f, -5.95f, 0xFFFFD600).box(0.6f, -5.2f, -6.05f, 1.5f, -4.3f, -5.95f, 0xFFFFD600);
                if ((t % 4) < 0.6) glow.cube(0, -3.6f, -9.5f - (float) (t % 4) * 4, 1.2f, 0xE0FF6D00);
            }
            default -> {}
        }
        solid.pop();
        glow.pop();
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
