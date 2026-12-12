package dev.smpkits;

import net.minecraft.entity.Entity;

import java.util.Map;
import java.util.WeakHashMap;

/** Explosion power for orbital strike TNT and skulls; read by the mixins when they go off. */
public final class Boost {
    private Boost() {}
    private static final Map<Entity, Float> POWER = new WeakHashMap<>();

    public static <T extends Entity> T mark(T e, float power) { if (e != null) POWER.put(e, power); return e; }

    public static Float power(Entity e) { return POWER.get(e); }

    public static void forget(Entity e) { POWER.remove(e); }
}
