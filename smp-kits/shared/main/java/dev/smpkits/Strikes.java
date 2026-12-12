package dev.smpkits;

import dev.smpkits.compat.Compat;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.EvokerFangsEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.entity.projectile.SmallFireballEntity;
import net.minecraft.entity.projectile.WitherSkullEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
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
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Orbital strikes as in the Unstable SMP: one-use fishing rods that fire at the block you look at, with no
 * delay. The five classic shots (Nuke, Stab, Dogs, Chunk Eater, Wither Skull Cannon) and 30 custom ones.
 */
public final class Strikes {
    private Strikes() {}

    public enum Type {
        // Classic Unstable SMP shots
        NUKE("nuke", "Nuke", Formatting.RED, true, "Centre charge and 10 rings of TNT from the sky"),
        STAB("stab", "Stab", Formatting.GOLD, true, "10 TNT on every spot down the target: a shaft to bedrock at once"),
        DOG("dog", "Dogs", Formatting.AQUA, true, "A pack of strong wolves tamed to you"),
        CHUNK_EATER("chunk_eater", "Chunk Eater", Formatting.DARK_PURPLE, true, "Eats the whole chunk down to bedrock"),
        WITHER("wither", "Wither Skull Cannon", Formatting.DARK_GRAY, true, "Rains wither skulls that blow through stone"),
        // Custom shots
        SQUARE("square", "Square Shot", Formatting.YELLOW, false, "Eight squares of TNT, one inside the other"),
        RING("ring", "Ring of Fire", Formatting.GOLD, false, "A huge double ring of TNT that leaves an island"),
        CROSS("cross", "Crosshair", Formatting.RED, false, "Two lines of TNT crossing on the target"),
        SPIRAL("spiral", "Spiral", Formatting.LIGHT_PURPLE, false, "Three arms of TNT that spiral out from the target"),
        CARPET("carpet", "Carpet Bomb", Formatting.GOLD, false, "450 TNT falling all over the area for 3 seconds"),
        CLUSTER("cluster", "Cluster Nuke", Formatting.RED, false, "Six small nukes around the target"),
        MEGA_NUKE("mega_nuke", "Mega Nuke", Formatting.DARK_RED, false, "16 rings of TNT: a nuke twice the size"),
        BUNKER_BUSTER("bunker_buster", "Bunker Buster", Formatting.GOLD, false, "Nine stab columns at once: a 7-wide shaft to bedrock"),
        HALO("halo", "Halo", Formatting.WHITE, false, "Rings of TNT that blow up in the air: for people flying"),
        RAILGUN("railgun", "Railgun", Formatting.AQUA, false, "A line of blasts from you to the target"),
        STARFALL("starfall", "Starfall", Formatting.BLUE, false, "25 meteors land around the target"),
        METEOR("meteor", "Meteor", Formatting.DARK_RED, false, "One enormous blast"),
        TNT_RAIN("tnt_rain", "Minecart Rain", Formatting.RED, false, "60 TNT minecarts that blow up when they land"),
        CRYSTAL("crystal", "Crystal Ring", Formatting.LIGHT_PURPLE, false, "A ring of end crystals that all go off"),
        LIGHTNING("lightning", "Thunderstorm", Formatting.YELLOW, false, "50 lightning bolts on the target"),
        FIRESTORM("firestorm", "Firestorm", Formatting.GOLD, false, "Fireballs rain down and set everything alight"),
        LAVA("lava", "Lava Flood", Formatting.GOLD, false, "Lava pours over the target"),
        ANVIL("anvil", "Anvil Rain", Formatting.GRAY, false, "160 anvils fall on the target"),
        ICE_AGE("ice_age", "Ice Age", Formatting.AQUA, false, "Freezes the ground and everyone on it"),
        TSUNAMI("tsunami", "Tsunami", Formatting.BLUE, false, "A wall of water crashes in from all sides"),
        WEB_TRAP("web_trap", "Web Trap", Formatting.WHITE, false, "Fills the area with cobwebs"),
        CAGE("cage", "Obsidian Cage", Formatting.DARK_PURPLE, false, "Locks the target in an obsidian box"),
        SINKHOLE("sinkhole", "Sinkhole", Formatting.DARK_GRAY, false, "A round hole to bedrock opens under the target"),
        BLACKHOLE("blackhole", "Black Hole", Formatting.DARK_PURPLE, false, "Pulls everything in for 5 seconds, then explodes"),
        LEVITATE("levitate", "Sky Launch", Formatting.WHITE, false, "Throws everyone nearby into the sky"),
        CREEPERS("creepers", "Charged Creepers", Formatting.GREEN, false, "Twelve creepers charged by lightning"),
        ZOMBIES("zombies", "Zombie Horde", Formatting.DARK_GREEN, false, "25 strong zombies"),
        VEX("vex", "Vex Swarm", Formatting.GRAY, false, "20 vexes"),
        FANGS("fangs", "Fang Field", Formatting.DARK_GRAY, false, "Rings of evoker fangs snap out from the target"),
        RAVAGER("ravager", "Ravager Drop", Formatting.DARK_GRAY, false, "Four strong ravagers");

        public final String id, title, desc;
        public final Formatting color;
        public final boolean classic;

        Type(String id, String title, Formatting color, boolean classic, String desc) {
            this.id = id; this.title = title; this.color = color; this.classic = classic; this.desc = desc;
        }

        public static Type of(String s) {
            if (s == null) return null;
            String k = s.trim().toLowerCase().replace(' ', '_').replace('-', '_');
            if (k.equals("dogs") || k.equals("wolf") || k.equals("wolves")) return DOG;
            if (k.equals("chunkeater")) return CHUNK_EATER;
            if (k.equals("withercannon") || k.equals("wither_cannon") || k.equals("skull")) return WITHER;
            for (Type t : values()) if (t.id.equals(k) || t.name().equalsIgnoreCase(k)) return t;
            return null;
        }
    }

    static final String KEY = "smpkits_strike";
    private static final List<Job> jobs = new ArrayList<>();
    private static final Random rnd = new Random();

    /** A one-use orbital strike fishing rod with its own 3D model (shown when the client has the mod or the resource pack). */
    public static ItemStack stack(Type t, int count) {
        ItemStack st = Compat.stack("fishing_rod", 1);
        st.set(net.minecraft.component.DataComponentTypes.CUSTOM_NAME, Text.literal(t.title).formatted(t.color).styled(s -> s.withItalic(false).withBold(true)));
        st.set(net.minecraft.component.DataComponentTypes.LORE, new net.minecraft.component.type.LoreComponent(List.of(
                Text.literal(t.classic ? "Orbital Strike Cannon" : "Orbital Strike Cannon · custom").formatted(Formatting.DARK_RED).styled(s -> s.withItalic(false)),
                Text.literal(t.desc).formatted(Formatting.GRAY).styled(s -> s.withItalic(false)),
                Text.literal("Cast at the block you look at · one use").formatted(Formatting.YELLOW).styled(s -> s.withItalic(false)))));
        // No glint: it would wash the model's colours out.
        st.set(net.minecraft.component.DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, false);
        Compat.modelData(st, "smpkits:" + t.id, 9100 + t.ordinal());
        Compat.tag(st, KEY, t.id);
        return st;
    }

    /** Shulker box colour for each strike's box. */
    private static String boxColor(Type t) {
        return switch (t.color) {
            case RED, DARK_RED -> "red";
            case GOLD -> "orange";
            case YELLOW -> "yellow";
            case AQUA -> "light_blue";
            case BLUE -> "blue";
            case DARK_PURPLE -> "purple";
            case LIGHT_PURPLE -> "magenta";
            case GREEN -> "lime";
            case DARK_GREEN -> "green";
            case WHITE -> "white";
            case GRAY -> "light_gray";
            case DARK_GRAY -> "gray";
            default -> "black";
        };
    }

    /** A shulker box filled with 27 rods of one strike. */
    public static ItemStack shulker(Type t) {
        List<ItemStack> rods = new ArrayList<>();
        for (int i = 0; i < 27; i++) rods.add(stack(t, 1));
        ItemStack box = Compat.stack(t == Type.WITHER ? "black_shulker_box" : boxColor(t) + "_shulker_box", 1);
        box.set(net.minecraft.component.DataComponentTypes.CUSTOM_NAME, Text.literal(t.title + " Shulker").formatted(t.color).styled(s -> s.withItalic(false).withBold(true)));
        box.set(net.minecraft.component.DataComponentTypes.CONTAINER, net.minecraft.component.type.ContainerComponent.fromStacks(rods));
        return box;
    }

    public static Type typeOf(ItemStack st) { return Type.of(Compat.tag(st, KEY)); }

    /** Right-click with an item: a strike rod fires instead of casting. Returns true when it was a strike rod. */
    public static boolean onUse(ServerPlayerEntity p, ItemStack st) {
        Type t = typeOf(st);
        if (t == null) return false;
        Kits.Settings s = Kits.settings();
        if (!s.strikesEnabled) { p.sendMessage(Text.literal("Orbital strikes are turned off on this server").formatted(Formatting.RED), true); return true; }
        BlockPos target = aim(p);
        if (target == null) { p.sendMessage(Text.literal("No target: look at a block").formatted(Formatting.RED), true); return true; }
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
        Job j = new Job(w, owner, t, at);
        j.fire();
        if (!j.finished()) jobs.add(j);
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
        final Vec3d ownerEye;
        final Type type;
        final BlockPos at;
        final Kits.Settings s = Kits.settings();
        int age, cursor;
        final List<Object[]> plan = new ArrayList<>();
        BooleanSupplier ticker;

        Job(ServerWorld w, ServerPlayerEntity owner, Type type, BlockPos at) {
            this.w = w; this.owner = owner == null ? null : owner.getUuid(); this.type = type; this.at = at;
            this.ownerEye = owner == null ? null : owner.getEyePos();
        }

        double cx() { return at.getX() + 0.5; }
        double cz() { return at.getZ() + 0.5; }
        int ground(double x, double z) { return Compat.surfaceY(w, (int) Math.floor(x), (int) Math.floor(z)); }
        float tntPower() { return Math.max(1, Math.min(20, s.tntPower)); }

        void later(int ticks, Runnable r) { plan.add(new Object[]{age + Math.max(1, ticks), r}); }

        boolean finished() { return plan.isEmpty() && ticker == null; }

        boolean tick() {
            age++;
            for (int i = 0; i < plan.size(); ) {
                Object[] p = plan.get(i);
                if ((int) p[0] <= age) { plan.remove(i); ((Runnable) p[1]).run(); } else i++;
            }
            if (ticker != null && ticker.getAsBoolean()) ticker = null;
            return finished();
        }

        ServerPlayerEntity ownerPlayer() { return owner == null ? null : w.getServer().getPlayerManager().getPlayer(owner); }

        /** The nearest player who isn't the shooter, for mobs to attack. */
        ServerPlayerEntity prey(double x, double y, double z) {
            ServerPlayerEntity best = null;
            double d0 = 64 * 64;
            for (ServerPlayerEntity pl : w.getPlayers()) {
                if (owner != null && pl.getUuid().equals(owner)) continue;
                if (pl.isSpectator() || pl.isCreative()) continue;
                double d = pl.squaredDistanceTo(x, y, z);
                if (d < d0) { d0 = d; best = pl; }
            }
            return best;
        }

        List<Entity> near(double r) {
            return w.getOtherEntities(null, new Box(cx() - r, at.getY() - r, cz() - r, cx() + r, at.getY() + r, cz() + r), e -> true);
        }

        TntEntity tnt(double x, double y, double z, int fuse, float power) {
            TntEntity t = new TntEntity(w, x, y, z, null);
            t.setVelocity(0, 0, 0);
            t.setFuse(Math.max(1, fuse));
            Boost.mark(t, power);
            w.spawnEntity(t);
            return t;
        }

        /** A TNT dropped from the sky over (x, z) that goes off as it lands. */
        void drop(double x, double z, double height, float power) {
            double y = Math.min(w.getBottomY() + 380, at.getY() + height);
            tnt(x, y, z, fallTicks(Math.max(0, y - ground(x, z))) + 1, power);
        }

        void drop(double x, double z) { drop(x, z, s.nukeHeight, tntPower()); }

        void boom(double x, double y, double z, float power) {
            w.createExplosion(null, x, y, z, power, World.ExplosionSourceType.TNT);
        }

        <T extends MobEntity> T mob(EntityType<T> type, double x, double z, boolean strong) {
            T m = Compat.create(type, w);
            if (m == null) return null;
            int y = ground(x, z);
            m.refreshPositionAndAngles(x, y, z, rnd.nextFloat() * 360, 0);
            if (strong) {
                m.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 20 * 60 * 10, 1));
                m.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20 * 60 * 10, 0));
                m.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 60 * 10, 0));
            }
            ServerPlayerEntity prey = prey(x, y, z);
            if (prey != null) m.setTarget(prey);
            w.spawnEntity(m);
            return m;
        }

        double[] around(double rMin, double rMax) {
            double a = rnd.nextDouble() * Math.PI * 2, r = rMin + Math.sqrt(rnd.nextDouble()) * (rMax - rMin);
            return new double[]{cx() + Math.cos(a) * r, cz() + Math.sin(a) * r};
        }

        void ring(double r, double spacing, java.util.function.BiConsumer<Double, Double> at) {
            int n = Math.max(1, (int) Math.round(2 * Math.PI * r / spacing));
            for (int k = 0; k < n; k++) {
                double a = k * 2 * Math.PI / n + r * 0.37;
                at.accept(cx() + Math.cos(a) * r, cz() + Math.sin(a) * r);
            }
        }

        void fire() {
            switch (type) {
                case NUKE -> nuke(s.nukeRings, s.nukeRingGap, 2.5);
                case STAB -> stabColumn(at.getX(), at.getZ(), Math.max(1, Math.min(32, s.stabTntPerSpot)), tntPower(), 2);
                case DOG -> dogs();
                case CHUNK_EATER -> chunkEater();
                case WITHER -> skulls();
                case SQUARE -> {
                    for (int h = 4; h <= 32; h += 4)
                        for (double t = -h; t < h; t += 2.5) {
                            drop(cx() + t, cz() - h); drop(cx() + h, cz() + t);
                            drop(cx() - t, cz() + h); drop(cx() - h, cz() - t);
                        }
                }
                case RING -> { ring(28, 2, this::drop); ring(25.5, 2, this::drop); }
                case CROSS -> {
                    drop(cx(), cz());
                    for (double d = 2; d <= 44; d += 2)
                        for (int side = -1; side <= 1; side += 2) {
                            drop(cx() + d, cz() + side); drop(cx() - d, cz() + side);
                            drop(cx() + side, cz() + d); drop(cx() + side, cz() - d);
                        }
                }
                case SPIRAL -> {
                    for (int arm = 0; arm < 3; arm++)
                        for (double th = 0; th < 4 * Math.PI; th += 0.18) {
                            double r = 2 + th * 2.0, a = th + arm * 2 * Math.PI / 3;
                            double x = cx() + Math.cos(a) * r, z = cz() + Math.sin(a) * r;
                            later((int) (th * 4), () -> drop(x, z, 30, tntPower()));
                        }
                }
                case CARPET -> {
                    for (int k = 0; k < 450; k++) {
                        double[] p = around(0, 32);
                        later(rnd.nextInt(60), () -> drop(p[0], p[1], 40 + rnd.nextInt(20), tntPower()));
                    }
                }
                case CLUSTER -> {
                    for (int k = 0; k < 6; k++) {
                        double a = k * Math.PI / 3 + rnd.nextDouble() * 0.4, r = 14 + rnd.nextDouble() * 12;
                        double ox = Math.cos(a) * r, oz = Math.sin(a) * r;
                        for (int c = 0; c < 6; c++) drop(cx() + ox, cz() + oz, s.nukeHeight + c * 0.6, tntPower());
                        for (int rr = 1; rr <= 3; rr++) {
                            double rad = rr * 3.5;
                            int n = (int) Math.round(2 * Math.PI * rad / 2.5);
                            for (int i = 0; i < n; i++) {
                                double b = i * 2 * Math.PI / n;
                                drop(cx() + ox + Math.cos(b) * rad, cz() + oz + Math.sin(b) * rad);
                            }
                        }
                    }
                }
                case MEGA_NUKE -> nuke(16, 4.5, 3.2);
                case BUNKER_BUSTER -> {
                    for (int dx = -2; dx <= 2; dx += 2) for (int dz = -2; dz <= 2; dz += 2)
                        stabColumn(at.getX() + dx, at.getZ() + dz, 1, tntPower() + 2, 3);
                }
                case HALO -> {
                    double y = at.getY() + 20;
                    for (double r : new double[]{6, 10, 14}) ring(r, 2, (x, z) -> tnt(x, y + rnd.nextDouble() * 2, z, 10 + rnd.nextInt(4), tntPower()));
                }
                case RAILGUN -> {
                    Vec3d from = ownerEye != null ? ownerEye : new Vec3d(cx(), at.getY() + 60, cz());
                    Vec3d to = new Vec3d(cx(), at.getY() + 0.5, cz());
                    double len = from.distanceTo(to);
                    Vec3d dir = to.subtract(from).normalize();
                    for (double d = 6; d <= len; d += 3) {
                        Vec3d p = from.add(dir.multiply(d));
                        later((int) (d / 6) + 1, () -> {
                            w.spawnParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 12, 0.3, 0.3, 0.3, 0.05);
                            boom(p.x, p.y, p.z, tntPower());
                        });
                    }
                    later((int) (len / 6) + 2, () -> boom(to.x, to.y, to.z, tntPower() * 2));
                }
                case STARFALL -> {
                    for (int k = 0; k < 25; k++) {
                        double[] p = around(0, 40);
                        later(k * 5 + rnd.nextInt(5), () -> drop(p[0], p[1], 70, Math.max(6, tntPower() + 4)));
                    }
                }
                case METEOR -> {
                    drop(cx(), cz(), 90, Math.max(8, Math.min(40, s.meteorPower)));
                    ticker = () -> {
                        w.spawnParticles(ParticleTypes.LAVA, cx(), at.getY() + 90 - age * 1.1, cz(), 6, 0.5, 0.5, 0.5, 0);
                        w.spawnParticles(ParticleTypes.LARGE_SMOKE, cx(), at.getY() + 92 - age * 1.1, cz(), 6, 0.6, 1, 0.6, 0.01);
                        return age > 80;
                    };
                }
                case TNT_RAIN -> {
                    for (int k = 0; k < 60; k++) {
                        double[] p = around(0, 16);
                        later(rnd.nextInt(30), () -> {
                            Entity cart = Compat.create(EntityType.TNT_MINECART, w);
                            if (cart == null) return;
                            cart.refreshPositionAndAngles(p[0], at.getY() + 40 + rnd.nextInt(10), p[1], 0, 0);
                            w.spawnEntity(cart);
                        });
                    }
                }
                case CRYSTAL -> {
                    List<Entity> crystals = new ArrayList<>();
                    ring(9, 2.8, (x, z) -> {
                        EndCrystalEntity c = Compat.create(EntityType.END_CRYSTAL, w);
                        if (c == null) return;
                        c.refreshPositionAndAngles(x, ground(x, z), z, 0, 0);
                        c.setShowBottom(false);
                        w.spawnEntity(c);
                        crystals.add(c);
                    });
                    later(40, () -> {
                        for (Entity c : crystals) {
                            if (c.isRemoved()) continue;
                            double x = c.getX(), y = c.getY(), z = c.getZ();
                            c.discard();
                            boom(x, y, z, 8);
                        }
                    });
                }
                case LIGHTNING -> {
                    for (int k = 0; k < 50; k++) {
                        double[] p = around(0, 14);
                        later(k * 2, () -> {
                            LightningEntity l = Compat.create(EntityType.LIGHTNING_BOLT, w);
                            if (l == null) return;
                            l.refreshPositionAndAngles(p[0], ground(p[0], p[1]), p[1], 0, 0);
                            w.spawnEntity(l);
                        });
                    }
                }
                case FIRESTORM -> ticker = () -> {
                    for (int k = 0; k < 6; k++) {
                        double[] p = around(0, 16);
                        SmallFireballEntity f = Compat.create(EntityType.SMALL_FIREBALL, w);
                        if (f == null) return true;
                        f.refreshPositionAndAngles(p[0], at.getY() + 30 + rnd.nextInt(6), p[1], 0, 90);
                        f.setVelocity(0, -1.2, 0);
                        w.spawnEntity(f);
                    }
                    if (age % 20 == 0) boom(cx() + rnd.nextInt(17) - 8, at.getY() + 1, cz() + rnd.nextInt(17) - 8, 3);
                    return age >= 80;
                };
                case LAVA -> disc(6, (x, z, y) -> w.setBlockState(new BlockPos(x, y + 1, z), Blocks.LAVA.getDefaultState(), 3));
                case ANVIL -> {
                    for (int k = 0; k < 160; k++) {
                        double[] p = around(0, 9);
                        later(rnd.nextInt(40), () -> {
                            BlockPos pos = BlockPos.ofFloored(p[0], at.getY() + 30 + rnd.nextInt(8), p[1]);
                            if (!w.getBlockState(pos).isAir()) return;
                            FallingBlockEntity f = FallingBlockEntity.spawnFromBlock(w, pos, Blocks.ANVIL.getDefaultState());
                            f.setHurtEntities(4.0f, 60);
                        });
                    }
                }
                case ICE_AGE -> {
                    disc(20, (x, z, y) -> {
                        BlockPos top = new BlockPos(x, y, z);
                        BlockState b = w.getBlockState(top);
                        if (b.isOf(Blocks.WATER)) w.setBlockState(top, Blocks.ICE.getDefaultState(), 3);
                        else if (b.isOf(Blocks.LAVA)) w.setBlockState(top, Blocks.OBSIDIAN.getDefaultState(), 3);
                        else if (!b.isAir()) {
                            w.setBlockState(top, (rnd.nextInt(4) == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).getDefaultState(), 3);
                            if (w.getBlockState(top.up()).isAir()) w.setBlockState(top.up(), Blocks.SNOW.getDefaultState(), 3);
                        }
                    });
                    for (Entity e : near(25))
                        if (e instanceof LivingEntity le && !e.getUuid().equals(owner)) {
                            le.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 200, 3));
                            le.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE, 200, 2));
                            le.setFrozenTicks(400);
                        }
                    w.spawnParticles(ParticleTypes.SNOWFLAKE, cx(), at.getY() + 3, cz(), 400, 12, 3, 12, 0.05);
                }
                case TSUNAMI -> {
                    ring(14, 1, (x, z) -> {
                        int g = ground(x, z);
                        for (int dy = 0; dy < 5; dy++) {
                            BlockPos p = BlockPos.ofFloored(x, g + dy, z);
                            if (w.getBlockState(p).isAir()) w.setBlockState(p, Blocks.WATER.getDefaultState(), 3);
                        }
                    });
                }
                case WEB_TRAP -> disc(7, (x, z, y) -> {
                    for (int dy = 1; dy <= 3; dy++) {
                        BlockPos p = new BlockPos(x, y + dy, z);
                        if (rnd.nextInt(10) < 7 && w.getBlockState(p).isAir()) w.setBlockState(p, Blocks.COBWEB.getDefaultState(), 3);
                    }
                });
                case CAGE -> {
                    ServerPlayerEntity victim = prey(cx(), at.getY(), cz());
                    BlockPos c = victim != null && victim.squaredDistanceTo(cx(), at.getY(), cz()) < 12 * 12 ? victim.getBlockPos() : at.up();
                    for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = -1; dy <= 5; dy++) {
                        boolean shell = Math.abs(dx) == 3 || Math.abs(dz) == 3 || dy == -1 || dy == 5;
                        BlockPos p = c.add(dx, dy, dz);
                        if (shell) w.setBlockState(p, Blocks.OBSIDIAN.getDefaultState(), 3);
                        else if (!w.getBlockState(p).isAir()) w.setBlockState(p, Blocks.AIR.getDefaultState(), 3);
                    }
                }
                case SINKHOLE -> {
                    cursor = at.getY() + 3;
                    ticker = () -> eatDisc(8, 6);
                }
                case BLACKHOLE -> ticker = () -> {
                    Vec3d c = new Vec3d(cx(), at.getY() + 3, cz());
                    for (Entity e : near(32)) {
                        if (e.getUuid().equals(owner)) continue;
                        Vec3d d = c.subtract(e.getX(), e.getY(), e.getZ());
                        double len = Math.max(1, d.length());
                        e.setVelocity(e.getVelocity().multiply(0.6).add(d.multiply(0.9 / len)));
                        Compat.syncVelocity(e);
                    }
                    w.spawnParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z, 80, 6, 3, 6, 0.4);
                    w.spawnParticles(ParticleTypes.SQUID_INK, c.x, c.y, c.z, 20, 0.6, 0.6, 0.6, 0.02);
                    if (age % 10 == 0) w.playSound(null, c.x, c.y, c.z, SoundEvents.BLOCK_PORTAL_TRAVEL, SoundCategory.HOSTILE, 0.6f, 0.5f);
                    if (age >= 100) { boom(c.x, c.y, c.z, 14); return true; }
                    return false;
                };
                case LEVITATE -> {
                    for (Entity e : near(20)) {
                        if (e.getUuid().equals(owner)) continue;
                        e.addVelocity(0, 2.5, 0);
                        Compat.syncVelocity(e);
                        if (e instanceof LivingEntity le) le.addStatusEffect(new StatusEffectInstance(StatusEffects.LEVITATION, 60, 6));
                    }
                    w.spawnParticles(ParticleTypes.CLOUD, cx(), at.getY() + 1, cz(), 200, 8, 1, 8, 0.4);
                }
                case CREEPERS -> {
                    for (int k = 0; k < 12; k++) {
                        double[] p = around(1, 7);
                        var c = mob(EntityType.CREEPER, p[0], p[1], false);
                        if (c == null) continue;
                        LightningEntity l = Compat.create(EntityType.LIGHTNING_BOLT, w);
                        if (l != null) { l.refreshPositionAndAngles(c.getX(), c.getY(), c.getZ(), 0, 0); w.spawnEntity(l); }
                    }
                }
                case ZOMBIES -> {
                    for (int k = 0; k < 25; k++) {
                        double[] p = around(1, 8);
                        var z = mob(EntityType.ZOMBIE, p[0], p[1], true);
                        if (z != null) { z.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET)); z.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD)); }
                    }
                }
                case VEX -> { for (int k = 0; k < 20; k++) { double[] p = around(0, 5); mob(EntityType.VEX, p[0], p[1], false); } }
                case FANGS -> {
                    LivingEntity o = ownerPlayer();
                    for (int r = 1; r <= 6; r++) {
                        int rr = r;
                        ring(r * 1.8, 1.3, (x, z) -> w.spawnEntity(new EvokerFangsEntity(w, x, ground(x, z), z, rnd.nextFloat() * 6.28f, rr * 4, o)));
                    }
                }
                case RAVAGER -> { for (int k = 0; k < 4; k++) { double[] p = around(2, 6); mob(EntityType.RAVAGER, p[0], p[1], true); } }
            }
        }

        /** Runs f on the top block of every column in a disc around the target. */
        void disc(int r, ColumnAction f) {
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                int x = at.getX() + dx, z = at.getZ() + dz;
                f.run(x, z, Compat.surfaceY(w, x, z) - 1);
            }
        }

        void nuke(int rings, double gap, double spacing) {
            rings = Math.max(1, Math.min(24, rings));
            gap = Math.max(2, Math.min(10, gap));
            int n = 0;
            for (int k = 0; k < 16; k++, n++) drop(cx(), cz(), s.nukeHeight + k * 0.6, tntPower());
            for (int r = 1; r <= rings; r++) {
                double rad = r * gap;
                int count = (int) Math.round(2 * Math.PI * rad / spacing);
                for (int k = 0; k < count; k++, n++) {
                    double a = k * 2 * Math.PI / count;
                    drop(cx() + Math.cos(a) * rad, cz() + Math.sin(a) * rad);
                }
            }
            SmpKits.LOG.info("Orbital {}: {} TNT", type.id, n);
        }

        /** A column of TNT from the surface to bedrock, perSpot TNT every two blocks, all going off within a moment. */
        void stabColumn(int x, int z, int perSpot, float power, int drainR) {
            int bottom = w.getBottomY();
            int top = Compat.surfaceY(w, x, z);
            // Water and lava stop TNT breaking blocks, so the shaft is drained first.
            BlockPos.Mutable m = new BlockPos.Mutable();
            for (int y = top + 1; y > bottom; y--)
                for (int dx = -drainR; dx <= drainR; dx++) for (int dz = -drainR; dz <= drainR; dz++) {
                    m.set(x + dx, y, z + dz);
                    if (wet(w.getBlockState(m))) w.setBlockState(m, Blocks.AIR.getDefaultState(), 2 | 16);
                }
            int n = 0;
            for (int y = top + 1; y > bottom; y -= 2) {
                int fuse = 1 + (top + 1 - y) / 24;
                for (int k = 0; k < perSpot; k++, n++) tnt(x + 0.5, y, z + 0.5, fuse, power);
            }
            for (int k = 1; k <= 6; k++) tnt(x + 0.5, top + 6 + k * 3, z + 0.5, 3 + k, power);
            SmpKits.LOG.info("Orbital {}: {} TNT in the column at {} {}, y={} to {}", type.id, n, x, z, top + 1, bottom + 1);
        }

        boolean wet(BlockState b) {
            return b.isOf(Blocks.WATER) || b.isOf(Blocks.LAVA) || b.isOf(Blocks.BUBBLE_COLUMN) || b.isOf(Blocks.SEAGRASS)
                    || b.isOf(Blocks.TALL_SEAGRASS) || b.isOf(Blocks.KELP) || b.isOf(Blocks.KELP_PLANT);
        }

        void dogs() {
            int total = Math.max(1, Math.min(200, s.dogCount));
            ServerPlayerEntity o = ownerPlayer();
            for (int k = 0; k < total; k++) {
                double[] p = around(1, 6);
                WolfEntity wolf = Compat.create(EntityType.WOLF, w);
                if (wolf == null) return;
                wolf.refreshPositionAndAngles(p[0], ground(p[0], p[1]), p[1], rnd.nextFloat() * 360, 0);
                if (o != null) Compat.tame(wolf, o);
                wolf.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 20 * 60 * 10, 2));
                wolf.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 20 * 60 * 10, 1));
                wolf.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 60 * 10, 1));
                ServerPlayerEntity prey = prey(p[0], at.getY(), p[1]);
                if (prey != null) wolf.setTarget(prey);
                w.spawnEntity(wolf);
            }
            w.spawnParticles(ParticleTypes.CLOUD, cx(), at.getY() + 1.5, cz(), 80, 3, 0.5, 3, 0.05);
        }

        void skulls() {
            int total = Math.max(1, Math.min(2000, s.witherSkulls));
            int perTick = Math.max(1, total / 60);
            float power = Math.max(1, Math.min(10, s.witherSkullPower));
            ticker = () -> {
                ServerPlayerEntity o = ownerPlayer();
                for (int k = 0; k < perTick && cursor < total; k++, cursor++) {
                    double[] p = around(0, 7);
                    WitherSkullEntity skull = Compat.create(EntityType.WITHER_SKULL, w);
                    if (skull == null) return true;
                    skull.refreshPositionAndAngles(p[0], at.getY() + 30 + rnd.nextDouble() * 6, p[1], 0, 90);
                    skull.setVelocity((rnd.nextDouble() - 0.5) * 0.2, -1.6, (rnd.nextDouble() - 0.5) * 0.2);
                    if (o != null) skull.setOwner(o);
                    if (rnd.nextInt(8) == 0) skull.setCharged(true);
                    Boost.mark(skull, power);
                    w.spawnEntity(skull);
                }
                if (age % 10 == 0) w.playSound(null, cx(), at.getY() + 20, cz(), SoundEvents.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 6f, 0.8f);
                return cursor >= total;
            };
        }

        void chunkEater() {
            int x0 = at.getX() & ~15, z0 = at.getZ() & ~15;
            int top = at.getY();
            for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) top = Math.max(top, Compat.surfaceY(w, x0 + dx, z0 + dz));
            cursor = top + 1;
            int speed = Math.max(1, Math.min(32, s.chunkEaterLayersPerTick));
            ticker = () -> {
                BlockPos.Mutable m = new BlockPos.Mutable();
                for (int l = 0; l < speed; l++) {
                    if (cursor < w.getBottomY()) return true;
                    for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) clear(m.set(x0 + dx, cursor, z0 + dz));
                    cursor--;
                }
                w.spawnParticles(ParticleTypes.REVERSE_PORTAL, x0 + 8, cursor + 1, z0 + 8, 60, 5, 0.5, 5, 0.05);
                if (age % 8 == 0) w.playSound(null, x0 + 8, cursor + 1, z0 + 8, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.BLOCKS, 3f, 0.5f);
                return false;
            };
        }

        boolean eatDisc(int r, int speed) {
            BlockPos.Mutable m = new BlockPos.Mutable();
            for (int l = 0; l < speed; l++) {
                if (cursor < w.getBottomY()) return true;
                for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++)
                    if (dx * dx + dz * dz <= r * r) clear(m.set(at.getX() + dx, cursor, at.getZ() + dz));
                cursor--;
            }
            w.spawnParticles(ParticleTypes.LARGE_SMOKE, cx(), cursor + 1, cz(), 40, r / 2.0, 0.5, r / 2.0, 0.02);
            return false;
        }

        void clear(BlockPos p) {
            BlockState b = w.getBlockState(p);
            if (!b.isAir() && !b.isOf(Blocks.BEDROCK)) w.setBlockState(p, Blocks.AIR.getDefaultState(), 2 | 16);
        }
    }

    @FunctionalInterface
    private interface ColumnAction { void run(int x, int z, int topY); }
}
