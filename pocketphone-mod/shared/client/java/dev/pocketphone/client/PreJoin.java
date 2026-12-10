package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import dev.pocketphone.compat.VersionScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.Map;

/**
 * Joining a server: the intro plays while you connect. When the server is ready to let you in, the mod holds the
 * last step of joining until the intro ends, so you are not in the world yet: nobody can see or hit you. The intro
 * plays in a random 3D scene; when it ends (or you press Space) you join.
 */
public final class PreJoin {
    private PreJoin() {}

    /** The server name shown in the intro while it plays. */
    static String server;
    /** The intro playing over the connecting screens, or null. */
    private static IntroScreen show;
    /** The held "you may join now" step from the server, run when the intro ends. */
    private static Runnable held;
    private static boolean releasing;
    private static volatile boolean ended;

    /** Called by the connect mixin. Starts the intro and lets the connection start at the same time. */
    public static boolean intercept(Screen parent, String serverName, Runnable connect) {
        Settings st = Settings.get();
        if (!st.introOn || !st.introBeforeJoin || Boolean.getBoolean("pocketphone.noPreJoin")) return false;
        server = serverName;
        held = null;
        ended = false;
        int pick = IntroPlayer.pick();
        show = new IntroScreen(parent, Intro.ALL.get(pick), () -> ended = true);
        IntroPlayer.skipNextJoin = true;
        dev.pocketphone.PocketPhone.LOG.info("Join intro: {} while connecting to {}", Intro.ALL.get(pick).name, serverName);
        return false;
    }

    /** True while the intro plays over the connecting screens. */
    public static boolean playing() { return show != null; }

    /**
     * Called (on the main thread) when the server says you may join. Returns true if the mod keeps it for later:
     * the intro is still playing.
     */
    public static boolean hold(Runnable resume) {
        if (releasing || show == null) return false;
        held = resume;
        dev.pocketphone.PocketPhone.LOG.info("Join intro: server ready, holding the join until the intro ends");
        return true;
    }

    private static void introDone() {
        show = null;
        Runnable r = held;
        held = null;
        dev.pocketphone.PocketPhone.LOG.info("Join intro: finished, {}", r != null ? "joining now" : "still connecting");
        if (r != null) {
            releasing = true;
            try { r.run(); } catch (Throwable t) { dev.pocketphone.PocketPhone.LOG.warn("Join after intro failed", t); }
            finally { releasing = false; }
        }
        server = null;
    }

    /** Draws the intro instead of the "Connecting…" screen. */
    public static void renderOver(DrawContext ctx, float delta) {
        if (show != null) show.render(ctx, 0, 0, delta);
    }

    private static boolean spaceWas;

    /** Every client tick: skip with Space, give up if the connection failed or was cancelled. */
    public static void tick(MinecraftClient mc) {
        if (show == null) return;
        if (ended) { ended = false; introDone(); return; }
        Screen s = mc.currentScreen;
        if (s instanceof net.minecraft.client.gui.screen.DisconnectedScreen || s instanceof net.minecraft.client.gui.screen.TitleScreen
                || s instanceof net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen) {
            // connection failed or cancelled: nothing to hold any more
            show = null; held = null; server = null;
            IntroPlayer.skipNextJoin = false;
            return;
        }
        if (mc.world != null && held == null && s == null) { show = null; server = null; return; } // joined without a hold
        boolean space = Compat.keyDown(GLFW.GLFW_KEY_SPACE) || Compat.keyDown(GLFW.GLFW_KEY_ENTER);
        if (space && !spaceWas && show.time() > 0.5f) show.finish();
        spaceWas = space;
    }

    /** A block or item for each intro that falls onto the screen in the "before joining" version. */
    private static final Map<String, Item> HERO = Map.ofEntries(
            Map.entry("Meteor", Items.MAGMA_BLOCK), Map.entry("Wake Up", Items.RED_BED), Map.entry("Glitch Boot", Items.COMMAND_BLOCK),
            Map.entry("Anvil Strike", Items.ANVIL), Map.entry("Thunderstrike", Items.LIGHTNING_ROD), Map.entry("Orbit Reveal", Items.COMPASS),
            Map.entry("Satellite", Items.RECOVERY_COMPASS), Map.entry("Ender Warp", Items.ENDER_PEARL), Map.entry("Nether Rift", Items.OBSIDIAN),
            Map.entry("Drone Flyby", Items.PHANTOM_MEMBRANE), Map.entry("Movie Opening", Items.PAINTING), Map.entry("TNT Delivery", Items.TNT),
            Map.entry("Diamond Rain", Items.DIAMOND_BLOCK), Map.entry("Monolith", Items.CRYING_OBSIDIAN), Map.entry("Beacon", Items.BEACON),
            Map.entry("Skyfall", Items.FEATHER), Map.entry("Photo Shoot", Items.SPYGLASS), Map.entry("Code Rain", Items.REPEATING_COMMAND_BLOCK),
            Map.entry("Rewind", Items.CLOCK), Map.entry("Heartbeat", Items.REDSTONE_BLOCK), Map.entry("Deep Dark", Items.SCULK_SHRIEKER),
            Map.entry("Totem Revive", Items.TOTEM_OF_UNDYING), Map.entry("Elytra Dive", Items.ELYTRA), Map.entry("Falling Star", Items.GOLD_BLOCK),
            Map.entry("Magma Comet", Items.MAGMA_BLOCK), Map.entry("Frozen", Items.PACKED_ICE), Map.entry("Dream", Items.PINK_BED),
            Map.entry("Channel Surf", Items.JUKEBOX), Map.entry("Bass Drop", Items.NOTE_BLOCK), Map.entry("Void Gate", Items.END_PORTAL_FRAME));

    /** The intro screen itself. */
    static final class IntroScreen extends VersionScreen {
        private final Screen parent;
        private final Intro intro;
        private final Runnable done;
        private final long start = System.nanoTime();
        private int nextEvent;
        private boolean finished;
        private final ItemStack hero;
        private final float[][] sparks = new float[40][4];
        private static final int[][] SCENES = {{0, 0x30FFFFFF}, {0x40FF7043, 0x60FF8A65}, {0x80081030, 0x900A0F2A},
                {0x3000B0FF, 0x4040C4FF}, {0x60B71C1C, 0x70FF5722}, {0x604A148C, 0x70120020}};
        private final float yaw0 = IntroPlayer.R.nextFloat() * 360;
        private final int sceneIdx = IntroPlayer.R.nextInt(SCENES.length);
        private final int scene = SCENES[sceneIdx][0], sceneSky = SCENES[sceneIdx][1];

        IntroScreen(Screen parent, Intro intro, Runnable done) {
            super(Text.literal("Pocket Phone intro"));
            this.parent = parent;
            this.intro = intro;
            this.done = done;
            Item it = HERO.get(intro.name);
            this.hero = new ItemStack(it == null ? Items.GRASS_BLOCK : it);
        }

        float time() { return (System.nanoTime() - start) / 1e9f; }

        void finish() {
            if (finished) return;
            finished = true;
            done.run();
        }

        @Override
        public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {}

        @Override
        public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
            float t = time();
            if (t >= intro.len - 0.2f) { finish(); return; }
            // sounds (world things like falling blocks can't happen yet and are skipped)
            while (nextEvent < intro.events.size() && intro.events.get(nextEvent).t() <= t) {
                try { intro.events.get(nextEvent).run().run(); } catch (Throwable ignored) {}
                nextEvent++;
            }
            int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
            // 3D: fly the panorama camera along the intro's path
            Intro.Shot s = intro.path.at(Math.min(t, intro.len), intro.len);
            float yaw, pitch;
            if (s.look()) {
                yaw = (float) Math.toDegrees(Math.atan2(s.side(), -s.fwd())) + s.yaw();
                pitch = (float) Math.toDegrees(Math.atan2(s.up() - 0.4, Math.max(0.1, Math.hypot(s.fwd(), s.side()))));
            } else {
                yaw = s.yaw();
                pitch = s.pitch();
            }
            float shake = IntroPlayer.shake * IntroPlayer.shake + intro.shakeAt(t);
            IntroPlayer.shake = Math.max(0, IntroPlayer.shake - 0.02f);
            yaw += (float) Math.sin(t * 61.7) * 2 * shake;
            pitch += (float) Math.sin(t * 43.9) * 2 * shake;
            Compat.panorama(ctx, MathHelper.clamp(pitch * 0.6f, -60, 60), yaw0 + yaw + t * 6);
            // a random world each time: daytime, sunset, night, ocean, nether or the end
            if ((scene >>> 24) != 0) ctx.fill(0, 0, w, h, scene);
            ctx.fillGradient(0, 0, w, h / 3, sceneSky, 0);

            // the intro's own block falls onto the screen, spinning, and smashes
            float fall = MathHelper.clamp((t - 0.4f) / 1.6f, 0, 1);
            float ease = fall * fall;
            float cx = w / 2f, cy = MathHelper.lerp(ease, -40, h * 0.52f);
            float size = 3.5f + 1.5f * (float) Math.sin(t * 2);
            if (fall >= 1 && sparks[0][3] == 0) {
                for (float[] sp : sparks) {
                    double a = IntroPlayer.R.nextDouble() * Math.PI * 2, v = 1 + IntroPlayer.R.nextDouble() * 4;
                    sp[0] = cx; sp[1] = cy + 20; sp[2] = (float) (Math.cos(a) * v); sp[3] = (float) (Math.sin(a) * v - 2);
                }
                IntroPlayer.kick(1.5f);
                IntroPlayer.own("impact", 1f, 0.9f);
            }
            for (float[] sp : sparks) {
                if (sp[3] == 0) break;
                sp[0] += sp[2]; sp[1] += sp[3]; sp[3] += 0.12f; sp[2] *= 0.98f;
                ctx.fill((int) sp[0], (int) sp[1], (int) sp[0] + 2, (int) sp[1] + 2, 0xFFFFE0A0);
            }
            Compat.push(ctx);
            Compat.translate(ctx, cx, cy);
            Compat.rotate(ctx, fall < 1 ? t * 260 : (float) Math.sin(t * 3) * 6);
            Compat.scale(ctx, size, size);
            ctx.drawItem(hero, -8, -8);
            Compat.pop(ctx);

            // the intro's screen effects
            float fadeOut = 1 - MathHelper.clamp((t - (intro.len - 0.7f)) / 0.5f, 0, 1);
            for (Intro.Ov ov : intro.overlays) {
                if (t < ov.from() || t > ov.to()) continue;
                float local = (t - ov.from()) / Math.max(1e-3f, ov.to() - ov.from());
                try { ov.draw().draw(ctx, w, h, t, local, fadeOut); } catch (Throwable ignored) {}
            }
            String status = held != null ? "Connected to " + Intro.serverName() + " · you join when the intro ends"
                    : "Connecting to " + Intro.serverName() + "…";
            Gfx.text(ctx, status, w / 2f, h - 24, 0xCCFFFFFF, 0.8f, true, true);
            Gfx.text(ctx, "Press Space to skip", w / 2f, h - 13, 0x80FFFFFF, 0.7f, true, true);
        }

        @Override
        public boolean shouldCloseOnEsc() { return false; }

        @Override
        protected boolean onMouseDown(double x, double y, int button) { if (time() > 0.5f) finish(); return true; }
        @Override protected void onMouseUp(double x, double y, int button) {}
        @Override protected void onMouseDrag(double x, double y, int button) {}
        @Override
        protected boolean onKeyDown(int key, int scancode, int modifiers) {
            if (key == GLFW.GLFW_KEY_ESCAPE) { MinecraftClient.getInstance().setScreen(parent); server = null; return true; }
            if (time() > 0.5f) finish();
            return true;
        }
        @Override protected void onKeyUp(int key, int scancode) {}
        @Override protected boolean onChar(String s) { return true; }
    }
}
