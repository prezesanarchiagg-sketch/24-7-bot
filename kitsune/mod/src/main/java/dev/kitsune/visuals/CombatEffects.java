package dev.kitsune.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.random.Random;

import java.util.HashMap;
import java.util.Map;

/** Hit and kill sounds plus death effects. */
public final class CombatEffects {
    private CombatEffects() {}

    /** entity id -> tick we last hit it, so a death shortly after counts as our kill. */
    private static final Map<Integer, Long> lastHit = new HashMap<>();
    private static long ticks;
    private static ClientWorld lastWorld;

    public static void onAttack(Entity target) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.hitSounds.enabled) return;
        lastHit.put(target.getId(), ticks);
        play(cfg.hitSounds.hit, 1.4f, cfg.hitSounds.volume);
    }

    public static void tick(MinecraftClient mc) {
        ticks++;
        if (mc.world != lastWorld) {
            lastHit.clear();
            lastWorld = mc.world;
        }
        if (mc.world == null) return;
        VisualsConfig cfg = VisualsConfig.get();
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity le) || le.deathTime != 1) continue;
            Long hit = lastHit.remove(le.getId());
            if (cfg.enabled && cfg.hitSounds.enabled && hit != null && ticks - hit < 60) {
                play(cfg.hitSounds.kill, 1.0f, cfg.hitSounds.volume);
            }
            if (cfg.enabled && cfg.deathEffects.enabled && le != mc.player
                    && (!cfg.deathEffects.playersOnly || le instanceof PlayerEntity)) {
                deathEffect(mc.world, le, cfg.deathEffects.style);
            }
        }
        if (ticks % 200 == 0) lastHit.values().removeIf(t -> ticks - t > 200);
    }

    private static void deathEffect(ClientWorld world, LivingEntity e, String style) {
        Random rnd = world.getRandom();
        double x = e.getX(), y = e.getY() + e.getHeight() / 2, z = e.getZ();
        switch (style == null ? "souls" : style) {
            case "lightning" -> {
                LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(world);
                if (bolt != null) {
                    bolt.refreshPositionAfterTeleport(e.getX(), e.getY(), e.getZ());
                    bolt.setCosmetic(true);
                    world.addEntity(bolt);
                }
            }
            case "explosion" -> {
                world.addParticle(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 0, 0, 0);
                burst(world, rnd, ParticleTypes.FLASH, x, y, z, 1, 0);
                burst(world, rnd, ParticleTypes.SMOKE, x, y, z, 20, 0.15);
            }
            case "hearts" -> burst(world, rnd, ParticleTypes.HEART, x, y, z, 14, 0.25);
            case "totem" -> burst(world, rnd, ParticleTypes.TOTEM_OF_UNDYING, x, y, z, 60, 0.6);
            default -> {
                burst(world, rnd, ParticleTypes.SOUL, x, y, z, 18, 0.08);
                burst(world, rnd, ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 12, 0.05);
            }
        }
    }

    private static void burst(ClientWorld world, Random rnd, ParticleEffect type, double x, double y, double z, int n, double speed) {
        for (int i = 0; i < n; i++) {
            world.addParticle(type,
                    x + rnd.nextGaussian() * 0.3, y + rnd.nextGaussian() * 0.4, z + rnd.nextGaussian() * 0.3,
                    rnd.nextGaussian() * speed, Math.abs(rnd.nextGaussian()) * speed + speed * 0.5, rnd.nextGaussian() * speed);
        }
    }

    static SoundEvent sound(String name) {
        if (name == null) return null;
        return switch (name) {
            case "pling" -> SoundEvents.BLOCK_NOTE_BLOCK_PLING.value();
            case "bell" -> SoundEvents.BLOCK_NOTE_BLOCK_BELL.value();
            case "chime" -> SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
            case "orb" -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
            case "arrow" -> SoundEvents.ENTITY_ARROW_HIT_PLAYER;
            case "levelup" -> SoundEvents.ENTITY_PLAYER_LEVELUP;
            default -> null;
        };
    }

    private static void play(String name, float pitch, float volume) {
        SoundEvent s = sound(name);
        if (s == null) return;
        MinecraftClient.getInstance().getSoundManager()
                .play(PositionedSoundInstance.master(s, pitch, Math.max(0f, Math.min(1f, volume))));
    }
}
