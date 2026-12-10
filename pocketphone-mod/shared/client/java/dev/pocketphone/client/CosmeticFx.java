package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.component.type.FireworkExplosionComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Particle side of cosmetics: aura particles every tick, and animated kill effects in the world. */
public final class CosmeticFx {
    private CosmeticFx() {}

    private static final Random R = Random.create();

    /** A kill effect that keeps animating for a few ticks. */
    private interface Step { boolean tick(MinecraftClient mc, int age); }
    private record Running(Step step, int[] age) {}
    private static final List<Running> running = new ArrayList<>();

    static void tickRunning(MinecraftClient mc) {
        if (mc.isPaused()) return;
        for (Iterator<Running> it = running.iterator(); it.hasNext(); ) {
            Running r = it.next();
            if (!r.step().tick(mc, r.age()[0]++)) it.remove();
        }
        if (running.size() > 40) running.remove(0);
    }

    private static void run(Step s) { running.add(new Running(s, new int[]{0})); }

    private static int hue(float h) {
        return java.awt.Color.HSBtoRGB(h, 0.85f, 1f) & 0xFFFFFF;
    }

    static void auraParticles(MinecraftClient mc, PlayerEntity p, String aura) {
        boolean self = p == mc.player && mc.options.getPerspective() == Perspective.FIRST_PERSON;
        float rate = self ? 0.35f : 1f; // keep your own view clear
        double x = p.getX(), y = p.getY(), z = p.getZ();
        double a = R.nextDouble() * Math.PI * 2;
        double rx = Math.cos(a), rz = Math.sin(a);
        switch (aura) {
            case "flame" -> {
                if (R.nextFloat() < 0.35f * rate) Compat.particle(ParticleTypes.FLAME, x + rx * 0.8, y + 0.05, z + rz * 0.8, 0, 0.03, 0);
                if (R.nextFloat() < 0.05f * rate) Compat.particle(ParticleTypes.LAVA, x + rx * 0.8, y + 0.1, z + rz * 0.8, 0, 0, 0);
            }
            case "galaxy" -> {
                if (R.nextFloat() < 0.18f * rate)
                    Compat.particle(ParticleTypes.END_ROD, x + rx * 0.9, y + 0.3 + R.nextDouble() * 1.6, z + rz * 0.9, -rz * 0.02, 0, rx * 0.02);
            }
            case "hearts" -> {
                if (R.nextFloat() < 0.06f * rate) Compat.particle(ParticleTypes.HEART, x + rx * 0.7, y + 0.6 + R.nextDouble() * 1.4, z + rz * 0.7, 0, 0.05, 0);
            }
            case "electric" -> {
                if (R.nextFloat() < 0.3f * rate) Compat.particle(ParticleTypes.ELECTRIC_SPARK, x + rx * 0.85, y + R.nextDouble() * 1.9, z + rz * 0.85, rx * 0.1, 0, rz * 0.1);
            }
            case "rainbow" -> {
                if (R.nextFloat() < 0.45f * rate) {
                    float h = (float) (a / (Math.PI * 2) + (System.currentTimeMillis() % 3000) / 3000.0);
                    Compat.particle(Compat.dust(hue(h), 0.9f), x + rx * 0.85, y + 0.08, z + rz * 0.85, 0, 0, 0);
                }
            }
            case "shadow" -> {
                if (R.nextFloat() < 0.12f * rate) Compat.particle(ParticleTypes.LARGE_SMOKE, x + rx * 0.6, y + 0.1, z + rz * 0.6, 0, 0.02, 0);
                if (R.nextFloat() < 0.25f * rate) Compat.particle(ParticleTypes.PORTAL, x + rx * 0.7, y + R.nextDouble() * 1.8, z + rz * 0.7, -rx * 0.4, 0, -rz * 0.4);
            }
            case "snow" -> {
                if (R.nextFloat() < 0.4f * rate) {
                    double yaw = Math.toRadians(p.getBodyYaw());
                    Compat.particle(ParticleTypes.SNOWFLAKE, x + (R.nextDouble() - 0.5) * 0.8 - Math.sin(yaw) * 0.05, y + 2.55,
                            z + (R.nextDouble() - 0.5) * 0.8 + Math.cos(yaw) * 0.05, 0, -0.05, 0);
                }
            }
            default -> {}
        }
    }

    private static final java.util.Map<Integer, double[]> lastPos = new java.util.HashMap<>();

    /** Trail particles where the player walks. */
    static void trail(MinecraftClient mc, PlayerEntity p, String trail) {
        double[] last = lastPos.get(p.getId());
        double x = p.getX(), y = p.getY(), z = p.getZ();
        lastPos.put(p.getId(), new double[]{x, y, z});
        if (lastPos.size() > 200) lastPos.clear();
        if (last == null) return;
        double moved = Math.abs(x - last[0]) + Math.abs(z - last[2]) + Math.abs(y - last[1]);
        if (moved < 0.05 || moved > 4) return;
        boolean self = p == mc.player && mc.options.getPerspective() == Perspective.FIRST_PERSON;
        if (self && R.nextFloat() < 0.5f) return;
        double ox = (R.nextDouble() - 0.5) * 0.4, oz = (R.nextDouble() - 0.5) * 0.4;
        switch (trail) {
            case "sparkle" -> Compat.particle(ParticleTypes.END_ROD, x + ox, y + 0.1, z + oz, 0, 0.01, 0);
            case "flame" -> Compat.particle(ParticleTypes.FLAME, x + ox, y + 0.05, z + oz, 0, 0.01, 0);
            case "notes" -> { if (R.nextFloat() < 0.4f) Compat.particle(ParticleTypes.NOTE, x + ox, y + 0.3, z + oz, R.nextFloat(), 0, 0); }
            case "hearts" -> { if (R.nextFloat() < 0.3f) Compat.particle(ParticleTypes.HEART, x + ox, y + 0.3, z + oz, 0, 0, 0); }
            case "bubbles" -> Compat.particle(ParticleTypes.BUBBLE_POP, x + ox, y + 0.15, z + oz, 0, 0.03, 0);
            case "soul" -> Compat.particle(ParticleTypes.SOUL_FIRE_FLAME, x + ox, y + 0.05, z + oz, 0, 0.01, 0);
            case "glow" -> { if (R.nextFloat() < 0.5f) Compat.particle(ParticleTypes.GLOW, x + ox, y + 0.2, z + oz, 0, 0.02, 0); }
            case "magic" -> Compat.particle(ParticleTypes.WITCH, x + ox, y + 0.1, z + oz, 0, 0, 0);
            case "petals" -> { if (R.nextFloat() < 0.6f) Compat.particle(Compat.dust(R.nextBoolean() ? 0xF8BBD0 : 0xF48FB1, 0.8f), x + ox, y + 0.6 + R.nextDouble() * 0.5, z + oz, 0, -0.02, 0); }
            case "rainbow" -> {
                int rgb = java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 3000) / 3000f, 0.9f, 1f) & 0xFFFFFF;
                Compat.particle(Compat.dust(rgb, 1.2f), x + ox, y + 0.1, z + oz, 0, 0, 0);
            }
            default -> {}
        }
    }

    /** Small particles that come off hats; fewer when it's your own head in first person. */
    static void headParticles(MinecraftClient mc, PlayerEntity p, String hat) {
        if (p == mc.player && mc.options.getPerspective() == Perspective.FIRST_PERSON) return;
        double yaw = Math.toRadians(p.getHeadYaw());
        double x = p.getX(), y = p.getEyeY() + 0.45, z = p.getZ();
        double a = R.nextDouble() * Math.PI * 2, rx = Math.cos(a), rz = Math.sin(a);
        switch (hat) {
            case "crown" -> { if (R.nextFloat() < 0.12f) Compat.particle(ParticleTypes.WAX_ON, x + rx * 0.3, y + 0.15, z + rz * 0.3, 0, 0, 0); }
            case "halo" -> { if (R.nextFloat() < 0.15f) Compat.particle(ParticleTypes.END_ROD, x + rx * 0.33, y + 0.3, z + rz * 0.33, 0, -0.01, 0); }
            case "horns" -> {
                if (R.nextFloat() < 0.1f) {
                    int s = R.nextBoolean() ? 1 : -1;
                    double hx = x + Math.cos(yaw) * 0.36 * s, hz = z + Math.sin(yaw) * 0.36 * s;
                    Compat.particle(R.nextFloat() < 0.5f ? ParticleTypes.SMALL_FLAME : ParticleTypes.SMOKE, hx, y + 0.5, hz, 0, 0.01, 0);
                }
            }
            case "headphones" -> { if (R.nextFloat() < 0.04f) Compat.particle(ParticleTypes.NOTE, x + rx * 0.4, y + 0.1, z + rz * 0.4, R.nextFloat(), 0, 0); }
            case "witch" -> { if (R.nextFloat() < 0.1f) Compat.particle(ParticleTypes.WITCH, x + rx * 0.45, y, z + rz * 0.45, 0, 0, 0); }
            case "flowers" -> { if (R.nextFloat() < 0.08f) Compat.particle(ParticleTypes.SPORE_BLOSSOM_AIR, x + rx * 0.3, y + 0.1, z + rz * 0.3, 0, 0, 0); }
            case "party" -> { if (R.nextFloat() < 0.08f) Compat.particle(Compat.dust(hue(R.nextFloat()), 0.8f), x + rx * 0.3, y + 0.5, z + rz * 0.3, 0, 0, 0); }
            case "viking" -> { if (R.nextFloat() < 0.05f) Compat.particle(ParticleTypes.ELECTRIC_SPARK, x + rx * 0.3, y, z + rz * 0.3, 0, 0, 0); }
            default -> {}
        }
    }

    /** Feathers, embers and glitter coming off wings. */
    static void backParticles(MinecraftClient mc, PlayerEntity p, String back) {
        if (p == mc.player && mc.options.getPerspective() == Perspective.FIRST_PERSON) return;
        double yaw = Math.toRadians(p.getBodyYaw());
        double bx = Math.sin(yaw) * 0.35, bz = -Math.cos(yaw) * 0.35;
        double sx = Math.cos(yaw), sz = Math.sin(yaw);
        double span = (R.nextDouble() * 2 - 1) * 0.8;
        double x = p.getX() + bx + sx * span, y = p.getY() + 1.1 + R.nextDouble() * 0.7, z = p.getZ() + bz + sz * span;
        switch (back) {
            case "angel" -> { if (R.nextFloat() < 0.06f) Compat.particle(ParticleTypes.WHITE_ASH, x, y, z, 0, -0.02, 0); if (R.nextFloat() < 0.05f) Compat.particle(ParticleTypes.END_ROD, x, y, z, 0, -0.01, 0); }
            case "demon" -> { if (R.nextFloat() < 0.1f) Compat.particle(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 0, 0.01, 0); if (R.nextFloat() < 0.04f) Compat.particle(ParticleTypes.SMOKE, x, y, z, 0, 0.02, 0); }
            case "butterfly" -> { if (R.nextFloat() < 0.12f) Compat.particle(Compat.dust(hue(R.nextFloat()), 0.6f), x, y, z, 0, 0, 0); }
            case "dragon" -> { if (R.nextFloat() < 0.07f) Compat.particle(ParticleTypes.SMOKE, x, y, z, 0, 0.02, 0); if (R.nextFloat() < 0.03f) Compat.particle(ParticleTypes.SMALL_FLAME, x, y, z, 0, 0.01, 0); }
            case "fairy" -> { if (R.nextFloat() < 0.2f) Compat.particle(Compat.dust(R.nextBoolean() ? 0xB2EBF2 : 0xF8BBD0, 0.5f), x, y, z, 0, 0, 0); }
            case "phoenix" -> { if (R.nextFloat() < 0.2f) Compat.particle(ParticleTypes.FLAME, x, y, z, 0, 0.02, 0); if (R.nextFloat() < 0.03f) Compat.particle(ParticleTypes.LAVA, x, y, z, 0, 0, 0); }
            case "jetpack" -> { if (R.nextFloat() < 0.03f) Compat.particle(ParticleTypes.ELECTRIC_SPARK, x, y, z, 0, 0, 0); }
            default -> {}
        }
    }

    static void jetpackParticles(MinecraftClient mc, PlayerEntity p) {
        if (p == mc.player && mc.options.getPerspective() == Perspective.FIRST_PERSON) return;
        boolean flying = !p.isOnGround();
        if (R.nextFloat() > (flying ? 0.9f : 0.25f)) return;
        double yaw = Math.toRadians(p.getBodyYaw());
        double bx = Math.sin(yaw) * 0.32, bz = -Math.cos(yaw) * 0.32; // behind the back
        double sx = Math.cos(yaw) * 0.12, sz = Math.sin(yaw) * 0.12;
        double y = p.getY() + (p.isSneaking() ? 0.55 : 0.75);
        for (int side = -1; side <= 1; side += 2) {
            Compat.particle(ParticleTypes.FLAME, p.getX() + bx + sx * side, y, p.getZ() + bz + sz * side, 0, flying ? -0.15 : -0.03, 0);
            if (flying && R.nextFloat() < 0.4f) Compat.particle(ParticleTypes.SMOKE, p.getX() + bx + sx * side, y - 0.2, p.getZ() + bz + sz * side, 0, -0.05, 0);
        }
    }

    /** Plays a kill effect where something died. */
    static void kill(MinecraftClient mc, String kind, double x, double y, double z, float h) {
        if (mc.world == null) return;
        double cy = y + h * 0.5;
        switch (kind) {
            case "lightning" -> Compat.lightning(x, y, z);
            case "fireworks" -> {
                List<FireworkExplosionComponent> fx = List.of(
                        new FireworkExplosionComponent(FireworkExplosionComponent.Type.LARGE_BALL, IntList.of(0xFF5252, 0xFFEB3B, 0x40C4FF), IntList.of(0xFFFFFF), true, true),
                        new FireworkExplosionComponent(FireworkExplosionComponent.Type.STAR, IntList.of(0xE040FB, 0x69F0AE), IntList.of(), false, true));
                Compat.fireworks(x, y + h + 0.6, z, fx);
            }
            case "souls" -> {
                Compat.soundAt(SoundEvents.PARTICLE_SOUL_ESCAPE.value(), x, cy, z, 1.2f, 0.8f);
                run((m, age) -> {
                    for (int i = 0; i < 3; i++) {
                        double ang = age * 0.5 + i * Math.PI * 2 / 3;
                        double r = 0.7 - age * 0.02;
                        Compat.particle(ParticleTypes.SOUL, x + Math.cos(ang) * r, y + age * 0.12, z + Math.sin(ang) * r, 0, 0.02, 0);
                        Compat.particle(ParticleTypes.SOUL_FIRE_FLAME, x + Math.cos(ang + 0.4) * r, y + age * 0.12, z + Math.sin(ang + 0.4) * r, 0, 0, 0);
                    }
                    return age < 25;
                });
            }
            case "hearts" -> {
                Compat.soundAt(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, x, cy, z, 1.5f, 1.4f);
                run((m, age) -> {
                    if (age % 3 == 0) for (int i = 0; i < 6; i++) {
                        double ang = R.nextDouble() * Math.PI * 2;
                        Compat.particle(ParticleTypes.HEART, x + Math.cos(ang) * 0.5, cy + age * 0.06, z + Math.sin(ang) * 0.5, 0, 0.1, 0);
                    }
                    return age < 15;
                });
            }
            case "totem" -> {
                Compat.soundAt(SoundEvents.ITEM_TOTEM_USE, x, cy, z, 0.5f, 1.3f);
                for (int i = 0; i < 70; i++) {
                    Compat.particle(ParticleTypes.TOTEM_OF_UNDYING, x, cy, z, (R.nextDouble() - 0.5) * 0.9, R.nextDouble() * 0.8, (R.nextDouble() - 0.5) * 0.9);
                }
            }
            case "confetti" -> {
                Compat.soundAt(SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE, x, cy, z, 1f, 1.4f);
                int[] cols = {0xFF5252, 0xFFEB3B, 0x69F0AE, 0x40C4FF, 0xE040FB, 0xFF9800};
                run((m, age) -> {
                    for (int i = 0; i < 12; i++)
                        Compat.particle(Compat.dust(cols[R.nextInt(cols.length)], 1f), x + (R.nextDouble() - 0.5) * 1.5, cy + 1 - age * 0.05 + R.nextDouble(), z + (R.nextDouble() - 0.5) * 1.5, 0, 0, 0);
                    return age < 16;
                });
            }
            case "ghost" -> {
                Compat.soundAt(SoundEvents.ENTITY_VEX_AMBIENT, x, cy, z, 1f, 1.2f);
                run((m, age) -> {
                    double gy = y + age * 0.1;
                    for (int i = 0; i < 6; i++) {
                        double ang = i * Math.PI / 3 + age * 0.2;
                        Compat.particle(Compat.dust(0xECEFF1, 1.4f), x + Math.cos(ang) * 0.3, gy + 0.6, z + Math.sin(ang) * 0.3, 0, 0, 0);
                    }
                    Compat.particle(Compat.dust(0x111111, 0.8f), x - 0.12, gy + 0.8, z, 0, 0, 0);
                    Compat.particle(Compat.dust(0x111111, 0.8f), x + 0.12, gy + 0.8, z, 0, 0, 0);
                    if (age % 3 == 0) Compat.particle(ParticleTypes.SOUL, x, gy + 0.3, z, 0, 0.02, 0);
                    return age < 30;
                });
            }
            case "ender" -> {
                Compat.soundAt(SoundEvents.ENTITY_ENDERMAN_TELEPORT, x, cy, z, 1f, 0.6f);
                run((m, age) -> {
                    for (int i = 0; i < 8; i++) {
                        double ang = R.nextDouble() * Math.PI * 2, r = 1.6 - age * 0.06;
                        double px = x + Math.cos(ang) * r, pz = z + Math.sin(ang) * r, py = y + R.nextDouble() * h;
                        Compat.particle(ParticleTypes.REVERSE_PORTAL, px, py, pz, (x - px) * 0.1, (cy - py) * 0.1, (z - pz) * 0.1);
                    }
                    if (age == 20) for (int i = 0; i < 40; i++)
                        Compat.particle(ParticleTypes.PORTAL, x, cy, z, (R.nextDouble() - 0.5) * 2, (R.nextDouble() - 0.5) * 2, (R.nextDouble() - 0.5) * 2);
                    return age < 21;
                });
            }
            default -> {}
        }
    }
}
