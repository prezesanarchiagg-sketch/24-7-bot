package dev.smpkits;

import dev.smpkits.compat.Compat;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.passive.WolfEntity;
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
 * Orbital strikes: right-click a strike item (or use /strike) and a beam comes down where you are looking,
 * then the payload lands: a TNT shaft (stab), a TNT carpet (nuke), tamed wolves (dog), a chunk removed
 * layer by layer (chunk eater) or withers.
 */
public final class Strikes {
    private Strikes() {}

    public enum Type {
        STAB("stab", "Stab Strike", "blaze_rod", Formatting.GOLD, "Drills a TNT shaft straight down to bedrock"),
        NUKE("nuke", "Nuke Strike", "heart_of_the_sea", Formatting.RED, "Drops rings of TNT from the sky"),
        DOG("dog", "Dog Strike", "bone", Formatting.AQUA, "Drops a pack of tamed wolves that attack the nearest player"),
        CHUNK_EATER("chunk_eater", "Chunk Eater", "echo_shard", Formatting.DARK_PURPLE, "Eats the whole chunk down to bedrock"),
        WITHER("wither", "Wither Strike", "nether_star", Formatting.DARK_GRAY, "Summons withers");

        public final String id, title, item, desc;
        public final Formatting color;

        Type(String id, String title, String item, Formatting color, String desc) {
            this.id = id; this.title = title; this.item = item; this.color = color; this.desc = desc;
        }

        public static Type of(String s) {
            if (s == null) return null;
            for (Type t : values()) if (t.id.equalsIgnoreCase(s.trim()) || t.name().equalsIgnoreCase(s.trim())) return t;
            return null;
        }
    }

    static final String KEY = "smpkits_strike";
    private static final int BEAM_TICKS = 40;
    private static final List<Job> jobs = new ArrayList<>();
    private static final Map<UUID, Long> lastUse = new HashMap<>();
    private static final Random rnd = new Random();

    public static ItemStack stack(Type t, int count) {
        ItemStack st = Compat.stack(t.item, 1);
        st.setCount(Math.max(1, Math.min(count, st.getMaxCount())));
        st.set(net.minecraft.component.DataComponentTypes.CUSTOM_NAME, Text.literal("Orbital " + t.title).formatted(t.color).styled(s -> s.withItalic(false).withBold(true)));
        st.set(net.minecraft.component.DataComponentTypes.LORE, new net.minecraft.component.type.LoreComponent(List.of(
                Text.literal(t.desc).formatted(Formatting.GRAY).styled(s -> s.withItalic(false)),
                Text.literal("Right-click: strike where you look").formatted(Formatting.YELLOW).styled(s -> s.withItalic(false)))));
        st.set(net.minecraft.component.DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        Compat.tag(st, KEY, t.id);
        return st;
    }

    public static Type typeOf(ItemStack st) { return Type.of(Compat.tag(st, KEY)); }

    /** Called when a player right-clicks with an item. Returns true when it was a strike item (the use is then cancelled). */
    public static boolean onUse(ServerPlayerEntity p, ItemStack st) {
        Type t = typeOf(st);
        if (t == null) return false;
        Kits.Settings s = Kits.settings();
        if (!s.strikesEnabled) { p.sendMessage(Text.literal("Orbital strikes are turned off on this server").formatted(Formatting.RED), true); return true; }
        long left = lastUse.getOrDefault(p.getUuid(), 0L) + s.strikeCooldownSeconds * 1000L - System.currentTimeMillis();
        if (left > 0) { p.sendMessage(Text.literal("Orbital cannon reloading: " + (left / 1000 + 1) + "s").formatted(Formatting.RED), true); return true; }
        BlockPos target = aim(p);
        if (target == null) { p.sendMessage(Text.literal("No target: look at a block (up to 320 blocks away)").formatted(Formatting.RED), true); return true; }
        lastUse.put(p.getUuid(), System.currentTimeMillis());
        if (s.strikeItemsUsedUp && !p.isCreative()) st.decrement(1);
        launch(Compat.world(p), p, t, target);
        return true;
    }

    public static BlockPos aim(ServerPlayerEntity p) {
        HitResult hit = p.raycast(320, 1.0f, true);
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        return ((BlockHitResult) hit).getBlockPos();
    }

    public static void launch(ServerWorld w, ServerPlayerEntity owner, Type t, BlockPos target) {
        int x = target.getX(), z = target.getZ();
        int y = Math.max(target.getY(), Compat.surfaceY(w, x, z) - 1);
        BlockPos at = new BlockPos(x, y, z);
        jobs.add(new Job(w, owner == null ? null : owner.getUuid(), t, at));
        SmpKits.LOG.info("Orbital {} strike at {} {} {} by {}", t.id, x, y, z, owner == null ? "command" : owner.getName().getString());
        Text msg = Text.literal("☄ Orbital " + t.title + " locked on " + x + " " + y + " " + z).formatted(t.color);
        if (owner != null) owner.sendMessage(msg, false);
        w.playSound(null, x + 0.5, y + 1, z + 0.5, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 6f, 0.6f);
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

    // ------------------------------------------------------------------------------------------------
    private static final class Job {
        final ServerWorld w;
        final UUID owner;
        final Type type;
        final BlockPos at;
        int age, cursor, step;
        final List<double[]> queue = new ArrayList<>();

        Job(ServerWorld w, UUID owner, Type type, BlockPos at) {
            this.w = w; this.owner = owner; this.type = type; this.at = at;
            cursor = at.getY() + 1;
        }

        double cx() { return at.getX() + 0.5; }
        double cz() { return at.getZ() + 0.5; }

        boolean tick() {
            age++;
            if (age <= BEAM_TICKS) { beam(); return false; }
            if (age == BEAM_TICKS + 1) {
                w.playSound(null, cx(), at.getY() + 1, cz(), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 8f, 0.8f);
                w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, cx(), at.getY() + 1, cz(), 1, 0, 0, 0, 0);
                start();
            }
            return switch (type) {
                case STAB -> stab();
                case NUKE -> nuke();
                case DOG -> dogs();
                case CHUNK_EATER -> eat();
                case WITHER -> withers();
            };
        }

        /** A column of light from the sky that narrows onto the target. */
        void beam() {
            double top = at.getY() + 80, bottom = at.getY() + 1;
            double r = 3.0 * (1 - age / (double) BEAM_TICKS) + 0.3;
            for (double y = bottom; y < top; y += 2.5)
                w.spawnParticles(ParticleTypes.END_ROD, cx(), y, cz(), 1, 0.05, 0.5, 0.05, 0);
            for (int k = 0; k < 16; k++) {
                double a = k * Math.PI / 8 + age * 0.2;
                w.spawnParticles(ParticleTypes.ELECTRIC_SPARK, cx() + Math.cos(a) * r, bottom, cz() + Math.sin(a) * r, 1, 0, 0, 0, 0);
            }
            if (age % 10 == 0) w.playSound(null, cx(), bottom, cz(), SoundEvents.BLOCK_BEACON_AMBIENT, SoundCategory.PLAYERS, 4f, 1.6f);
        }

        void start() {
            if (type == Type.NUKE) {
                int radius = Math.max(4, Math.min(64, Kits.settings().nukeRadius));
                double y = at.getY() + 40;
                queue.add(new double[]{cx(), y, cz()});
                for (double r = 3; r <= radius; r += 3) {
                    int n = (int) Math.round(2 * Math.PI * r / 3);
                    for (int k = 0; k < n; k++) {
                        double a = k * 2 * Math.PI / n + r;
                        queue.add(new double[]{cx() + Math.cos(a) * r, y + rnd.nextDouble() * 6, cz() + Math.sin(a) * r});
                    }
                }
            }
        }

        TntEntity tnt(double x, double y, double z, int fuse) {
            TntEntity t = new TntEntity(w, x, y, z, null);
            t.setFuse(fuse);
            w.spawnEntity(t);
            return t;
        }

        /** Stab: a TNT charge at the bottom of the hole every few ticks until it reaches bedrock. */
        boolean stab() {
            if ((age - BEAM_TICKS) % 6 != 1) return false;
            int bottom = w.getBottomY();
            int y = cursor;
            // Go down through air; water and lava in the shaft are removed, since TNT can't break blocks under water.
            while (y > bottom) {
                BlockState s = w.getBlockState(new BlockPos(at.getX(), y - 1, at.getZ()));
                if (wet(s)) drain(y - 1);
                else if (!s.isAir()) break;
                y--;
            }
            BlockState below = w.getBlockState(new BlockPos(at.getX(), y - 1, at.getZ()));
            if (y <= bottom + 1 || below.isOf(Blocks.BEDROCK) || ++step > 120) {
                SmpKits.LOG.info("Orbital stab at {} {} ended at y={} on {} after {} charges", at.getX(), at.getZ(), y, below.getBlock(), step);
                return true;
            }
            cursor = y;
            tnt(cx(), y, cz(), 2);
            tnt(cx(), y + 0.2, cz(), 3);
            w.spawnParticles(ParticleTypes.END_ROD, cx(), y + 1, cz(), 8, 0.2, 1.5, 0.2, 0.02);
            return false;
        }

        boolean wet(BlockState s) {
            return s.isOf(Blocks.WATER) || s.isOf(Blocks.LAVA) || s.isOf(Blocks.BUBBLE_COLUMN) || s.isOf(Blocks.SEAGRASS)
                    || s.isOf(Blocks.TALL_SEAGRASS) || s.isOf(Blocks.KELP) || s.isOf(Blocks.KELP_PLANT);
        }

        /** Clears fluid in a 5x5 around the shaft at height y. */
        void drain(int y) {
            BlockPos.Mutable m = new BlockPos.Mutable();
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                m.set(at.getX() + dx, y, at.getZ() + dz);
                if (wet(w.getBlockState(m))) w.setBlockState(m, Blocks.AIR.getDefaultState(), 2 | 16);
            }
        }

        /** Nuke: rings of TNT dropped from 40 blocks up, a few per tick to keep the server smooth. */
        boolean nuke() {
            for (int k = 0; k < 14 && !queue.isEmpty(); k++) {
                double[] p = queue.remove(queue.size() - 1);
                tnt(p[0], p[1], p[2], 80 + rnd.nextInt(30));
            }
            return queue.isEmpty();
        }

        /** Dog: tamed wolves drop in around the target and go for the nearest other player. */
        boolean dogs() {
            int total = Math.max(1, Math.min(100, Kits.settings().dogCount));
            if (step >= total) return true;
            ServerPlayerEntity o = owner == null ? null : w.getServer().getPlayerManager().getPlayer(owner);
            for (int k = 0; k < 3 && step < total; k++, step++) {
                WolfEntity wolf = Compat.create(EntityType.WOLF, w);
                if (wolf == null) return true;
                double a = rnd.nextDouble() * Math.PI * 2, r = 1 + rnd.nextDouble() * 4;
                double x = cx() + Math.cos(a) * r, z = cz() + Math.sin(a) * r;
                int y = Compat.surfaceY(w, (int) Math.floor(x), (int) Math.floor(z));
                wolf.refreshPositionAndAngles(x, y, z, rnd.nextFloat() * 360, 0);
                if (o != null) Compat.tame(wolf, o);
                wolf.setCustomName(Text.literal("Orbital Dog").formatted(Formatting.AQUA));
                ServerPlayerEntity prey = null;
                double best = 32 * 32;
                for (ServerPlayerEntity pl : w.getPlayers()) {
                    if (o != null && pl.getUuid().equals(o.getUuid())) continue;
                    if (pl.isSpectator() || pl.isCreative()) continue;
                    double d = pl.squaredDistanceTo(x, y, z);
                    if (d < best) { best = d; prey = pl; }
                }
                if (prey != null) wolf.setTarget(prey);
                w.spawnEntity(wolf);
                w.spawnParticles(ParticleTypes.CLOUD, x, y + 0.5, z, 10, 0.3, 0.3, 0.3, 0.05);
            }
            return false;
        }

        /** Chunk eater: removes the target's chunk, top to bottom, a few layers a tick; bedrock stays. */
        boolean eat() {
            int x0 = at.getX() & ~15, z0 = at.getZ() & ~15;
            if (step == 0) {
                int top = at.getY();
                for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) top = Math.max(top, Compat.surfaceY(w, x0 + dx, z0 + dz));
                cursor = top + 1;
                step = 1;
            }
            int bottom = w.getBottomY();
            int speed = Math.max(1, Math.min(16, Kits.settings().chunkEaterLayersPerTick));
            BlockPos.Mutable m = new BlockPos.Mutable();
            for (int l = 0; l < speed; l++) {
                if (cursor < bottom) return true;
                for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) {
                    m.set(x0 + dx, cursor, z0 + dz);
                    BlockState s = w.getBlockState(m);
                    if (!s.isAir() && !s.isOf(Blocks.BEDROCK)) w.setBlockState(m, Blocks.AIR.getDefaultState(), 2 | 16);
                }
                cursor--;
            }
            w.spawnParticles(ParticleTypes.REVERSE_PORTAL, x0 + 8, cursor + 1, z0 + 8, 60, 5, 0.5, 5, 0.05);
            w.spawnParticles(ParticleTypes.SONIC_BOOM, x0 + 8, cursor + 1, z0 + 8, 1, 0, 0, 0, 0);
            if (age % 8 == 0) w.playSound(null, x0 + 8, cursor + 1, z0 + 8, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.BLOCKS, 3f, 0.5f);
            return false;
        }

        /** Wither: withers appear around the target, with the normal summoning blast. */
        boolean withers() {
            int n = Math.max(1, Math.min(10, Kits.settings().witherCount));
            for (int k = 0; k < n; k++) {
                WitherEntity wither = Compat.create(EntityType.WITHER, w);
                if (wither == null) return true;
                double a = k * 2 * Math.PI / n;
                double r = n == 1 ? 0 : 4;
                wither.refreshPositionAndAngles(cx() + Math.cos(a) * r, at.getY() + 2, cz() + Math.sin(a) * r, 0, 0);
                wither.onSummoned();
                w.spawnEntity(wither);
            }
            w.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, cx(), at.getY() + 2, cz(), 80, 3, 2, 3, 0.05);
            return true;
        }
    }
}
