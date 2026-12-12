package dev.smpkits;

import dev.smpkits.compat.Compat;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.entity.projectile.WitherSkullEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Orbital strikes as in the Unstable SMP: one-use fishing rods that fire the orbital strike cannon at the
 * block you look at, with no delay. Nuke: a centre charge and ten rings of TNT that fall from the sky and go
 * off together as they land. Stab: a column of TNT down the target that blows a shaft to bedrock at once.
 * Dogs: a pack of wolves tamed to you. Chunk eater: the chunk is eaten away to bedrock. Wither: the wither
 * skull cannon, a rain of wither skulls.
 */
public final class Strikes {
    private Strikes() {}

    public enum Type {
        NUKE("nuke", "Nuke", Formatting.RED, "Centre charge and 10 rings of TNT from the sky"),
        STAB("stab", "Stab", Formatting.GOLD, "A column of TNT that blows a shaft straight to bedrock"),
        DOG("dog", "Dogs", Formatting.AQUA, "A pack of wolves tamed to you"),
        CHUNK_EATER("chunk_eater", "Chunk Eater", Formatting.DARK_PURPLE, "Eats the whole chunk down to bedrock"),
        WITHER("wither", "Wither Skull Cannon", Formatting.DARK_GRAY, "Rains wither skulls on the target");

        public final String id, title, desc;
        public final Formatting color;

        Type(String id, String title, Formatting color, String desc) {
            this.id = id; this.title = title; this.color = color; this.desc = desc;
        }

        public static Type of(String s) {
            if (s == null) return null;
            String k = s.trim().toLowerCase().replace(' ', '_');
            if (k.equals("dogs") || k.equals("wolf") || k.equals("wolves")) return DOG;
            if (k.equals("chunkeater")) return CHUNK_EATER;
            if (k.equals("withercannon") || k.equals("wither_cannon") || k.equals("skull")) return WITHER;
            for (Type t : values()) if (t.id.equals(k) || t.name().equalsIgnoreCase(k)) return t;
            return null;
        }
    }

    static final String KEY = "smpkits_strike";
    private static final List<Job> jobs = new ArrayList<>();
    private static final Map<UUID, Long> lastUse = new HashMap<>();
    private static final Random rnd = new Random();

    /** A one-use orbital strike fishing rod. */
    public static ItemStack stack(Type t, int count) {
        ItemStack st = Compat.stack("fishing_rod", 1);
        st.set(net.minecraft.component.DataComponentTypes.CUSTOM_NAME, Text.literal(t.title).formatted(t.color).styled(s -> s.withItalic(false).withBold(true)));
        st.set(net.minecraft.component.DataComponentTypes.LORE, new net.minecraft.component.type.LoreComponent(List.of(
                Text.literal("Orbital Strike Cannon").formatted(Formatting.DARK_RED).styled(s -> s.withItalic(false)),
                Text.literal(t.desc).formatted(Formatting.GRAY).styled(s -> s.withItalic(false)),
                Text.literal("Cast at the block you look at · one use").formatted(Formatting.YELLOW).styled(s -> s.withItalic(false)))));
        st.set(net.minecraft.component.DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        Compat.tag(st, KEY, t.id);
        return st;
    }

    public static Type typeOf(ItemStack st) { return Type.of(Compat.tag(st, KEY)); }

    /** Right-click with an item: a strike rod fires instead of casting. Returns true when it was a strike rod. */
    public static boolean onUse(ServerPlayerEntity p, ItemStack st) {
        Type t = typeOf(st);
        if (t == null) return false;
        Kits.Settings s = Kits.settings();
        if (!s.strikesEnabled) { p.sendMessage(Text.literal("Orbital strikes are turned off on this server").formatted(Formatting.RED), true); return true; }
        long left = lastUse.getOrDefault(p.getUuid(), 0L) + s.strikeCooldownSeconds * 1000L - System.currentTimeMillis();
        if (left > 0) { p.sendMessage(Text.literal("Orbital cannon reloading: " + (left / 1000 + 1) + "s").formatted(Formatting.RED), true); return true; }
        BlockPos target = aim(p);
        if (target == null) { p.sendMessage(Text.literal("No target: look at a block").formatted(Formatting.RED), true); return true; }
        lastUse.put(p.getUuid(), System.currentTimeMillis());
        if (s.strikeItemsUsedUp && !p.isCreative()) st.decrement(1);
        launch(Compat.world(p), p, t, target);
        return true;
    }

    public static BlockPos aim(ServerPlayerEntity p) {
        HitResult hit = p.raycast(Math.max(16, Kits.settings().strikeRange), 1.0f, true);
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        return ((BlockHitResult) hit).getBlockPos();
    }

    public static void launch(ServerWorld w, ServerPlayerEntity owner, Type t, BlockPos target) {
        int x = target.getX(), z = target.getZ();
        int y = Math.max(target.getY(), Compat.surfaceY(w, x, z) - 1);
        BlockPos at = new BlockPos(x, y, z);
        SmpKits.LOG.info("Orbital {} at {} {} {} by {}", t.id, x, y, z, owner == null ? "command" : owner.getName().getString());
        if (owner != null) owner.sendMessage(Text.literal("☄ " + t.title + " → " + x + " " + y + " " + z).formatted(t.color), true);
        w.playSound(null, x + 0.5, y + 1, z + 0.5, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 10f, 0.6f);
        Job j = new Job(w, owner == null ? null : owner.getUuid(), t, at);
        if (!j.fire()) jobs.add(j);
    }

    public static void tick(MinecraftServer server) {
        for (Iterator<Job> i = jobs.iterator(); i.hasNext(); ) {
            Job j = i.next();
            boolean done;
            try { done = j.tick(); }
            catch (RuntimeException e) { SmpKits.LOG.warn("Orbital strike stopped", e); done = true; }
            if (done) i.remove();
        }
    }

    public static int running() { return jobs.size(); }

    /** Ticks a TNT takes to fall the given height from rest (vanilla gravity 0.04, drag 0.98). */
    static int fallTicks(double h) {
        double v = 0, y = 0; int t = 0;
        while (y > -h && t < 400) { v -= 0.04; y += v; v *= 0.98; t++; }
        return t;
    }

    // ------------------------------------------------------------------------------------------------
    private static final class Job {
        final ServerWorld w;
        final UUID owner;
        final Type type;
        final BlockPos at;
        int age, cursor;

        Job(ServerWorld w, UUID owner, Type type, BlockPos at) {
            this.w = w; this.owner = owner; this.type = type; this.at = at;
        }

        double cx() { return at.getX() + 0.5; }
        double cz() { return at.getZ() + 0.5; }

        /** Fires at once. Returns true when nothing is left to do on later ticks. */
        boolean fire() {
            switch (type) {
                case NUKE -> nuke();
                case STAB -> stab();
                case DOG -> dogs();
                case WITHER -> { return skulls(); }
                case CHUNK_EATER -> { return startEating(); }
            }
            return true;
        }

        boolean tick() {
            age++;
            return switch (type) {
                case WITHER -> skulls();
                case CHUNK_EATER -> eat();
                default -> true;
            };
        }

        TntEntity tnt(double x, double y, double z, int fuse) {
            TntEntity t = new TntEntity(w, x, y, z, null);
            t.setVelocity(0, 0, 0);
            t.setFuse(Math.max(1, fuse));
            w.spawnEntity(t);
            return t;
        }

        /** A TNT dropped from the sky over (x, z) that goes off as it lands. */
        void drop(double x, double z, double height) {
            int ground = Compat.surfaceY(w, (int) Math.floor(x), (int) Math.floor(z));
            double y = Math.min(w.getBottomY() + 380, at.getY() + height);
            tnt(x, y, z, fallTicks(Math.max(0, y - ground)) + 1);
        }

        /** Nuke: a centre stack and concentric rings of TNT, all dropped together from the sky. */
        void nuke() {
            Kits.Settings s = Kits.settings();
            int rings = Math.max(1, Math.min(20, s.nukeRings));
            double gap = Math.max(2, Math.min(10, s.nukeRingGap)), h = Math.max(20, Math.min(200, s.nukeHeight));
            int n = 0;
            for (int k = 0; k < 16; k++, n++) drop(cx(), cz(), h + k * 0.6);
            for (int r = 1; r <= rings; r++) {
                double rad = r * gap;
                int count = (int) Math.round(2 * Math.PI * rad / 2.5);
                for (int k = 0; k < count; k++, n++) {
                    double a = k * 2 * Math.PI / count;
                    drop(cx() + Math.cos(a) * rad, cz() + Math.sin(a) * rad, h);
                }
            }
            SmpKits.LOG.info("Orbital nuke: {} TNT", n);
        }

        /** Stab: TNT from the surface to bedrock, all at once, so the shaft opens in a moment. */
        void stab() {
            int bottom = w.getBottomY();
            int top = Compat.surfaceY(w, at.getX(), at.getZ());
            // Water and lava stop TNT breaking blocks, so the shaft is drained first.
            BlockPos.Mutable m = new BlockPos.Mutable();
            for (int y = top + 1; y > bottom; y--)
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                    m.set(at.getX() + dx, y, at.getZ() + dz);
                    if (wet(w.getBlockState(m))) w.setBlockState(m, Blocks.AIR.getDefaultState(), 2 | 16);
                }
            int n = 0;
            for (int y = top + 1; y > bottom; y -= 2, n++) {
                // Upper charges go a tick earlier, so the blast runs down the shaft.
                int fuse = 1 + (top + 1 - y) / 24;
                tnt(cx(), y, cz(), fuse);
            }
            // A few from the sky for the look of the shot coming in.
            for (int k = 1; k <= 6; k++) tnt(cx(), top + 6 + k * 3, cz(), 3 + k);
            SmpKits.LOG.info("Orbital stab: {} TNT from y={} to {}", n, top + 1, bottom + 1);
        }

        boolean wet(BlockState s) {
            return s.isOf(Blocks.WATER) || s.isOf(Blocks.LAVA) || s.isOf(Blocks.BUBBLE_COLUMN) || s.isOf(Blocks.SEAGRASS)
                    || s.isOf(Blocks.TALL_SEAGRASS) || s.isOf(Blocks.KELP) || s.isOf(Blocks.KELP_PLANT);
        }

        /** Dogs: wolves tamed to the shooter appear around the target and go for the nearest other player. */
        void dogs() {
            int total = Math.max(1, Math.min(200, Kits.settings().dogCount));
            ServerPlayerEntity o = owner == null ? null : w.getServer().getPlayerManager().getPlayer(owner);
            for (int k = 0; k < total; k++) {
                WolfEntity wolf = Compat.create(EntityType.WOLF, w);
                if (wolf == null) return;
                double a = rnd.nextDouble() * Math.PI * 2, r = 1 + rnd.nextDouble() * 5;
                double x = cx() + Math.cos(a) * r, z = cz() + Math.sin(a) * r;
                int y = Compat.surfaceY(w, (int) Math.floor(x), (int) Math.floor(z));
                wolf.refreshPositionAndAngles(x, y, z, rnd.nextFloat() * 360, 0);
                if (o != null) Compat.tame(wolf, o);
                ServerPlayerEntity prey = null;
                double best = 48 * 48;
                for (ServerPlayerEntity pl : w.getPlayers()) {
                    if (o != null && pl.getUuid().equals(o.getUuid())) continue;
                    if (pl.isSpectator() || pl.isCreative()) continue;
                    double d = pl.squaredDistanceTo(x, y, z);
                    if (d < best) { best = d; prey = pl; }
                }
                if (prey != null) wolf.setTarget(prey);
                w.spawnEntity(wolf);
            }
            w.spawnParticles(ParticleTypes.CLOUD, cx(), at.getY() + 1.5, cz(), 80, 3, 0.5, 3, 0.05);
        }

        /** Wither skull cannon: skulls rain on the target for a few seconds. */
        boolean skulls() {
            int total = Math.max(1, Math.min(2000, Kits.settings().witherSkulls));
            int perTick = Math.max(1, total / 60);
            ServerPlayerEntity o = owner == null ? null : w.getServer().getPlayerManager().getPlayer(owner);
            for (int k = 0; k < perTick && cursor < total; k++, cursor++) {
                double a = rnd.nextDouble() * Math.PI * 2, r = Math.sqrt(rnd.nextDouble()) * 7;
                double x = cx() + Math.cos(a) * r, z = cz() + Math.sin(a) * r;
                WitherSkullEntity skull = Compat.create(EntityType.WITHER_SKULL, w);
                if (skull == null) return true;
                skull.refreshPositionAndAngles(x, at.getY() + 30 + rnd.nextDouble() * 6, z, 0, 90);
                skull.setVelocity((rnd.nextDouble() - 0.5) * 0.2, -1.6, (rnd.nextDouble() - 0.5) * 0.2);
                if (o != null) skull.setOwner(o);
                if (rnd.nextInt(8) == 0) skull.setCharged(true);
                w.spawnEntity(skull);
            }
            if (age % 10 == 0) w.playSound(null, cx(), at.getY() + 20, cz(), SoundEvents.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 6f, 0.8f);
            return cursor >= total;
        }

        int x0() { return at.getX() & ~15; }
        int z0() { return at.getZ() & ~15; }

        boolean startEating() {
            int top = at.getY();
            for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) top = Math.max(top, Compat.surfaceY(w, x0() + dx, z0() + dz));
            cursor = top + 1;
            return eat();
        }

        /** Chunk eater: removes the target's chunk from the top down, several layers a tick; bedrock stays. */
        boolean eat() {
            int bottom = w.getBottomY();
            int speed = Math.max(1, Math.min(32, Kits.settings().chunkEaterLayersPerTick));
            BlockPos.Mutable m = new BlockPos.Mutable();
            for (int l = 0; l < speed; l++) {
                if (cursor < bottom) return true;
                for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) {
                    m.set(x0() + dx, cursor, z0() + dz);
                    BlockState s = w.getBlockState(m);
                    if (!s.isAir() && !s.isOf(Blocks.BEDROCK)) w.setBlockState(m, Blocks.AIR.getDefaultState(), 2 | 16);
                }
                cursor--;
            }
            w.spawnParticles(ParticleTypes.REVERSE_PORTAL, x0() + 8, cursor + 1, z0() + 8, 60, 5, 0.5, 5, 0.05);
            if (age % 8 == 0) w.playSound(null, x0() + 8, cursor + 1, z0() + 8, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.BLOCKS, 3f, 0.5f);
            return false;
        }
    }
}
