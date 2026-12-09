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
 * "Before joining": when you join a server the intro plays first, over a flying 3D panorama, and only then
 * do you connect. Nobody on the server can hit you while it plays.
 */
public final class PreJoin {
    private PreJoin() {}

    /** The server name shown in the intro while it plays before joining. */
    static String server;
    private static boolean connecting;

    /** Called by the connect mixin. Returns true if the intro screen took over (connect later). */
    public static boolean intercept(Screen parent, String serverName, Runnable connect) {
        Settings st = Settings.get();
        if (connecting || !st.introOn || !st.introBeforeJoin || Boolean.getBoolean("pocketphone.noPreJoin")) return false;
        server = serverName;
        int pick = IntroPlayer.pick();
        MinecraftClient.getInstance().setScreen(new IntroScreen(parent, Intro.ALL.get(pick), () -> {
            connecting = true;
            try {
                IntroPlayer.skipNextJoin = true;
                connect.run();
            } finally {
                connecting = false;
                server = null;
            }
        }));
        return true;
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

        IntroScreen(Screen parent, Intro intro, Runnable done) {
            super(Text.literal("Pocket Phone intro"));
            this.parent = parent;
            this.intro = intro;
            this.done = done;
            Item it = HERO.get(intro.name);
            this.hero = new ItemStack(it == null ? Items.GRASS_BLOCK : it);
        }

        private float time() { return (System.nanoTime() - start) / 1e9f; }

        private void finish() {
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
            Compat.panorama(ctx, MathHelper.clamp(pitch * 0.6f, -60, 60), yaw + t * 6);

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
            Gfx.text(ctx, "Joining " + Intro.serverName() + " after the intro…", w / 2f, h - 24, 0xCCFFFFFF, 0.8f, true, true);
            Gfx.text(ctx, "Press any key to skip", w / 2f, h - 13, 0x80FFFFFF, 0.7f, true, true);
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
