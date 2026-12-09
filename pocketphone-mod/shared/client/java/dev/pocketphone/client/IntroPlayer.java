package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Plays a join intro: the camera flies its own path, things fall from the sky, the screen glitches and flashes,
 * and the last second blends smoothly back into your own eyes. Everything is client-side and only you see it.
 * Jump, move or click to skip.
 */
public final class IntroPlayer {
    private IntroPlayer() {}

    static final Random R = new Random();
    private static final float BLEND = 1.1f;

    private static Intro playing;
    private static long startNanos;
    private static float skipAt = -1;
    private static int nextEvent;
    private static int waitTicks = -1;

    // live state the intros change
    static float shake;                     // decays every frame
    private static long lastShakeNanos;
    static final List<Faller> fallers = new ArrayList<>();
    private static final List<Entity> temp = new ArrayList<>();
    private static final List<Integer> tempLife = new ArrayList<>();

    /** A block falling from the sky towards a spot. */
    static final class Faller {
        Entity e;
        BlockState state;
        double x, z, y0, ground, speed;
        int age, stay;
        Runnable onLand;
    }

    public static boolean active() { return playing != null; }

    static float time() {
        return playing == null ? 0 : (System.nanoTime() - startNanos) / 1e9f;
    }

    /** Called when you join a world: the intro starts once the world is showing. */
    public static void onJoin() {
        Settings st = Settings.get();
        if (skipNextJoin) { skipNextJoin = false; return; } // it already played before connecting
        if (!st.introOn) return;
        waitTicks = 0;
    }

    /** Set when the intro played on the "before joining" screen. */
    public static boolean skipNextJoin;
    private static Object lastWorld, lastPlayer;
    private static boolean wasDead;

    public static void disconnected() {
        stop();
        lastWorld = lastPlayer = null;
        waitTicks = -1;
    }

    /** Respawns and portal trips can play an intro too. */
    private static void watchTriggers(MinecraftClient mc) {
        Settings st = Settings.get();
        if (mc.world != lastWorld) {
            if (lastWorld != null && mc.world != null && st.introOn && st.introOnPortal && playing == null) waitTicks = 0;
            lastWorld = mc.world;
        }
        if (mc.player != lastPlayer) {
            if (lastPlayer != null && mc.player != null && wasDead && st.introOn && st.introOnRespawn && playing == null) waitTicks = 0;
            lastPlayer = mc.player;
        }
        wasDead = mc.player != null && mc.player.isDead();
    }

    public static void play(int index) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;
        stop();
        playing = Intro.ALL.get(Math.floorMod(index, Intro.ALL.size()));
        startNanos = System.nanoTime();
        skipAt = -1;
        nextEvent = 0;
        shake = 0;
        lastShakeNanos = startNanos;
        if (mc.currentScreen != null) mc.setScreen(null);
    }

    public static void stop() {
        for (Faller f : fallers) Compat.removeFake(f.e);
        fallers.clear();
        for (Entity e : temp) {
            // placed blocks (beds, ice, portal...) break apart instead of just vanishing
            if (e instanceof net.minecraft.entity.FallingBlockEntity fb && playing != null) {
                try { particles(new BlockStateParticleEffect(ParticleTypes.BLOCK, fb.getBlockState()), new Vec3d(fb.getX(), fb.getY() + 0.5, fb.getZ()), 14, 0.9, 0.15); } catch (Throwable ignored) {}
            }
            Compat.removeFake(e);
        }
        temp.clear();
        tempLife.clear();
        try { clearGhosts(playing != null); } catch (Throwable t) { ghosts.clear(); }
        playing = null;
    }

    public static void tick(MinecraftClient mc) {
        watchTriggers(mc);
        if (waitTicks >= 0) {
            // wait until the world is on screen (loading screens gone, ground under you)
            if (mc.player == null || mc.world == null) { waitTicks = -1; return; }
            if (mc.currentScreen != null && !(mc.currentScreen instanceof PhoneScreen)) return;
            if (++waitTicks < 15) return;
            waitTicks = -1;
            Settings st = Settings.get();
            Integer forced = Integer.getInteger("pocketphone.debugIntro"); // developer test only
            play(forced != null ? forced : pick());
            dev.pocketphone.PocketPhone.LOG.info("INTRO start {}", playing == null ? "-" : playing.name);
            return;
        }
        if (playing == null) return;
        if (mc.player == null || mc.world == null) { stop(); return; }
        float t = time();
        // got hurt: get out of the intro right away so you can fight back
        if (skipAt < 0 && Settings.get().introStopHurt && mc.player.hurtTime > 0) skipAt = Math.max(0, Math.min(t, playing.len - BLEND));
        // skip: jump, attack, use or start walking
        if (skipAt < 0 && t > 0.6f && (mc.options.jumpKey.isPressed() || mc.options.attackKey.isPressed() || mc.options.useKey.isPressed()
                || mc.options.forwardKey.isPressed() || mc.options.backKey.isPressed() || mc.options.leftKey.isPressed() || mc.options.rightKey.isPressed())) {
            skipAt = Math.max(0, Math.min(t, playing.len - BLEND));
        }
        // events
        while (nextEvent < playing.events.size() && playing.events.get(nextEvent).t() <= t) {
            Intro.Ev ev = playing.events.get(nextEvent++);
            if (skipAt < 0) {
                try { ev.run().run(); } catch (Throwable ignored) {}
            }
        }
        tickFallers(mc);
        for (int i = temp.size() - 1; i >= 0; i--) {
            int left = tempLife.get(i) - 1;
            if (left <= 0) { Compat.removeFake(temp.get(i)); temp.remove(i); tempLife.remove(i); }
            else tempLife.set(i, left);
        }
        if (t >= endTime()) stop();
    }

    private static float endTime() {
        return skipAt >= 0 ? skipAt + 0.45f : playing.len;
    }

    // ------------------------------------------------------------------ camera

    private static float smooth(float x) {
        x = MathHelper.clamp(x, 0, 1);
        return x * x * x * (x * (x * 6 - 15) + 10);
    }

    private static float angleLerp(float k, float a, float b) {
        return a + MathHelper.wrapDegrees(b - a) * k;
    }

    /** x, y, z, yaw, pitch, roll, showSelf(1/0) — or null when no intro is playing. */
    public static double[] camera(float tickDelta) {
        Intro in = playing;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (in == null || mc.player == null) return null;
        float t = time();
        Vec3d eye = mc.player.getCameraPosVec(tickDelta);
        float pYaw = mc.player.getYaw(tickDelta), pPitch = mc.player.getPitch(tickDelta);
        Intro.Shot s = in.path.at(Math.min(t, in.len), in.len);
        double yr = Math.toRadians(pYaw);
        double fx = -Math.sin(yr), fz = Math.cos(yr), rx = -Math.cos(yr), rz = -Math.sin(yr);
        double x = eye.x + fx * s.fwd() + rx * s.side();
        double y = eye.y + s.up();
        double z = eye.z + fz * s.fwd() + rz * s.side();
        float yaw, pitch;
        if (s.look()) {
            double dx = eye.x - x, dy = (eye.y - 0.4) - y, dz = eye.z - z;
            double h = Math.sqrt(dx * dx + dz * dz);
            yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)) + s.yaw();
            pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(1e-4, h))) + s.pitch();
        } else {
            yaw = pYaw + s.yaw();
            pitch = s.pitch();
        }
        float roll = s.roll();
        boolean self = s.self();
        // the last moment (or after a skip) melts into your own view
        float blendStart = skipAt >= 0 ? skipAt : in.len - BLEND;
        float blendLen = skipAt >= 0 ? 0.45f : BLEND;
        float k = smooth((t - blendStart) / blendLen);
        if (k > 0) {
            x = MathHelper.lerp(k, x, eye.x);
            y = MathHelper.lerp(k, y, eye.y);
            z = MathHelper.lerp(k, z, eye.z);
            yaw = angleLerp(k, yaw, pYaw);
            pitch = MathHelper.lerp(k, pitch, pPitch);
            roll = MathHelper.lerp(k, roll, 0);
            if (k > 0.6f) self = false;
        }
        // shake
        long now = System.nanoTime();
        float dt = (now - lastShakeNanos) / 1e9f;
        lastShakeNanos = now;
        shake = Math.max(0, shake - dt * 1.6f);
        float sh = shake * shake + in.shakeAt(t) * (1 - k);
        if (sh > 0.001f) {
            double n = now / 1e9;
            x += (Math.sin(n * 47.3) + Math.sin(n * 91.7) * 0.5) * 0.12 * sh;
            y += (Math.sin(n * 53.1) + Math.sin(n * 77.9) * 0.5) * 0.12 * sh;
            yaw += (float) (Math.sin(n * 61.7) * 2.2 * sh);
            pitch += (float) (Math.sin(n * 43.9) * 2.2 * sh);
            roll += (float) (Math.sin(n * 37.3) * 1.5 * sh);
        }
        return new double[]{x, y, z, yaw, MathHelper.clamp(pitch, -90, 90), roll, self ? 1 : 0};
    }

    public static float fovScale() {
        Intro in = playing;
        if (in == null) return 1f;
        float t = time();
        float f = in.path.at(Math.min(t, in.len), in.len).fov();
        float blendStart = skipAt >= 0 ? skipAt : in.len - BLEND;
        float k = smooth((t - blendStart) / (skipAt >= 0 ? 0.45f : BLEND));
        return MathHelper.lerp(k, f, 1f);
    }

    // ------------------------------------------------------------------ screen effects

    public static void hud(DrawContext ctx) {
        Intro in = playing;
        if (in == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        float t = time();
        float fadeOut = skipAt >= 0 ? 1 - smooth((t - skipAt) / 0.45f) : 1 - smooth((t - (in.len - 0.5f)) / 0.5f);
        for (Intro.Ov ov : in.overlays) {
            if (t < ov.from() || t > ov.to()) continue;
            float local = (t - ov.from()) / Math.max(1e-3f, ov.to() - ov.from());
            try { ov.draw().draw(ctx, w, h, t, local, fadeOut); } catch (Throwable ignored) {}
        }
        if (skipAt < 0 && t > 0.6f && t < in.len - 1.2f) {
            String hint = "Jump or move to skip";
            Gfx.text(ctx, hint, w - 6 - mc.textRenderer.getWidth(hint) * 0.75f, h - 12, 0x80FFFFFF, 0.75f, false, true);
        }
    }

    // ------------------------------------------------------------------ helpers used by the intros

    static void sound(String id, float pitch, float vol) {
        Identifier i = id.contains(":") ? Identifier.of(id.substring(0, id.indexOf(':')), id.substring(id.indexOf(':') + 1)) : Identifier.of("minecraft", id);
        float v = vol * Math.max(0.15f, Settings.get().introVolume);
        Compat.sound(SoundEvent.of(i), pitch, v);
    }

    static void own(String name, float pitch, float vol) { sound("pocketphone:intro." + name, pitch, vol); }

    /** Where your feet are, plus an offset in your facing frame. */
    static Vec3d at(double fwd, double up, double side) {
        MinecraftClient mc = MinecraftClient.getInstance();
        double yr = Math.toRadians(mc.player.getYaw());
        return new Vec3d(mc.player.getX() - Math.sin(yr) * fwd - Math.cos(yr) * side, mc.player.getY() + up,
                mc.player.getZ() + Math.cos(yr) * fwd - Math.sin(yr) * side);
    }

    static double groundAt(double x, double z) {
        MinecraftClient mc = MinecraftClient.getInstance();
        // close to you: the floor you stand on (so caves and trees don't put things on the roof)
        if (Math.abs(x - mc.player.getX()) < 5 && Math.abs(z - mc.player.getZ()) < 5 && mc.player.isOnGround()) return Math.floor(mc.player.getY() + 0.01);
        return mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(x), MathHelper.floor(z));
    }

    /** Puts a block (only you see it) on the ground near you, plus up blocks; it stays until the intro ends. */
    static Entity place(BlockState state, double fwd, double up, double side) {
        Vec3d p = at(fwd, 0, side);
        double x = Math.floor(p.x) + 0.5, z = Math.floor(p.z) + 0.5;
        Entity e = Compat.fakeFallingBlock(state, x, groundAt(x, z) + up, z);
        if (e != null) { temp.add(e); tempLife.add(100000); }
        return e;
    }

    /** A bed on the floor near you, along the way you face. */
    static void bed(net.minecraft.block.Block color, double fwd, double side) {
        MinecraftClient mc = MinecraftClient.getInstance();
        net.minecraft.util.math.Direction d = mc.player.getHorizontalFacing();
        BlockState foot = color.getDefaultState().with(net.minecraft.block.BedBlock.FACING, d).with(net.minecraft.block.BedBlock.PART, net.minecraft.block.enums.BedPart.FOOT);
        BlockState head = foot.with(net.minecraft.block.BedBlock.PART, net.minecraft.block.enums.BedPart.HEAD);
        Vec3d p = at(fwd, 0, side);
        double x = Math.floor(p.x) + 0.5, z = Math.floor(p.z) + 0.5, y = groundAt(x, z);
        net.minecraft.util.math.BlockPos fp = net.minecraft.util.math.BlockPos.ofFloored(x, y + 0.01, z);
        // beds are drawn like chests, so they have to be real (client-only) blocks; put back when the intro ends
        if (ghost(fp, foot)) ghost(fp.offset(d), head);
    }

    /** Client-only blocks the intro put in the world, and what was there before. */
    private static final java.util.Map<net.minecraft.util.math.BlockPos, BlockState> ghosts = new java.util.LinkedHashMap<>();

    static boolean ghost(net.minecraft.util.math.BlockPos pos, BlockState state) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || ghosts.containsKey(pos)) return false;
        BlockState old = mc.world.getBlockState(pos);
        if (!old.isAir() && !old.isReplaceable()) return false;
        if (mc.player.getBoundingBox().intersects(new net.minecraft.util.math.Box(pos))) return false;
        ghosts.put(pos.toImmutable(), old);
        mc.world.setBlockState(pos, state, 2);
        return true;
    }

    private static void clearGhosts(boolean poof) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world != null) for (var e : ghosts.entrySet()) {
            if (poof) particles(new BlockStateParticleEffect(ParticleTypes.BLOCK, mc.world.getBlockState(e.getKey())), Vec3d.ofCenter(e.getKey()), 12, 0.9, 0.15);
            mc.world.setBlockState(e.getKey(), e.getValue(), 2);
        }
        ghosts.clear();
    }

    /** A portal frame standing behind you (back blocks), 4 wide and 5 tall, filled with inner. */
    static void portalFrame(net.minecraft.block.Block frame, BlockState inner, int back) {
        MinecraftClient mc = MinecraftClient.getInstance();
        net.minecraft.util.math.Direction d = mc.player.getHorizontalFacing(), r = d.rotateYClockwise();
        net.minecraft.util.math.BlockPos base = mc.player.getBlockPos().offset(d.getOpposite(), back);
        double y0 = groundAt(base.getX() + 0.5, base.getZ() + 0.5);
        if (inner.contains(net.minecraft.block.NetherPortalBlock.AXIS)) inner = inner.with(net.minecraft.block.NetherPortalBlock.AXIS, r.getAxis());
        for (int i = -2; i <= 1; i++) for (int j = 0; j < 5; j++) {
            boolean edge = i == -2 || i == 1 || j == 0 || j == 4;
            net.minecraft.util.math.BlockPos p = base.offset(r, i);
            Entity e = Compat.fakeFallingBlock(edge ? frame.getDefaultState() : inner, p.getX() + 0.5, y0 + j, p.getZ() + 0.5);
            if (e != null) { temp.add(e); tempLife.add(100000); }
        }
    }

    /** A random intro (only your favourites if you starred some). */
    static int pick() {
        Settings st = Settings.get();
        if (st.introPick >= 0) return st.introPick;
        List<Integer> favs = new ArrayList<>();
        for (int i = 0; i < Intro.ALL.size(); i++) if (st.introFavs.contains(Intro.ALL.get(i).name)) favs.add(i);
        return favs.isEmpty() ? R.nextInt(Intro.ALL.size()) : favs.get(R.nextInt(favs.size()));
    }

    /** Removes placed blocks early (e.g. ice shattering), with block bits flying. */
    static void breakPlaced() {
        clearGhosts(true);
        for (int i = temp.size() - 1; i >= 0; i--) {
            if (temp.get(i) instanceof net.minecraft.entity.FallingBlockEntity fb) {
                particles(new BlockStateParticleEffect(ParticleTypes.BLOCK, fb.getBlockState()), new Vec3d(fb.getX(), fb.getY() + 0.5, fb.getZ()), 25, 1, 0.3);
                Compat.removeFake(fb);
                temp.remove(i);
                tempLife.remove(i);
            }
        }
    }

    static void particles(ParticleEffect p, Vec3d c, int n, double spread, double speed) {
        for (int i = 0; i < n; i++) {
            Compat.particle(p, c.x + (R.nextDouble() - 0.5) * spread, c.y + (R.nextDouble() - 0.5) * spread * 0.6, c.z + (R.nextDouble() - 0.5) * spread,
                    (R.nextDouble() - 0.5) * speed, R.nextDouble() * speed, (R.nextDouble() - 0.5) * speed);
        }
    }

    static void ring(ParticleEffect p, Vec3d c, int n, double radius, double speed) {
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            Compat.particle(p, c.x + Math.cos(a) * radius, c.y, c.z + Math.sin(a) * radius, Math.cos(a) * speed, 0.02, Math.sin(a) * speed);
        }
    }

    /** Drops a block from the sky onto a spot near you; onLand runs when it hits. */
    static Faller drop(BlockState state, double fwd, double side, double height, double speed, Runnable onLand) {
        Vec3d p = at(fwd, 0, side);
        double ground = groundAt(p.x, p.z);
        Faller f = new Faller();
        f.state = state;
        f.x = Math.floor(p.x) + 0.5;
        f.z = Math.floor(p.z) + 0.5;
        f.ground = ground;
        f.y0 = ground + height;
        f.speed = speed;
        f.onLand = onLand;
        f.stay = 160;
        f.e = Compat.fakeFallingBlock(state, f.x, f.y0, f.z);
        if (f.e == null) return null;
        fallers.add(f);
        return f;
    }

    /** The usual landing: dust of that block, a thud and a shake. */
    static Runnable thud(BlockState state, String sound, float strength) {
        return () -> {
            Faller f = landed;
            Vec3d c = f == null ? at(0, 0, 0) : new Vec3d(f.x, f.ground + 0.2, f.z);
            particles(new BlockStateParticleEffect(ParticleTypes.BLOCK, state), c, (int) (40 * strength), 1.6, 0.4);
            particles(ParticleTypes.CLOUD, c, (int) (14 * strength), 2.2, 0.12);
            if (strength > 1.2f) particles(ParticleTypes.EXPLOSION, c, 3, 1.5, 0);
            sound(sound, 0.8f + R.nextFloat() * 0.2f, Math.min(1f, 0.6f + strength * 0.3f));
            kick(strength * 0.9f);
        };
    }

    /** The block that just hit the ground (for its landing effect). */
    private static Faller landed;

    static void kick(float amount) { shake = Math.min(2.2f, shake + amount); }

    static void lightning(double fwd, double side) {
        Vec3d p = at(fwd, 0, side);
        Entity e = Compat.fakeLightning(p.x, groundAt(p.x, p.z), p.z);
        if (e != null) { temp.add(e); tempLife.add(30); }
    }

    private static void tickFallers(MinecraftClient mc) {
        for (Iterator<Faller> it = fallers.iterator(); it.hasNext(); ) {
            Faller f = it.next();
            f.age++;
            double y = f.y0 - f.speed * f.age - 0.04 * f.age * f.age;
            if (y <= f.ground || f.age > 400) {
                it.remove();
                // leave it lying where it hit until the intro ends (beds, anvils...)
                f.e.setPosition(f.x, f.ground, f.z);
                temp.add(f.e);
                tempLife.add(f.stay);
                landed = f;
                if (f.onLand != null) try { f.onLand.run(); } catch (Throwable ignored) {}
                landed = null;
                continue;
            }
            f.e.setPosition(f.x, y, f.z);
            if (f.age % 2 == 0) Compat.particle(ParticleTypes.LARGE_SMOKE, f.x, y + 1.2, f.z, 0, 0.02, 0);
        }
    }

    /** Smoke and fire trail that follows a point (for meteors). */
    static void trail(Vec3d c, boolean fire) {
        for (int i = 0; i < 4; i++) {
            Compat.particle(fire ? ParticleTypes.FLAME : ParticleTypes.CLOUD, c.x + (R.nextDouble() - 0.5) * 0.8, c.y + R.nextDouble(), c.z + (R.nextDouble() - 0.5) * 0.8, 0, 0.1, 0);
            Compat.particle(ParticleTypes.LARGE_SMOKE, c.x + (R.nextDouble() - 0.5), c.y + 1 + R.nextDouble(), c.z + (R.nextDouble() - 0.5), 0, 0.15, 0);
        }
    }
}
