package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.compat.Compat;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.type.FireworkExplosionComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.DyeColor;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * 32 toys to play with: launchers, wands and silly gadgets. Everything they make (sheep, TNT, anvils, bees…) exists
 * only on your screen: nobody else sees it, it breaks nothing and hurts nobody.
 */
public final class Toys {
    public record Toy(String id, String name, String about, Item icon, int color, int cooldown, boolean hold, Consumer<MinecraftClient> fire) {}

    /** Something flying: moved by us every tick (fake entities don't move on their own). */
    static final class Shot {
        Entity e;
        double x, y, z, vx, vy, vz, grav = 0.05, bounce;
        float yaw, spin;
        int age, life = 120, bounces, stay = -1;
        Consumer<Shot> hit, trail, landed;
        boolean dead, faceMotion = true;
    }

    private interface Step { boolean tick(int age); }

    private record Running(Step step, int[] age) {}

    private static final Random R = new Random();
    private static final List<Shot> shots = new ArrayList<>();
    private static final List<Running> running = new ArrayList<>();
    private static final int[] RAINBOW = {0xFF5252, 0xFFAB40, 0xFFEB3B, 0x69F0AE, 0x40C4FF, 0x7C4DFF, 0xFF4081};
    private static int cool;
    private static World lastWorld;

    public static final List<Toy> ALL = List.of(
            new Toy("sheep", "Sheep Launcher", "Fire colourful sheep. Baa!", Items.WHITE_WOOL, 0xFFF5F5F5, 8, false, Toys::sheep),
            new Toy("tnt", "TNT Launcher", "Lob TNT that goes boom (harmless)", Items.TNT, 0xFFE53935, 12, false, Toys::tnt),
            new Toy("chicken", "Chicken Cannon", "Feathers everywhere", Items.FEATHER, 0xFFFFF8E1, 6, false, Toys::chicken),
            new Toy("pig", "Pig Rocket", "A pig blasts off into fireworks", Items.PORKCHOP, 0xFFF48FB1, 20, false, Toys::pig),
            new Toy("cow", "Cow Catapult", "A cow flies in a big arc", Items.LEATHER, 0xFF6D4C41, 12, false, Toys::cow),
            new Toy("creeper", "Creeper Bomb", "It lands, hisses, then…", Items.GUNPOWDER, 0xFF4CAF50, 20, false, Toys::creeper),
            new Toy("anvil", "Anvil Drop", "An anvil falls where you look", Items.ANVIL, 0xFF616161, 14, false, Toys::anvil),
            new Toy("firework", "Firework Gun", "Shoot your own fireworks show", Items.FIREWORK_ROCKET, 0xFFFF4081, 6, false, Toys::firework),
            new Toy("lightning", "Lightning Wand", "Strike lightning where you look", Items.LIGHTNING_ROD, 0xFFFFEB3B, 14, false, Toys::lightning),
            new Toy("snowball", "Snowball Minigun", "Hold the key: snowball storm", Items.SNOWBALL, 0xFFE3F2FD, 2, true, Toys::snowball),
            new Toy("egg", "Egg Blaster", "Some eggs hatch a chick", Items.EGG, 0xFFFFE0B2, 4, true, Toys::egg),
            new Toy("slime", "Slime Bouncer", "A slime that bounces and bounces", Items.SLIME_BALL, 0xFF7CB342, 12, false, Toys::slime),
            new Toy("meteor", "Meteor Staff", "Call a flaming meteor down", Items.MAGMA_BLOCK, 0xFFFF6D00, 24, false, Toys::meteor),
            new Toy("confetti", "Confetti Popper", "Pop! Colourful confetti", Items.PINK_DYE, 0xFFFF80AB, 8, false, Toys::confetti),
            new Toy("laser", "Rainbow Laser", "Hold the key: a rainbow beam", Items.AMETHYST_SHARD, 0xFFB388FF, 1, true, Toys::laser),
            new Toy("diamonds", "Diamond Rain", "It's raining diamonds (fake ones)", Items.DIAMOND, 0xFF4DD0E1, 40, false, Toys::diamonds),
            new Toy("cake", "Cake Thrower", "Splat a cake on anything", Items.CAKE, 0xFFFFCCBC, 10, false, Toys::cake),
            new Toy("pumpkin", "Pumpkin Bomb", "A spooky glowing pumpkin boom", Items.JACK_O_LANTERN, 0xFFFF9800, 12, false, Toys::pumpkin),
            new Toy("horn", "Party Horn", "Toot! Notes fly out", Items.GOAT_HORN, 0xFFBCAAA4, 20, false, Toys::horn),
            new Toy("blackhole", "Black Hole", "Pulls everything in… then pops", Items.ENDER_EYE, 0xFF311B92, 60, false, Toys::blackHole),
            new Toy("pearls", "Pearl Fountain", "Ender pearls burst out of the ground", Items.ENDER_PEARL, 0xFF00897B, 30, false, Toys::pearls),
            new Toy("fish", "Fish Cannon", "Floppy fish", Items.COD, 0xFF90A4AE, 6, false, Toys::fish),
            new Toy("bees", "Bee Swarm", "Bees buzz around where you look", Items.HONEYCOMB, 0xFFFFC107, 60, false, Toys::bees),
            new Toy("frog", "Frog Launcher", "Boing boing boing", Items.LILY_PAD, 0xFF8BC34A, 10, false, Toys::frog),
            new Toy("axolotl", "Axolotl Toss", "A pink axolotl flies by", Items.AXOLOTL_BUCKET, 0xFFF8BBD0, 10, false, Toys::axolotl),
            new Toy("parrots", "Parrot Party", "Parrots dance around your head", Items.COOKIE, 0xFF43A047, 60, false, Toys::parrots),
            new Toy("golem", "Golem Drop", "An iron golem lands. Thud.", Items.IRON_BLOCK, 0xFFBDBDBD, 30, false, Toys::golem),
            new Toy("skull", "Skull Blaster", "Shoot wither skulls", Items.WITHER_SKELETON_SKULL, 0xFF424242, 10, false, Toys::skull),
            new Toy("ball", "Bouncy Ball", "Bounces off everything", Items.SLIME_BALL, 0xFF66BB6A, 6, false, Toys::ball),
            new Toy("gold", "Gold Fountain", "Gold sprays out of the ground", Items.GOLD_INGOT, 0xFFFFD54F, 40, false, Toys::gold),
            new Toy("totem", "Totem Pop", "The totem effect, without dying", Items.TOTEM_OF_UNDYING, 0xFFFFEE58, 40, false, Toys::totem),
            new Toy("fireball", "Fireball", "Throw a fireball", Items.FIRE_CHARGE, 0xFFFF5722, 10, false, Toys::fireball));

    private Toys() {}

    private static boolean useDown;

    /** Right-clicks with a toy item fire the toy instead of placing or throwing the real item. */
    public static void init() {
        Compat.blockToyUse((p, hand) -> byId(Compat.toyId(p.getStackInHand(hand))) != null);
    }

    static Toy byId(String id) {
        if (id == null || id.isEmpty()) return null;
        for (Toy t : ALL) if (t.id().equals(id)) return t;
        return null;
    }

    /** The toy item in your main hand (or off hand), if any. */
    public static Toy held(MinecraftClient mc) {
        if (mc.player == null) return null;
        Toy t = byId(Compat.toyId(mc.player.getMainHandStack()));
        return t != null ? t : byId(Compat.toyId(mc.player.getOffHandStack()));
    }

    /** Puts a toy item in your inventory: in singleplayer, or in creative mode on a server. */
    public static void giveItem(MinecraftClient mc, Toy t) {
        if (mc.player == null || t == null) return;
        ItemStack st = Compat.toyStack(t.icon(), t.id(), t.name(), t.about(), t.color());
        if (mc.getServer() != null) {
            java.util.UUID id = mc.player.getUuid();
            mc.getServer().execute(() -> {
                var sp = mc.getServer().getPlayerManager().getPlayer(id);
                if (sp != null && !sp.giveItemStack(st.copy())) sp.dropItem(st.copy(), false);
            });
            ClientPhone.toast("info", "Toys", t.name() + " is in your inventory. Hold it and right-click!");
        } else if (mc.player.isCreative() && mc.interactionManager != null) {
            var inv = mc.player.getInventory();
            int slot = -1;
            for (int i = 0; i < 9 && slot < 0; i++) if (inv.getStack(i).isEmpty()) slot = i;
            for (int i = 9; i < 36 && slot < 0; i++) if (inv.getStack(i).isEmpty()) slot = i;
            if (slot < 0) { ClientPhone.toast("info", "Toys", "Your inventory is full"); return; }
            inv.setStack(slot, st);
            mc.interactionManager.clickCreativeStack(st, slot < 9 ? 36 + slot : slot);
            ClientPhone.toast("info", "Toys", t.name() + " is in your inventory. Hold it and right-click!");
        } else {
            ClientPhone.toast("info", "Toys", "Toy items work in singleplayer or creative. Here, use the "
                    + PocketPhoneClient.toyKey.getBoundKeyLocalizedText().getString() + " key.");
        }
    }

    /** Developer preview only. */
    static void debugFire(int i) { ALL.get(i).fire().accept(MinecraftClient.getInstance()); }

    public static Toy current() {
        int i = Settings.get().toy;
        return i >= 0 && i < ALL.size() ? ALL.get(i) : null;
    }

    // ------------------------------------------------------------------ tick

    public static void tick(MinecraftClient mc) {
        if (mc.world != lastWorld) { shots.clear(); running.clear(); lastWorld = mc.world; }
        if (mc.player == null || mc.world == null) return;
        if (mc.isPaused()) return;
        if (cool > 0) cool--;
        Toy t = current();
        var key = PocketPhoneClient.toyKey;
        boolean pressed = false;
        while (key.wasPressed()) pressed = true;
        if (mc.currentScreen == null && (pressed || (t != null && t.hold() && key.isPressed()))) {
            if (t == null) {
                if (pressed) ClientPhone.toast("info", "Toys", "Pick a toy in the Toys app first");
            } else if (cool == 0) {
                cool = t.cooldown();
                try { t.fire().accept(mc); } catch (RuntimeException e) { PocketPhone.LOG.warn("Toy {} failed", t.id(), e); }
            }
        }
        // toy items: hold one and right-click (the game never sees the click, see init)
        Toy h = held(mc);
        boolean use = mc.options.useKey.isPressed();
        if (h != null && mc.currentScreen == null && use && (!useDown || h.hold()) && cool == 0) {
            cool = h.cooldown();
            try { h.fire().accept(mc); } catch (RuntimeException e) { PocketPhone.LOG.warn("Toy {} failed", h.id(), e); }
        }
        useDown = use && mc.currentScreen == null;
        // copies: effects may add new shots or effects while they run
        for (Running r : new ArrayList<>(running)) if (!r.step().tick(r.age()[0]++)) running.remove(r);
        for (Shot s : new ArrayList<>(shots)) {
            move(mc, s);
            if (s.dead) { Compat.removeFake(s.e); shots.remove(s); }
        }
    }

    private static void move(MinecraftClient mc, Shot s) {
        s.age++;
        if (s.e != null && s.e.isRemoved()) { s.dead = true; return; }
        if (s.stay >= 0) {
            // landed and sitting there for a moment
            if (s.landed != null) s.landed.accept(s);
            if (--s.stay < 0 || s.age > s.life + 200) s.dead = true;
            place(s);
            return;
        }
        if (s.age > s.life) { if (s.hit != null) s.hit.accept(s); if (s.stay < 0) s.dead = true; return; }
        s.vy -= s.grav;
        double nx = s.x + s.vx, ny = s.y + s.vy, nz = s.z + s.vz;
        if (solid(mc.world, nx, ny, nz)) {
            if (s.bounces > 0) {
                s.bounces--;
                // bounce off whichever side we hit
                if (solid(mc.world, s.x, ny, s.z)) s.vy = -s.vy * s.bounce;
                if (solid(mc.world, nx, s.y, s.z)) s.vx = -s.vx * s.bounce;
                if (solid(mc.world, s.x, s.y, nz)) s.vz = -s.vz * s.bounce;
                s.vx *= 0.85; s.vz *= 0.85;
                if (s.trail != null) s.trail.accept(s);
                if (s.landed != null) s.landed.accept(s);
                place(s);
                return;
            }
            // stop just in front of the block
            for (int i = 0; i < 6 && !solid(mc.world, s.x + s.vx * 0.5, s.y + s.vy * 0.5, s.z + s.vz * 0.5); i++) {
                s.x += s.vx * 0.5; s.y += s.vy * 0.5; s.z += s.vz * 0.5;
                s.vx *= 0.5; s.vy *= 0.5; s.vz *= 0.5;
            }
            s.y = Math.floor(s.y) + (solid(mc.world, s.x, s.y - 0.1, s.z) ? 0 : 0);
            if (s.hit != null) s.hit.accept(s);
            if (s.stay < 0) s.dead = true;
            place(s);
            return;
        }
        s.x = nx; s.y = ny; s.z = nz;
        s.yaw += s.spin;
        if (s.trail != null) s.trail.accept(s);
        place(s);
    }

    private static void place(Shot s) {
        if (s.e == null) return;
        s.e.setPosition(s.x, s.y, s.z);
        s.e.setVelocity(0, 0, 0);
        float yaw = s.faceMotion && s.spin == 0 && (Math.abs(s.vx) + Math.abs(s.vz)) > 0.01 ? (float) Math.toDegrees(Math.atan2(-s.vx, s.vz)) : s.yaw;
        s.e.setYaw(yaw);
        if (s.e instanceof LivingEntity le) { le.setBodyYaw(yaw); le.setHeadYaw(yaw); }
    }

    private static boolean solid(World w, double x, double y, double z) {
        BlockPos p = BlockPos.ofFloored(x, y, z);
        if (y < w.getBottomY()) return true;
        BlockState st = w.getBlockState(p);
        return !st.getCollisionShape(w, p).isEmpty();
    }

    private static void run(Step s) { if (running.size() < 40) running.add(new Running(s, new int[]{0})); }

    // ------------------------------------------------------------------ helpers

    private static Vec3d look(MinecraftClient mc) { return mc.player.getRotationVec(1f); }

    private static Vec3d hand(MinecraftClient mc) {
        Vec3d l = look(mc);
        return new Vec3d(mc.player.getX() + l.x * 1.2, mc.player.getEyeY() - 0.25 + l.y * 1.2, mc.player.getZ() + l.z * 1.2);
    }

    private static Vec3d target(MinecraftClient mc, double range) {
        HitResult hr = mc.player.raycast(range, 1f, false);
        return hr.getPos();
    }

    private static Shot launch(Entity e, MinecraftClient mc, double speed, double grav) {
        Vec3d h = hand(mc), l = look(mc);
        Shot s = new Shot();
        s.e = e;
        s.x = h.x; s.y = h.y - (e instanceof LivingEntity ? 0.4 : 0); s.z = h.z;
        s.vx = l.x * speed; s.vy = l.y * speed + 0.1; s.vz = l.z * speed;
        s.grav = grav;
        add(s);
        return s;
    }

    private static void add(Shot s) {
        if (shots.size() > 80) { Shot old = shots.remove(0); Compat.removeFake(old.e); }
        shots.add(s);
        place(s);
    }

    private static <T extends Entity> T mob(EntityType<T> type, MinecraftClient mc) {
        Vec3d h = hand(mc);
        return Compat.fakeEntity(type, h.x, h.y, h.z);
    }

    private static Entity item(Item item, double x, double y, double z) {
        ItemEntity ie = new ItemEntity(MinecraftClient.getInstance().world, x, y, z, new ItemStack(item));
        ie.setPickupDelayInfinite();
        return Compat.addFake(ie, x, y, z);
    }

    private static Entity block(BlockState st, double x, double y, double z) { return Compat.fakeFallingBlock(st, x, y, z); }

    private static void p(ParticleEffect e, double x, double y, double z, double vx, double vy, double vz) { Compat.particle(e, x, y, z, vx, vy, vz); }

    private static void burst(ParticleEffect e, double x, double y, double z, int n, double sp) {
        for (int i = 0; i < n; i++) p(e, x, y, z, (R.nextDouble() - 0.5) * sp, R.nextDouble() * sp * 0.8, (R.nextDouble() - 0.5) * sp);
    }

    private static void sound(SoundEvent e, double x, double y, double z, float vol, float pitch) { Compat.soundAt(e, x, y, z, vol, pitch); }

    private static void boom(Shot s, boolean big) {
        p(big ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, s.x, s.y + 0.5, s.z, 0, 0, 0);
        burst(ParticleTypes.LARGE_SMOKE, s.x, s.y + 0.5, s.z, 12, 0.3);
        sound(SoundEvents.ENTITY_GENERIC_EXPLODE.value(), s.x, s.y, s.z, 1f, 0.9f + R.nextFloat() * 0.2f);
    }

    private static void ground(Shot s, int n) {
        BlockPos below = BlockPos.ofFloored(s.x, s.y - 0.2, s.z);
        BlockState st = MinecraftClient.getInstance().world.getBlockState(below);
        if (st.isAir()) st = Blocks.DIRT.getDefaultState();
        burst(new BlockStateParticleEffect(ParticleTypes.BLOCK, st), s.x, s.y + 0.1, s.z, n, 0.5);
    }

    /** Items that spray out, bounce and disappear. */
    private static void spray(Item item, double x, double y, double z, int n, double up, double side) {
        for (int i = 0; i < n; i++) {
            Shot s = new Shot();
            s.e = item(item, x, y, z);
            s.x = x; s.y = y; s.z = z;
            s.vx = (R.nextDouble() - 0.5) * side; s.vy = up * (0.6 + R.nextDouble() * 0.6); s.vz = (R.nextDouble() - 0.5) * side;
            s.grav = 0.04; s.bounces = 2; s.bounce = 0.4; s.life = 40 + R.nextInt(30);
            s.faceMotion = false;
            s.hit = h -> { h.stay = 20; h.vx = h.vy = h.vz = 0; };
            add(s);
        }
    }

    private static void fireworks(double x, double y, double z) {
        IntList a = IntList.of(RAINBOW[R.nextInt(RAINBOW.length)], RAINBOW[R.nextInt(RAINBOW.length)]);
        FireworkExplosionComponent.Type[] types = FireworkExplosionComponent.Type.values();
        Compat.fireworks(x, y, z, List.of(new FireworkExplosionComponent(types[R.nextInt(types.length)], a, IntList.of(0xFFFFFF), R.nextBoolean(), true)));
    }

    private static Shot dropOn(Entity e, Vec3d at, double height) {
        Shot s = new Shot();
        s.e = e;
        s.x = at.x; s.y = at.y + height; s.z = at.z;
        s.grav = 0.07; s.vy = -0.2; s.faceMotion = false; s.yaw = R.nextFloat() * 360;
        add(s);
        return s;
    }

    // ------------------------------------------------------------------ toys

    private static void sheep(MinecraftClient mc) {
        SheepEntity sh = mob(EntityType.SHEEP, mc);
        if (sh == null) return;
        DyeColor[] dyes = DyeColor.values();
        DyeColor c = dyes[R.nextInt(dyes.length)];
        sh.setColor(c);
        if (R.nextInt(4) == 0) sh.setCustomName(Text.literal("jeb_"));
        Shot s = launch(sh, mc, 1.4, 0.05);
        s.spin = 28; s.bounces = 1; s.bounce = 0.5;
        sound(SoundEvents.ENTITY_SHEEP_AMBIENT, s.x, s.y, s.z, 1f, 1.4f);
        s.trail = t -> { if (t.age % 3 == 0) p(ParticleTypes.CLOUD, t.x, t.y + 0.5, t.z, 0, 0, 0); };
        s.hit = t -> {
            int rgb = RAINBOW[R.nextInt(RAINBOW.length)];
            for (int i = 0; i < 25; i++) p(Compat.dust(rgb, 1.5f), t.x + R.nextGaussian() * 0.5, t.y + 0.6 + R.nextGaussian() * 0.4, t.z + R.nextGaussian() * 0.5, 0, 0, 0);
            burst(ParticleTypes.POOF, t.x, t.y + 0.5, t.z, 10, 0.2);
            sound(SoundEvents.ENTITY_SHEEP_HURT, t.x, t.y, t.z, 1f, 1.2f);
            spray(Items.WHITE_WOOL, t.x, t.y + 0.5, t.z, 3, 0.35, 0.3);
        };
    }

    private static void tnt(MinecraftClient mc) {
        Vec3d h = hand(mc);
        TntEntity e = new TntEntity(mc.world, h.x, h.y, h.z, null);
        e.setFuse(400);
        Compat.addFake(e, h.x, h.y, h.z);
        Shot s = launch(e, mc, 1.2, 0.05);
        s.faceMotion = false; s.spin = 0; s.life = 80;
        sound(SoundEvents.ENTITY_TNT_PRIMED, s.x, s.y, s.z, 1f, 1f);
        s.trail = t -> p(ParticleTypes.SMOKE, t.x, t.y + 1, t.z, 0, 0.02, 0);
        s.hit = t -> { boom(t, true); ground(t, 20); };
    }

    private static void chicken(MinecraftClient mc) {
        Entity c = mob(EntityType.CHICKEN, mc);
        Shot s = launch(c, mc, 1.5, 0.03);
        sound(SoundEvents.ENTITY_CHICKEN_AMBIENT, s.x, s.y, s.z, 1f, 1.6f);
        s.trail = t -> { if (R.nextInt(3) == 0) p(ParticleTypes.CLOUD, t.x, t.y + 0.3, t.z, 0, 0, 0); };
        s.hit = t -> {
            burst(ParticleTypes.POOF, t.x, t.y + 0.4, t.z, 12, 0.25);
            spray(Items.FEATHER, t.x, t.y + 0.4, t.z, 6, 0.3, 0.35);
            if (R.nextBoolean()) spray(Items.EGG, t.x, t.y + 0.4, t.z, 1, 0.3, 0.2);
            sound(SoundEvents.ENTITY_CHICKEN_HURT, t.x, t.y, t.z, 1f, 1.2f);
        };
    }

    private static void pig(MinecraftClient mc) {
        Entity e = Compat.fakeEntity(EntityType.PIG, mc.player.getX() + look(mc).x * 2, mc.player.getY(), mc.player.getZ() + look(mc).z * 2);
        if (e == null) return;
        Shot s = new Shot();
        s.e = e; s.x = e.getX(); s.y = e.getY(); s.z = e.getZ();
        s.vy = 0.05; s.grav = -0.025; s.life = 45; s.spin = 20; s.faceMotion = false;
        add(s);
        sound(SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, s.x, s.y, s.z, 1f, 0.8f);
        sound(SoundEvents.ENTITY_PIG_AMBIENT, s.x, s.y, s.z, 1f, 1.6f);
        s.trail = t -> { p(ParticleTypes.FLAME, t.x, t.y, t.z, 0, -0.1, 0); p(ParticleTypes.SMOKE, t.x, t.y - 0.2, t.z, 0, -0.05, 0); };
        s.hit = t -> {
            fireworks(t.x, t.y + 0.5, t.z);
            spray(Items.PORKCHOP, t.x, t.y + 0.5, t.z, 3, 0.2, 0.4);
            sound(SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, t.x, t.y, t.z, 2f, 1f);
        };
    }

    private static void cow(MinecraftClient mc) {
        Entity e = mob(EntityType.COW, mc);
        Shot s = launch(e, mc, 0.9, 0.05);
        s.vy += 0.55; s.life = 200; s.spin = 12;
        sound(SoundEvents.ENTITY_COW_AMBIENT, s.x, s.y, s.z, 1f, 1.2f);
        s.hit = t -> {
            t.stay = 40; t.spin = 0;
            ground(t, 40);
            sound(SoundEvents.ENTITY_COW_HURT, t.x, t.y, t.z, 1f, 0.8f);
            sound(SoundEvents.BLOCK_GRASS_BREAK, t.x, t.y, t.z, 1f, 0.6f);
        };
        s.landed = t -> { if (t.stay == 1) burst(ParticleTypes.POOF, t.x, t.y + 0.6, t.z, 15, 0.2); };
    }

    private static void creeper(MinecraftClient mc) {
        CreeperEntity c = mob(EntityType.CREEPER, mc);
        if (c == null) return;
        Shot s = launch(c, mc, 1.1, 0.05);
        s.life = 200;
        s.hit = t -> {
            t.stay = 30;
            c.setFuseSpeed(1);
            sound(SoundEvents.ENTITY_CREEPER_PRIMED, t.x, t.y, t.z, 1f, 1f);
        };
        s.landed = t -> {
            if (t.stay == 0) {
                boom(t, true);
                for (int i = 0; i < 30; i++) p(Compat.dust(0x4CAF50, 1.6f), t.x + R.nextGaussian(), t.y + 1 + R.nextGaussian() * 0.6, t.z + R.nextGaussian(), 0, 0, 0);
            }
        };
    }

    private static void anvil(MinecraftClient mc) {
        Vec3d at = target(mc, 40);
        Shot s = dropOn(block(Blocks.ANVIL.getDefaultState(), at.x, at.y + 20, at.z), at, 20);
        s.hit = t -> {
            t.stay = 25;
            ground(t, 30);
            sound(SoundEvents.BLOCK_ANVIL_LAND, t.x, t.y, t.z, 1f, 1f);
        };
        s.landed = t -> { if (t.stay == 0) burst(ParticleTypes.POOF, t.x, t.y + 0.5, t.z, 8, 0.1); };
    }

    private static void firework(MinecraftClient mc) {
        Vec3d h = hand(mc), l = look(mc);
        Shot s = new Shot();
        s.x = h.x; s.y = h.y; s.z = h.z;
        s.vx = l.x * 0.9; s.vy = l.y * 0.9 + 0.25; s.vz = l.z * 0.9; s.grav = -0.01; s.life = 22;
        add(s);
        sound(SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, s.x, s.y, s.z, 1f, 1f);
        s.trail = t -> p(ParticleTypes.FIREWORK, t.x, t.y, t.z, 0, -0.05, 0);
        s.hit = t -> { fireworks(t.x, t.y, t.z); sound(SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, t.x, t.y, t.z, 2f, 1f); };
    }

    private static void lightning(MinecraftClient mc) {
        Vec3d at = target(mc, 64);
        Entity bolt = Compat.fakeLightning(at.x, at.y, at.z);
        sound(SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, at.x, at.y, at.z, 2f, 1f);
        sound(SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, at.x, at.y, at.z, 1f, 1f);
        burst(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.3, at.z, 30, 0.8);
        run(age -> { if (age >= 12) { Compat.removeFake(bolt); return false; } return true; });
    }

    private static void snowball(MinecraftClient mc) {
        Vec3d h = hand(mc);
        Shot s = launch(item(Items.SNOWBALL, h.x, h.y, h.z), mc, 1.8, 0.03);
        s.faceMotion = false;
        // a little spread like a minigun
        s.vx += (R.nextDouble() - 0.5) * 0.12; s.vy += (R.nextDouble() - 0.5) * 0.12; s.vz += (R.nextDouble() - 0.5) * 0.12;
        if (R.nextInt(3) == 0) sound(SoundEvents.ENTITY_SNOWBALL_THROW, s.x, s.y, s.z, 0.5f, 0.8f + R.nextFloat() * 0.6f);
        s.hit = t -> { burst(ParticleTypes.ITEM_SNOWBALL, t.x, t.y, t.z, 6, 0.2); p(ParticleTypes.SNOWFLAKE, t.x, t.y, t.z, 0, 0.05, 0); };
    }

    private static void egg(MinecraftClient mc) {
        Vec3d h = hand(mc);
        Shot s = launch(item(Items.EGG, h.x, h.y, h.z), mc, 1.5, 0.04);
        s.faceMotion = false;
        sound(SoundEvents.ENTITY_EGG_THROW, s.x, s.y, s.z, 0.6f, 1f);
        s.hit = t -> {
            burst(ParticleTypes.POOF, t.x, t.y, t.z, 4, 0.1);
            if (R.nextInt(3) == 0) {
                Entity chick = Compat.fakeEntity(EntityType.CHICKEN, t.x, t.y, t.z);
                if (chick instanceof PassiveEntity pe) pe.setBaby(true);
                Shot c = new Shot();
                c.e = chick; c.x = t.x; c.y = t.y; c.z = t.z; c.stay = 60; c.yaw = R.nextFloat() * 360; c.faceMotion = false;
                c.landed = k -> { if (k.stay == 0) burst(ParticleTypes.POOF, k.x, k.y + 0.2, k.z, 5, 0.1); };
                add(c);
                sound(SoundEvents.ENTITY_CHICKEN_EGG, t.x, t.y, t.z, 1f, 1.5f);
            }
        };
    }

    private static void slime(MinecraftClient mc) {
        Entity e = mob(EntityType.SLIME, mc);
        Shot s = launch(e, mc, 1.0, 0.05);
        s.vy += 0.3; s.bounces = 6; s.bounce = 0.78; s.life = 240;
        s.landed = t -> { if (t.stay < 0) { sound(SoundEvents.ENTITY_SLIME_JUMP, t.x, t.y, t.z, 0.8f, 1f + R.nextFloat() * 0.3f); burst(ParticleTypes.ITEM_SLIME, t.x, t.y, t.z, 8, 0.25); } };
        s.hit = t -> { burst(ParticleTypes.ITEM_SLIME, t.x, t.y + 0.3, t.z, 20, 0.35); sound(SoundEvents.ENTITY_SLIME_DEATH, t.x, t.y, t.z, 1f, 1f); };
    }

    private static void meteor(MinecraftClient mc) {
        Vec3d at = target(mc, 60);
        double a = R.nextDouble() * Math.PI * 2;
        double sx = at.x + Math.cos(a) * 18, sz = at.z + Math.sin(a) * 18, sy = at.y + 35;
        Shot s = new Shot();
        s.e = block(Blocks.MAGMA_BLOCK.getDefaultState(), sx, sy, sz);
        s.x = sx; s.y = sy; s.z = sz;
        s.vx = (at.x - sx) / 22; s.vz = (at.z - sz) / 22; s.vy = -(sy - at.y) / 22 + 0.6; s.grav = 0.055; s.life = 100; s.faceMotion = false;
        add(s);
        sound(SoundEvents.ENTITY_BLAZE_SHOOT, at.x, at.y + 10, at.z, 2f, 0.5f);
        s.trail = t -> { p(ParticleTypes.FLAME, t.x + 0.5, t.y + 0.5, t.z + 0.5, 0, 0, 0); p(ParticleTypes.LARGE_SMOKE, t.x + 0.5, t.y + 0.5, t.z + 0.5, 0, 0.02, 0); if (R.nextBoolean()) p(ParticleTypes.LAVA, t.x, t.y, t.z, 0, 0, 0); };
        s.hit = t -> {
            boom(t, true);
            ground(t, 40);
            for (int i = 0; i < 24; i++) { double b = i * Math.PI / 12; p(ParticleTypes.FLAME, t.x + Math.cos(b), t.y + 0.2, t.z + Math.sin(b), Math.cos(b) * 0.15, 0.02, Math.sin(b) * 0.15); }
        };
    }

    private static void confetti(MinecraftClient mc) {
        Vec3d h = hand(mc), l = look(mc);
        int n = 60;
        double[][] bits = new double[n][7];
        for (double[] b : bits) {
            b[0] = h.x; b[1] = h.y; b[2] = h.z;
            b[3] = l.x * 0.5 + (R.nextDouble() - 0.5) * 0.4; b[4] = l.y * 0.5 + R.nextDouble() * 0.3; b[5] = l.z * 0.5 + (R.nextDouble() - 0.5) * 0.4;
            b[6] = RAINBOW[R.nextInt(RAINBOW.length)];
        }
        sound(SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE, h.x, h.y, h.z, 1f, 1.6f);
        sound(SoundEvents.ENTITY_CHICKEN_EGG, h.x, h.y, h.z, 1f, 2f);
        run(age -> {
            for (double[] b : bits) {
                b[0] += b[3]; b[1] += b[4]; b[2] += b[5];
                b[3] *= 0.85; b[5] *= 0.85; b[4] = b[4] * 0.85 - 0.015;
                if (age % 2 == 0) p(Compat.dust((int) b[6], 0.9f), b[0], b[1], b[2], 0, 0, 0);
            }
            return age < 30;
        });
    }

    private static void laser(MinecraftClient mc) {
        Vec3d h = hand(mc), at = target(mc, 48);
        double d = h.distanceTo(at);
        int steps = (int) (d / 0.35);
        long now = System.currentTimeMillis();
        for (int i = 0; i < steps; i++) {
            double f = i / (double) steps;
            int col = java.awt.Color.HSBtoRGB((float) ((now / 1000.0 + f) % 1), 0.8f, 1f) & 0xFFFFFF;
            p(Compat.dust(col, 0.7f), h.x + (at.x - h.x) * f, h.y + (at.y - h.y) * f, h.z + (at.z - h.z) * f, 0, 0, 0);
        }
        burst(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 3, 0.3);
        if (R.nextInt(4) == 0) sound(SoundEvents.BLOCK_BEACON_AMBIENT, at.x, at.y, at.z, 0.4f, 2f);
    }

    private static void diamonds(MinecraftClient mc) {
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        run(age -> {
            if (age % 2 == 0) {
                double x = px + (R.nextDouble() - 0.5) * 12, z = pz + (R.nextDouble() - 0.5) * 12;
                Shot s = new Shot();
                s.e = item(R.nextInt(6) == 0 ? Items.EMERALD : Items.DIAMOND, x, py + 12, z);
                s.x = x; s.y = py + 12; s.z = z; s.grav = 0.04; s.bounces = 1; s.bounce = 0.3; s.faceMotion = false; s.life = 120;
                s.landed = t -> { if (t.stay < 0) sound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, t.x, t.y, t.z, 0.3f, 1.5f + R.nextFloat() * 0.5f); };
                s.hit = t -> { t.stay = 40; p(ParticleTypes.WAX_ON, t.x, t.y + 0.3, t.z, 0, 0, 0); };
                add(s);
            }
            return age < 40;
        });
    }

    private static void cake(MinecraftClient mc) {
        Vec3d h = hand(mc);
        Shot s = launch(block(Blocks.CAKE.getDefaultState(), h.x, h.y, h.z), mc, 1.1, 0.05);
        s.faceMotion = false;
        s.hit = t -> {
            t.stay = 30;
            burst(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.CAKE.getDefaultState()), t.x, t.y + 0.3, t.z, 30, 0.5);
            sound(SoundEvents.ENTITY_SLIME_SQUISH, t.x, t.y, t.z, 1f, 0.8f);
        };
        s.landed = t -> { if (t.stay == 0) burst(ParticleTypes.POOF, t.x, t.y + 0.3, t.z, 6, 0.1); };
    }

    private static void pumpkin(MinecraftClient mc) {
        Vec3d h = hand(mc);
        Shot s = launch(block(Blocks.JACK_O_LANTERN.getDefaultState(), h.x, h.y, h.z), mc, 1.1, 0.05);
        s.faceMotion = false;
        s.trail = t -> { if (t.age % 2 == 0) p(ParticleTypes.SOUL_FIRE_FLAME, t.x, t.y + 0.5, t.z, 0, 0, 0); };
        s.hit = t -> {
            boom(t, false);
            burst(ParticleTypes.FLAME, t.x, t.y + 0.5, t.z, 25, 0.4);
            burst(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.PUMPKIN.getDefaultState()), t.x, t.y + 0.5, t.z, 25, 0.5);
            sound(SoundEvents.ENTITY_WITCH_CELEBRATE, t.x, t.y, t.z, 1f, 1f);
        };
    }

    private static void horn(MinecraftClient mc) {
        Vec3d h = hand(mc), l = look(mc);
        sound(SoundEvents.GOAT_HORN_SOUNDS.get(R.nextInt(SoundEvents.GOAT_HORN_SOUNDS.size())).value(), h.x, h.y, h.z, 1.5f, 1f);
        run(age -> {
            p(ParticleTypes.NOTE, h.x + l.x * age * 0.25 + R.nextGaussian() * 0.3, h.y + 0.2 + R.nextGaussian() * 0.3, h.z + l.z * age * 0.25 + R.nextGaussian() * 0.3, R.nextFloat(), 0, 0);
            return age < 20;
        });
    }

    private static void blackHole(MinecraftClient mc) {
        Vec3d at = target(mc, 30).add(0, 1.5, 0);
        sound(SoundEvents.BLOCK_PORTAL_TRIGGER, at.x, at.y, at.z, 1f, 1.5f);
        run(age -> {
            for (int i = 0; i < 12; i++) {
                double r = 3 + R.nextDouble() * 2;
                Vec3d d = new Vec3d(R.nextGaussian(), R.nextGaussian(), R.nextGaussian()).normalize().multiply(r);
                p(ParticleTypes.PORTAL, at.x, at.y, at.z, d.x, d.y, d.z);
            }
            p(ParticleTypes.SQUID_INK, at.x, at.y, at.z, 0, 0, 0);
            if (age % 10 == 0) p(Compat.dust(0x000000, 3f), at.x, at.y, at.z, 0, 0, 0);
            if (age == 60) {
                p(ParticleTypes.SONIC_BOOM, at.x, at.y, at.z, 0, 0, 0);
                p(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 0, 0, 0);
                sound(SoundEvents.ENTITY_WARDEN_SONIC_BOOM, at.x, at.y, at.z, 1f, 1.2f);
                return false;
            }
            return true;
        });
    }

    private static void pearls(MinecraftClient mc) {
        Vec3d at = target(mc, 30);
        sound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, at.x, at.y, at.z, 1f, 1f);
        run(age -> {
            if (age % 3 == 0) spray(Items.ENDER_PEARL, at.x, at.y + 0.2, at.z, 1, 0.7, 0.3);
            p(ParticleTypes.PORTAL, at.x, at.y + 0.5, at.z, R.nextGaussian(), R.nextDouble(), R.nextGaussian());
            return age < 30;
        });
    }

    private static void fish(MinecraftClient mc) {
        int kind = R.nextInt(4);
        Entity e = kind == 0 ? mob(EntityType.TROPICAL_FISH, mc) : kind == 1 ? mob(EntityType.SALMON, mc) : mob(EntityType.COD, mc);
        Shot s = launch(e, mc, 1.3, 0.05);
        s.spin = 25;
        s.hit = t -> {
            t.stay = 40; t.spin = 0;
            burst(ParticleTypes.SPLASH, t.x, t.y + 0.2, t.z, 20, 0.3);
            sound(SoundEvents.ENTITY_COD_FLOP, t.x, t.y, t.z, 1f, 1f);
        };
        s.landed = t -> {
            // flop!
            if (t.stay % 8 == 0) { t.yaw = R.nextFloat() * 360; sound(SoundEvents.ENTITY_COD_FLOP, t.x, t.y, t.z, 0.6f, 1.2f); }
            t.e.setPosition(t.x, t.y + (t.stay % 8 < 3 ? 0.2 : 0), t.z);
            if (t.stay == 0) burst(ParticleTypes.POOF, t.x, t.y + 0.2, t.z, 5, 0.1);
        };
    }

    private static void bees(MinecraftClient mc) {
        Vec3d at = target(mc, 30).add(0, 1.2, 0);
        List<Entity> bees = new ArrayList<>();
        for (int i = 0; i < 7; i++) bees.add(Compat.fakeEntity(EntityType.BEE, at.x, at.y, at.z));
        sound(SoundEvents.ENTITY_BEE_LOOP_AGGRESSIVE, at.x, at.y, at.z, 1f, 1f);
        run(age -> {
            for (int i = 0; i < bees.size(); i++) {
                Entity b = bees.get(i);
                if (b == null) continue;
                double a = age * 0.15 + i * Math.PI * 2 / bees.size();
                double r = 1.5 + Math.sin(age * 0.1 + i) * 0.5;
                b.setPosition(at.x + Math.cos(a) * r, at.y + Math.sin(age * 0.2 + i * 1.3) * 0.6, at.z + Math.sin(a) * r);
                float yaw = (float) Math.toDegrees(a) + 180;
                b.setYaw(yaw);
                if (b instanceof LivingEntity le) { le.setBodyYaw(yaw); le.setHeadYaw(yaw); }
            }
            if (age % 40 == 0) sound(SoundEvents.ENTITY_BEE_LOOP, at.x, at.y, at.z, 0.8f, 1f);
            if (age >= 120) {
                for (Entity b : bees) { if (b != null) { burst(ParticleTypes.POOF, b.getX(), b.getY(), b.getZ(), 3, 0.1); Compat.removeFake(b); } }
                return false;
            }
            return true;
        });
    }

    private static void frog(MinecraftClient mc) {
        Entity e = mob(EntityType.FROG, mc);
        Shot s = launch(e, mc, 0.9, 0.05);
        s.vy += 0.35; s.bounces = 3; s.bounce = 0.7; s.life = 200;
        sound(SoundEvents.ENTITY_FROG_LONG_JUMP, s.x, s.y, s.z, 1f, 1f);
        s.landed = t -> { if (t.stay < 0) sound(SoundEvents.ENTITY_FROG_LONG_JUMP, t.x, t.y, t.z, 0.8f, 1.2f); };
        s.hit = t -> { t.stay = 30; sound(SoundEvents.ENTITY_FROG_AMBIENT, t.x, t.y, t.z, 1f, 1f); };
        s.landed = s.landed.andThen(t -> { if (t.stay == 0) burst(ParticleTypes.POOF, t.x, t.y + 0.2, t.z, 5, 0.1); });
    }

    private static void axolotl(MinecraftClient mc) {
        Entity e = mob(EntityType.AXOLOTL, mc);
        Shot s = launch(e, mc, 1.2, 0.04);
        s.spin = 18;
        s.trail = t -> { if (t.age % 2 == 0) p(ParticleTypes.FALLING_WATER, t.x, t.y + 0.2, t.z, 0, 0, 0); };
        s.hit = t -> {
            t.stay = 30; t.spin = 0;
            burst(ParticleTypes.SPLASH, t.x, t.y + 0.2, t.z, 25, 0.3);
            sound(SoundEvents.ENTITY_AXOLOTL_SPLASH, t.x, t.y, t.z, 1f, 1f);
        };
        s.landed = t -> { if (t.stay == 0) burst(ParticleTypes.POOF, t.x, t.y + 0.2, t.z, 5, 0.1); };
    }

    private static void parrots(MinecraftClient mc) {
        List<Entity> birds = new ArrayList<>();
        for (int i = 0; i < 5; i++) birds.add(Compat.fakeEntity(EntityType.PARROT, mc.player.getX(), mc.player.getY() + 2.5, mc.player.getZ()));
        sound(SoundEvents.ENTITY_PARROT_AMBIENT, mc.player.getX(), mc.player.getY() + 2, mc.player.getZ(), 1f, 1f);
        run(age -> {
            var pl = MinecraftClient.getInstance().player;
            if (pl == null) return false;
            for (int i = 0; i < birds.size(); i++) {
                Entity b = birds.get(i);
                if (b == null) continue;
                double a = age * 0.12 + i * Math.PI * 2 / birds.size();
                b.setPosition(pl.getX() + Math.cos(a) * 1.6, pl.getY() + 2.3 + Math.sin(age * 0.3 + i) * 0.3, pl.getZ() + Math.sin(a) * 1.6);
                float yaw = (float) Math.toDegrees(a);
                b.setYaw(yaw);
                if (b instanceof LivingEntity le) { le.setBodyYaw(yaw); le.setHeadYaw(yaw); }
            }
            if (age % 6 == 0) p(ParticleTypes.NOTE, pl.getX() + R.nextGaussian(), pl.getY() + 2.8, pl.getZ() + R.nextGaussian(), R.nextFloat(), 0, 0);
            if (age % 30 == 0) sound(SoundEvents.ENTITY_PARROT_AMBIENT, pl.getX(), pl.getY() + 2, pl.getZ(), 0.7f, 0.8f + R.nextFloat() * 0.6f);
            if (age >= 160) {
                for (Entity b : birds) { if (b != null) { burst(ParticleTypes.POOF, b.getX(), b.getY(), b.getZ(), 3, 0.1); Compat.removeFake(b); } }
                return false;
            }
            return true;
        });
    }

    private static void golem(MinecraftClient mc) {
        Vec3d at = target(mc, 40);
        Entity g = Compat.fakeEntity(EntityType.IRON_GOLEM, at.x, at.y + 25, at.z);
        Shot s = dropOn(g, at, 25);
        s.yaw = mc.player.getYaw() + 180;
        s.hit = t -> {
            t.stay = 50;
            ground(t, 60);
            burst(ParticleTypes.CLOUD, t.x, t.y + 0.1, t.z, 20, 0.5);
            sound(SoundEvents.ENTITY_IRON_GOLEM_HURT, t.x, t.y, t.z, 1f, 0.6f);
            sound(SoundEvents.ENTITY_GENERIC_EXPLODE.value(), t.x, t.y, t.z, 0.6f, 0.5f);
        };
        s.landed = t -> { if (t.stay == 0) burst(ParticleTypes.POOF, t.x, t.y + 1, t.z, 20, 0.2); };
    }

    private static void skull(MinecraftClient mc) {
        Entity e = mob(EntityType.WITHER_SKULL, mc);
        Shot s = launch(e, mc, 1.0, 0);
        s.life = 60;
        sound(SoundEvents.ENTITY_WITHER_SHOOT, s.x, s.y, s.z, 0.8f, 1f);
        s.trail = t -> p(ParticleTypes.SMOKE, t.x, t.y + 0.2, t.z, 0, 0, 0);
        s.hit = t -> { boom(t, false); burst(ParticleTypes.SOUL, t.x, t.y + 0.4, t.z, 8, 0.15); };
    }

    private static void ball(MinecraftClient mc) {
        Vec3d h = hand(mc);
        Shot s = launch(item(Items.SLIME_BALL, h.x, h.y, h.z), mc, 1.3, 0.05);
        s.faceMotion = false; s.bounces = 14; s.bounce = 0.85; s.life = 300;
        s.landed = t -> sound(SoundEvents.ENTITY_SLIME_JUMP_SMALL, t.x, t.y, t.z, 0.6f, 1.2f + R.nextFloat() * 0.4f);
        s.hit = t -> burst(ParticleTypes.ITEM_SLIME, t.x, t.y, t.z, 6, 0.2);
    }

    private static void gold(MinecraftClient mc) {
        Vec3d at = target(mc, 30);
        sound(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, at.x, at.y, at.z, 1f, 1f);
        run(age -> {
            if (age % 2 == 0) spray(R.nextBoolean() ? Items.GOLD_INGOT : Items.GOLD_NUGGET, at.x, at.y + 0.2, at.z, 1, 0.75, 0.35);
            p(ParticleTypes.WAX_ON, at.x + R.nextGaussian() * 0.3, at.y + 0.5, at.z + R.nextGaussian() * 0.3, 0, 0.3, 0);
            if (age % 8 == 0) sound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, at.x, at.y, at.z, 0.4f, 1.2f + R.nextFloat() * 0.6f);
            return age < 40;
        });
    }

    private static void totem(MinecraftClient mc) {
        mc.gameRenderer.showFloatingItem(new ItemStack(Items.TOTEM_OF_UNDYING));
        var pl = mc.player;
        sound(SoundEvents.ITEM_TOTEM_USE, pl.getX(), pl.getY(), pl.getZ(), 1f, 1f);
        run(age -> {
            var p2 = MinecraftClient.getInstance().player;
            if (p2 == null) return false;
            for (int i = 0; i < 8; i++)
                p(ParticleTypes.TOTEM_OF_UNDYING, p2.getX(), p2.getY() + 1, p2.getZ(), (R.nextDouble() - 0.5) * 1.2, R.nextDouble() * 0.9, (R.nextDouble() - 0.5) * 1.2);
            return age < 12;
        });
    }

    private static void fireball(MinecraftClient mc) {
        Entity e = mob(EntityType.FIREBALL, mc);
        Shot s = launch(e, mc, 0.9, 0);
        s.life = 80;
        sound(SoundEvents.ENTITY_GHAST_SHOOT, s.x, s.y, s.z, 0.8f, 1f);
        s.trail = t -> { p(ParticleTypes.FLAME, t.x, t.y + 0.3, t.z, 0, 0, 0); p(ParticleTypes.SMOKE, t.x, t.y + 0.3, t.z, 0, 0, 0); };
        s.hit = t -> { boom(t, false); burst(ParticleTypes.FLAME, t.x, t.y + 0.4, t.z, 30, 0.4); };
    }

    // ------------------------------------------------------------------ HUD

    /** A small label next to the hotbar showing which toy you hold. */
    public static void hud(DrawContext ctx, MinecraftClient mc, int w, int h) {
        Toy hand = held(mc), t = hand != null ? hand : current();
        if (t == null || mc.player == null || mc.player.isSpectator() || !Settings.get().toyHud) return;
        String key = hand != null ? mc.options.useKey.getBoundKeyLocalizedText().getString() : PocketPhoneClient.toyKey.getBoundKeyLocalizedText().getString();
        String label = t.name() + "  [" + key + "]";
        int tw = mc.textRenderer.getWidth(label);
        int x = w / 2 + 96, y = h - 20;
        if (x + tw + 26 > w) { x = w / 2 - 96 - tw - 26; }
        Gfx.roundRect(ctx, x, y, x + tw + 26, y + 18, 6, 0x90000000);
        ctx.drawItem(new ItemStack(t.icon()), x + 1, y + 1);
        float cd = cool / (float) Math.max(1, t.cooldown());
        if (cd > 0) ctx.fill(x + 1, y + 17 - (int) (16 * cd), x + 17, y + 17, 0x80FFFFFF);
        ctx.drawText(mc.textRenderer, label, x + 21, y + 5, 0xFFFFFFFF, true);
    }
}
