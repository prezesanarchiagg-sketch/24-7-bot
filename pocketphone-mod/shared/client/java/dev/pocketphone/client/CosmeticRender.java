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
            case "bunny" -> {
                for (int sd = -1; sd <= 1; sd += 2) {
                    float sway = (float) Math.sin(t * 2.2 + sd) * 6;
                    float flop = sd > 0 ? 35 + (float) Math.sin(t * 1.3) * 8 : 0;
                    solid.push().move(sd * 2.2f, -8, 0).rotZ(sd * (8 + sway)).box(-1f, -4.5f, -0.6f, 1f, 0, 0.6f, 0xFFF5F5F5)
                            .push().move(0, -4.5f, 0).rotX(-flop).box(-0.9f, -3.5f, -0.55f, 0.9f, 0, 0.55f, 0xFFF5F5F5).pop().pop();
                    glow.push().move(sd * 2.2f, -8, 0).rotZ(sd * (8 + sway)).box(-0.55f, -4.2f, -0.68f, 0.55f, -0.4f, -0.6f, 0xFFFFA4C4)
                            .push().move(0, -4.5f, 0).rotX(-flop).box(-0.5f, -3.1f, -0.62f, 0.5f, 0, -0.55f, 0xFFFFA4C4).pop().pop();
                }
            }
            case "astronaut" -> {
                // a glass bubble, a white collar and an antenna that blinks
                glow.box(-5.2f, -9.6f, -5.2f, 5.2f, 0.4f, 5.2f, 0x3080D8FF);
                glow.box(-4.6f, -8.8f, -5.3f, -1.5f, -7.9f, -5.25f, 0x90FFFFFF).box(-4.8f, -7.6f, -5.3f, -4.0f, -5.6f, -5.25f, 0x70FFFFFF);
                solid.box(-5.4f, -0.4f, -5.4f, 5.4f, 1.2f, -4.6f, 0xFFECEFF1).box(-5.4f, -0.4f, 4.6f, 5.4f, 1.2f, 5.4f, 0xFFECEFF1)
                        .box(-5.4f, -0.4f, -4.6f, -4.6f, 1.2f, 4.6f, 0xFFECEFF1).box(4.6f, -0.4f, -4.6f, 5.4f, 1.2f, 4.6f, 0xFFECEFF1)
                        .box(-5.5f, 0.2f, -5.5f, 5.5f, 0.6f, 5.5f, 0xFF90A4AE)
                        .box(3.6f, -12.5f, -0.3f, 4.2f, -9.6f, 0.3f, 0xFFB0BEC5);
                glow.cube(3.9f, -12.9f, 0, 0.9f, (t % 1) < 0.5 ? 0xFFFF1744 : 0x60FF1744);
            }
            case "chef" -> {
                float puff = (float) Math.sin(t * 2) * 0.3f;
                solid.box(-4.5f, -10.2f, -4.5f, 4.5f, -8f, 4.5f, 0xFFFAFAFA)
                        .box(-5.4f, -13.6f - puff, -5.4f, 5.4f, -10.2f, 5.4f, 0xFFFFFFFF)
                        .box(-4.2f, -14.6f - puff, -4.2f, 4.2f, -13.4f - puff, 4.2f, 0xFFFFFFFF)
                        .box(-4.55f, -9.2f, -4.55f, 4.55f, -8.9f, 4.55f, 0xFFE0E0E0);
                for (int i = -1; i <= 1; i++) solid.box(i * 3.2f - 0.3f, -13.5f, -5.45f, i * 3.2f + 0.3f, -10.4f, -5.4f, 0xFFE8E8E8);
            }
            case "pirate" -> {
                int black = 0xFF1E1E22, gold = 0xFFFFC83D;
                solid.box(-6.2f, -8.9f, -5.2f, 6.2f, -8f, 5.2f, black)
                        .box(-4.3f, -11.6f, -4.3f, 4.3f, -8.9f, 4.3f, black)
                        .box(-6.2f, -11f, -5.2f, -5.4f, -8.9f, 5.2f, black).box(5.4f, -11f, -5.2f, 6.2f, -8.9f, 5.2f, black)
                        .box(-6.2f, -10.4f, 4.4f, 6.2f, -8.9f, 5.2f, black)
                        .box(-6.25f, -8.4f, -5.25f, 6.25f, -8.1f, 5.25f, gold);
                // skull and bones on the front
                solid.box(-1.1f, -11f, -4.4f, 1.1f, -9.4f, -4.3f, 0xFFF5F5F5).box(-0.7f, -10.4f, -4.45f, -0.25f, -10f, -4.4f, black)
                        .box(0.25f, -10.4f, -4.45f, 0.7f, -10f, -4.4f, black)
                        .push().move(0, -9.4f, -4.35f).rotZ(35).box(-2f, -0.2f, -0.05f, 2f, 0.2f, 0.05f, 0xFFF5F5F5).rotZ(-70).box(-2f, -0.2f, -0.05f, 2f, 0.2f, 0.05f, 0xFFF5F5F5).pop();
            }
            case "wizard" -> {
                int blue = 0xFF283593;
                solid.box(-6.6f, -8.6f, -6.6f, 6.6f, -8f, 6.6f, blue);
                float sway = (float) Math.sin(t * 1.2) * 6;
                solid.push().move(0, -8.6f, 0).rotZ(sway * 0.3f);
                glow.push().move(0, -8.6f, 0).rotZ(sway * 0.3f);
                for (int i = 0; i < 7; i++) {
                    float w = 4.2f - i * 0.58f, y = -i * 1.4f;
                    solid.box(-w, y - 1.4f, -w, w, y, w, i % 3 == 1 ? 0xFF303F9F : blue);
                    // little stars twinkle on the cone
                    float tw = (float) (0.4 + 0.6 * Math.max(0, Math.sin(t * 3 + i * 1.7)));
                    glow.cube((i % 2 == 0 ? 1 : -1) * w * 0.6f, y - 0.7f, -w - 0.05f, 0.55f, alpha(0xFFEB3B, tw));
                }
                glow.push().move(0, -10.5f, 0).rotZ((float) (t * 90)).cube(0, 0, 0, 1.1f, 0xFFFFEB3B).pop();
                solid.pop();
                glow.pop();
            }
            case "santa" -> {
                solid.box(-4.8f, -9.6f, -4.8f, 4.8f, -8f, 4.8f, 0xFFFAFAFA);
                float droop = (float) Math.sin(t * 1.5) * 5;
                solid.push().move(0, -9.6f, 0).rotZ(-10 - droop);
                for (int i = 0; i < 6; i++) {
                    float w = 4.2f - i * 0.65f;
                    solid.push().rotZ(-i * 6f).box(-w, -1.3f * (i + 1), -w, w, -1.3f * i, w, 0xFFD32F2F).pop();
                }
                solid.push().rotZ(-36).cube(0, -8.3f, 0, 1.8f, 0xFFFFFFFF).pop();
                solid.pop();
            }
            case "cowboy" -> {
                int brown = 0xFF8D5A2B, dark = 0xFF5D3A1A;
                solid.box(-7f, -8.7f, -6f, 7f, -8f, 6f, brown)
                        .box(-7.6f, -10.2f, -5.4f, -6.9f, -8.4f, 5.4f, brown).box(6.9f, -10.2f, -5.4f, 7.6f, -8.4f, 5.4f, brown)
                        .box(-4f, -11.8f, -3.7f, 4f, -8.7f, 3.7f, brown)
                        .box(-1.2f, -12f, -3.2f, 1.2f, -11.6f, 3.2f, dark)          // the dent on top
                        .box(-4.05f, -9.8f, -3.75f, 4.05f, -8.8f, 3.75f, dark);    // band
                glow.box(-0.8f, -9.7f, -3.85f, 0.8f, -8.9f, -3.75f, alpha(0xFFD54F, (float) (0.7 + 0.3 * Math.sin(t * 4))));
            }
            case "frog" -> {
                solid.box(-4.7f, -10.4f, -4.7f, 4.7f, -8f, 4.7f, 0xFF66BB6A).box(-3.8f, -11.2f, -3.8f, 3.8f, -10.3f, 3.8f, 0xFF66BB6A);
                boolean blink = (t % 3.5) < 0.15;
                for (int sd = -1; sd <= 1; sd += 2) {
                    solid.box(sd * 2.4f - 1.5f, -13.2f, -3.6f, sd * 2.4f + 1.5f, -10.8f, -0.8f, 0xFF66BB6A);
                    if (blink) solid.box(sd * 2.4f - 1.2f, -12.4f, -3.7f, sd * 2.4f + 1.2f, -11.8f, -3.6f, 0xFF2E7D32);
                    else {
                        solid.box(sd * 2.4f - 1.2f, -12.9f, -3.7f, sd * 2.4f + 1.2f, -11.1f, -3.6f, 0xFFFFFFFF)
                                .box(sd * 2.4f - 0.5f, -12.4f, -3.75f, sd * 2.4f + 0.5f, -11.4f, -3.7f, 0xFF111111);
                        glow.box(sd * 2.4f - 0.4f, -12.35f, -3.8f, sd * 2.4f - 0.1f, -12.05f, -3.75f, 0xFFFFFFFF);
                    }
                    solid.box(sd * 3.4f - 0.6f, -9.4f, -4.75f, sd * 3.4f + 0.6f, -8.8f, -4.7f, 0xFFF48FB1);
                }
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
            case "bat" -> {
                float flap = (float) (Math.sin(t * 3.2) * 26);
                for (int s = -1; s <= 1; s += 2) {
                    solid.push().move(s * 1.2f, 2.5f, 2.3f).rotY(s * (-25 + flap)).rotZ(s * -10f);
                    glow.push().move(s * 1.2f, 2.5f, 2.3f).rotY(s * (-25 + flap)).rotZ(s * -10f);
                    solid.box(Math.min(0, s * 11f), -1f, 0, Math.max(0, s * 11f), 0, 0.7f, 0xFF1A1A22);
                    float[] fx = {3.5f, 7f, 11f};
                    for (int k = 0; k < 3; k++) {
                        float bx = s * fx[k];
                        solid.box(Math.min(bx, bx + s * 0.6f), -0.5f, 0, Math.max(bx, bx + s * 0.6f), 6 + k, 0.6f, 0xFF1A1A22);
                        float px = k == 0 ? 0 : s * fx[k - 1];
                        solid.quad(px, 0, 0.35f, bx, 0, 0.35f, bx, 6 + k, 0.35f, (px + bx) / 2, 4.5f + k, 0.35f, 0xF0120E1A, 0xE04A2A6A);
                        glow.box(Math.min(bx, bx + s * 0.25f), 0.5f, 0.65f, Math.max(bx, bx + s * 0.25f), 5 + k, 0.7f, alpha(0xB388FF, 0.3f + 0.25f * (float) Math.sin(t * 2 + k)));
                    }
                    solid.pop();
                    glow.pop();
                }
            }
            case "mech" -> {
                float open = (float) (0.5 + 0.5 * Math.sin(t * 0.8));
                solid.box(-2.5f, 1.5f, 2f, 2.5f, 7f, 3.6f, 0xFF546E7A);
                glow.cube(0, 4f, 3.7f, 1.2f, alpha(0x00E5FF, (float) (0.6 + 0.4 * Math.sin(t * 3))));
                for (int s = -1; s <= 1; s += 2) {
                    for (int k = 0; k < 4; k++) {
                        float ang = s * (-10 - k * 14 * open - 8 * open);
                        solid.push().move(s * 2f, 2.5f, 3f).rotZ(ang).box(Math.min(0, s * 9f), -0.6f, -0.4f, Math.max(0, s * 9f), 0.6f, 0.4f, k % 2 == 0 ? 0xFF90A4AE : 0xFF78909C)
                                .box(Math.min(s * 8.4f, s * 9.6f), -0.9f, -0.5f, Math.max(s * 8.4f, s * 9.6f), 0.9f, 0.5f, 0xFF455A64).pop();
                        glow.push().move(s * 2f, 2.5f, 3f).rotZ(ang).box(Math.min(s * 2f, s * 7.5f), -0.25f, -0.45f, Math.max(s * 2f, s * 7.5f), 0.25f, -0.4f,
                                alpha(0x00E5FF, 0.5f + 0.5f * (float) Math.max(0, Math.sin(t * 4 - k)))).pop();
                    }
                }
            }
            case "ice" -> {
                float shimmer = (float) (0.55 + 0.2 * Math.sin(t * 2));
                for (int s = -1; s <= 1; s += 2) {
                    for (int k = 0; k < 5; k++) {
                        float ang = s * (-20 - k * 17) + (float) Math.sin(t * 1.5 + k) * 3;
                        float len = 9 - Math.abs(k - 2) * 1.6f;
                        glow.push().move(s * 1.4f, 2.5f, 2.6f).rotZ(ang).rotY(s * -15)
                                .box(-0.7f, -len, -0.4f, 0.7f, 0, 0.4f, alpha(0xB3E5FC, shimmer))
                                .box(-0.3f, -len - 1.2f, -0.2f, 0.3f, -len, 0.2f, alpha(0xFFFFFF, shimmer + 0.2f))
                                .box(-0.2f, -len + 1, -0.45f, 0.2f, -1, -0.4f, alpha(0xFFFFFF, 0.5f)).pop();
                    }
                }
            }
            case "shell" -> {
                int green = 0xFF558B2F, plate = 0xFF33691E;
                solid.box(-4.2f, 0.5f, 2f, 4.2f, 11.5f, 4.2f, green).box(-3.4f, 1.5f, 4.2f, 3.4f, 10.5f, 5.4f, green).box(-2.2f, 3f, 5.4f, 2.2f, 9f, 6.1f, green);
                for (int i = 0; i < 3; i++) for (int j = -1; j <= 1; j += 2)
                    solid.box(j * 1.9f - 1.2f, 2f + i * 3f, 5.42f, j * 1.9f + 1.2f, 4.4f + i * 3f, 5.5f, plate);
                solid.box(-1f, 3.4f, 6.12f, 1f, 8.4f, 6.2f, plate).box(-4.3f, 11f, 1.9f, 4.3f, 11.8f, 4.3f, 0xFFDCE775);
            }
            case "backpack" -> {
                solid.box(-3.6f, 1f, 2f, 3.6f, 10f, 5.2f, 0xFF8D6E63).box(-3.7f, 1f, 2f, 3.7f, 3.6f, 5.4f, 0xFF6D4C41)  // bag + flap
                        .box(-2.6f, 5.5f, 5.2f, 2.6f, 9f, 5.9f, 0xFF795548)                                                  // front pocket
                        .box(-0.5f, 2.8f, 5.45f, 0.5f, 3.8f, 5.6f, 0xFFFFC83D)                                               // buckle
                        .push().move(0, 0.2f, 3.6f).box(-4.4f, -1.4f, -1.2f, 4.4f, 1f, 1.2f, 0xFFC62828).pop()                 // bedroll
                        .box(-3.2f, -1f, 2.3f, -2.6f, 10f, 2.6f, 0xFF4E342E).box(2.6f, -1f, 2.3f, 3.2f, 10f, 2.6f, 0xFF4E342E);
                float sw = (float) Math.sin(t * 2.5) * 12;
                solid.push().move(3.8f, 6f, 4f).rotZ(sw).box(-0.6f, 0, -0.6f, 0.6f, 0.4f, 0.6f, 0xFF424242).box(-0.6f, 2.2f, -0.6f, 0.6f, 2.6f, 0.6f, 0xFF424242).pop();
                glow.push().move(3.8f, 6f, 4f).rotZ(sw).box(-0.45f, 0.4f, -0.45f, 0.45f, 2.2f, 0.45f, alpha(0xFFB300, (float) (0.8 + 0.2 * Math.sin(t * 9)))).pop();
            }
            case "sword" -> {
                solid.push().move(0, 6, 2.8f).rotZ(40)
                        .box(-0.5f, 2.5f, -0.4f, 0.5f, 6.5f, 0.4f, 0xFF6D4C41)      // handle
                        .box(-2.2f, 2.0f, -0.55f, 2.2f, 2.6f, 0.55f, 0xFF4DD0E1)   // guard
                        .box(-0.7f, -11f, -0.25f, 0.7f, 2f, 0.25f, 0xFF4DD0E1)     // blade
                        .box(-0.3f, -11.8f, -0.2f, 0.3f, -11f, 0.2f, 0xFF4DD0E1)
                        .cube(0, 6.9f, 0, 0.9f, 0xFF26C6DA).pop();
                // enchant glint running along the blade
                float g = (float) ((t * 0.6) % 1);
                glow.push().move(0, 6, 2.8f).rotZ(40).box(-0.75f, -11 + g * 13 - 1.5f, -0.3f, 0.75f, -11 + g * 13, -0.26f, 0xB0E1BEE7)
                        .box(-0.75f, -11 + g * 13 - 1.5f, 0.26f, 0.75f, -11 + g * 13, 0.3f, 0xB0E1BEE7).pop();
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
            case "ocean" -> {
                double w = Math.sin(x * 0.9 + t * 3) * 1.5 + y;
                yield (y % 4 == 1 && Math.abs(Math.sin(x * 0.9 + t * 3 + y)) > 0.7) ? 0xFFE1F5FE : 0xFF000000 | Mesh.mix(0xFF4FC3F7, 0xFF0D47A1, (float) Math.min(1, w / 16));
            }
            case "checker" -> ((x / 2 + y / 2) % 2 == 0) ? 0xFF111111 : 0xFFF5F5F5;
            case "lava" -> {
                double n = Math.sin(x * 1.7 + y * 0.9 + t * 1.5) + Math.sin(y * 1.3 - x * 0.6 - t);
                yield n > 0.6 ? 0xFEFFC107 : n > -0.2 ? 0xFEFF5722 : 0xFF3E2723;
            }
            case "forest" -> {
                int v = (x * 37 + y * 11) % 7;
                yield edge ? 0xFF4E342E : v == 0 ? 0xFF81C784 : v < 3 ? 0xFF388E3C : 0xFF2E7D32;
            }
            case "sunset" -> 0xFF000000 | Mesh.mix(0xFFFFB74D, 0xFF6A1B9A, y / 15f) & 0xFFFFFF;
            default -> 0xFF888888;
        };
    }

    // ------------------------------------------------------------------ pet (root space, floats by your shoulder)

    public static void pet(String pet, double t, Mesh solid, Mesh glow) {
        pet(pet, t, solid, glow, null);
    }

    /**
     * Draws a pet. With {@code at} null it rides on the shoulder; otherwise {@code at} is {x, y, z, yaw, hop} from
     * {@link Companion#pet}: where it stands next to the player (model pixels), which way it faces and how high it
     * hops while walking.
     */
    public static void pet(String pet, double t, Mesh solid, Mesh glow, float[] at) {
        float bob = (float) Math.sin(t * 2.5) * 1.2f;
        float x = -11, y = -2 + bob, z = 3, yaw = (float) Math.sin(t * 0.7) * 25;
        if (at != null) {
            x = at[0]; y = at[1] + (Companion.flies(pet) ? bob : -at[4]); z = at[2];
            yaw = at[3] + (Companion.flies(pet) ? (float) Math.sin(t * 0.7) * 10 : 0);
        }
        solid.push().move(x, y, z).rotY(yaw).scale(0.8f);
        glow.push().move(x, y, z).rotY(yaw).scale(0.8f);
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
            case "penguin" -> {
                float wad = (float) Math.sin(t * 5) * 8;
                solid.push().rotZ(wad)
                        .box(-2.5f, -6, -2.2f, 2.5f, 1, 2.2f, 0xFF263238).box(-1.8f, -4.5f, -2.3f, 1.8f, 0.8f, -2.2f, 0xFFFAFAFA)
                        .box(-0.6f, -4.6f, -3.2f, 0.6f, -3.8f, -2.2f, 0xFFFF9800)
                        .box(-2f, 1, -2.4f, -0.4f, 1.6f, 0, 0xFFFF9800).box(0.4f, 1, -2.4f, 2f, 1.6f, 0, 0xFFFF9800)
                        .box(-3f, -3.5f, -1, -2.5f, 0, 1, 0xFF263238).box(2.5f, -3.5f, -1, 3f, 0, 1, 0xFF263238)
                        .box(-1.5f, -5.4f, -2.3f, -0.7f, -4.7f, -2.2f, 0xFF000000).box(0.7f, -5.4f, -2.3f, 1.5f, -4.7f, -2.2f, 0xFF000000).pop();
                glow.push().rotZ(wad).box(-1.3f, -5.35f, -2.35f, -1.05f, -5.1f, -2.3f, 0xFFFFFFFF).box(0.9f, -5.35f, -2.35f, 1.15f, -5.1f, -2.3f, 0xFFFFFFFF).pop();
            }
            case "axolotl" -> {
                int pink = 0xFFF8A5C2, gill = 0xFFE05A8A;
                solid.box(-2, -2, -4, 2, 1, 2, pink).box(-2.4f, -3.5f, -6.5f, 2.4f, 0.5f, -3.5f, pink)
                        .push().move(0, -0.5f, 2).rotY((float) Math.sin(t * 3) * 25).box(-0.4f, -1.5f, 0, 0.4f, 1, 5, pink).pop()
                        .box(-1.8f, -2.4f, -6.6f, -1f, -1.6f, -6.5f, 0xFF111111).box(1f, -2.4f, -6.6f, 1.8f, -1.6f, -6.5f, 0xFF111111);
                for (int sd = -1; sd <= 1; sd += 2) for (int k = 0; k < 3; k++) {
                    float wig = (float) Math.sin(t * 4 + k) * 10;
                    solid.push().move(sd * 2.4f, -3 + k * 1.2f, -4.5f).rotZ(sd * (30 - k * 30 + wig)).box(Math.min(0, sd * 2f), -0.3f, -0.3f, Math.max(0, sd * 2f), 0.3f, 0.3f, gill).pop();
                }
            }
            case "cat" -> {
                int grey = 0xFF9E9E9E, stripe = 0xFF616161;
                solid.box(-2, -2, -3.5f, 2, 1.5f, 3.5f, grey).box(-2.2f, -5.5f, -6f, 2.2f, -1.5f, -2.5f, grey)
                        .box(-2.1f, -7f, -4f, -0.9f, -5.5f, -3f, grey).box(0.9f, -7f, -4f, 2.1f, -5.5f, -3f, grey)
                        .box(-0.6f, -3f, -6.1f, 0.6f, -2.4f, -6f, 0xFFF48FB1)
                        .push().move(0, -1, 3.5f).rotX(-50 + (float) Math.sin(t * 2) * 20).box(-0.5f, -0.5f, 0, 0.5f, 0.5f, 5, grey).box(-0.55f, -0.55f, 2, 0.55f, 0.55f, 3, stripe).pop();
                for (int i = 0; i < 3; i++) solid.box(-2.05f, -2.05f, -2.5f + i * 2.2f, 2.05f, -1.4f, -1.7f + i * 2.2f, stripe);
                boolean blink = (t % 4) < 0.15;
                glow.box(-1.6f, blink ? -4.1f : -4.6f, -6.05f, -0.6f, -3.8f, -6f, 0xFF76FF03).box(0.6f, blink ? -4.1f : -4.6f, -6.05f, 1.6f, -3.8f, -6f, 0xFF76FF03);
            }
            case "ufo" -> {
                float spin = (float) (t * 120);
                solid.push().rotY(spin).box(-4.5f, -1f, -4.5f, 4.5f, 0.2f, 4.5f, 0xFFB0BEC5).box(-3f, 0.2f, -3f, 3f, 1f, 3f, 0xFF78909C).pop();
                glow.box(-2.2f, -3.4f, -2.2f, 2.2f, -1f, 2.2f, 0x9080DEEA);
                glow.push().rotY(spin);
                for (int i = 0; i < 8; i++) glow.push().rotY(i * 45f).cube(0, -0.4f, 4.6f, 0.6f, ((i + (int) (t * 6)) % 3 == 0) ? 0xFFFFEB3B : 0xFFFF4081).pop();
                glow.pop();
                glow.box(-1.6f, 1f, -1.6f, 1.6f, 7f, 1.6f, alpha(0xB2FF59, (float) (0.15 + 0.1 * Math.sin(t * 5))));
            }
            case "jelly" -> {
                float pulse = (float) Math.sin(t * 3) * 0.4f;
                glow.box(-3 - pulse, -5, -3 - pulse, 3 + pulse, -1.5f, 3 + pulse, 0xA0E040FB).box(-2.2f, -6, -2.2f, 2.2f, -5, 2.2f, 0xA0E040FB)
                        .box(-1.4f, -4.4f, -1.4f, 1.4f, -2.2f, 1.4f, 0xC0FF80AB);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3;
                    float jx = (float) Math.cos(a) * 2, jz = (float) Math.sin(a) * 2, wav = (float) Math.sin(t * 4 + i) * 0.6f;
                    glow.box(jx - 0.2f + wav, -1.5f, jz - 0.2f, jx + 0.2f + wav, 2.5f + (i % 2), jz + 0.2f, 0x90F8BBD0);
                }
            }
            case "duck" -> {
                float dbob = (float) Math.abs(Math.sin(t * 4)) * 0.5f;
                solid.box(-2, -2 - dbob, -3, 2, 1, 3, 0xFFFFEB3B).box(-1.6f, -5 - dbob, -4, 1.6f, -2 - dbob, -1, 0xFFFFEB3B)
                        .box(-1f, -3.6f - dbob, -5.4f, 1f, -2.8f - dbob, -4, 0xFFFF9800)
                        .box(-2.4f, -1.5f - dbob, -1.5f, -2f, 0.5f - dbob, 2, 0xFFFDD835).box(2f, -1.5f - dbob, -1.5f, 2.4f, 0.5f - dbob, 2, 0xFFFDD835)
                        .box(-1.2f, -4.3f - dbob, -4.05f, -0.6f, -3.7f - dbob, -4, 0xFF000000).box(0.6f, -4.3f - dbob, -4.05f, 1.2f, -3.7f - dbob, -4, 0xFF000000)
                        .box(-0.6f, -1.2f, 3, 0.6f, 0, 3.8f, 0xFFFDD835);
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
