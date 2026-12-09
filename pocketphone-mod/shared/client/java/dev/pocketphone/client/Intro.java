package dev.pocketphone.client;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import static dev.pocketphone.client.IntroPlayer.R;

/**
 * The 30 join intros. Each one is a camera path (relative to your eyes and the way you face), a list of timed
 * events (sounds, falling blocks, lightning, particles) and screen effects drawn over the game.
 */
final class Intro {
    final String name, about;
    final float len;
    final Path path;
    final List<Ev> events = new ArrayList<>();
    final List<Ov> overlays = new ArrayList<>();
    private Shake shake = t -> 0;

    interface Path { Shot at(float t, float len); }
    interface Shake { float at(float t); }
    interface Draw { void draw(DrawContext ctx, int w, int h, float t, float local, float fadeOut); }
    record Shot(double fwd, double up, double side, float yaw, float pitch, float roll, float fov, boolean look, boolean self) {}
    record Ev(float t, Runnable run) {}
    record Ov(float from, float to, Draw draw) {}
    /** A camera key: seconds, forward/up/side from your eyes, yaw (offset, or extra when looking at you), pitch, roll, zoom. */
    record Key(float t, double fwd, double up, double side, float yaw, float pitch, float roll, float fov, boolean look, boolean self) {}

    private Intro(String name, String about, float len, Path path) {
        this.name = name;
        this.about = about;
        this.len = len;
        this.path = path;
    }

    float shakeAt(float t) { return shake.at(t); }

    private Intro on(float t, Runnable r) { events.add(new Ev(t, r)); return this; }
    private Intro fx(float from, float to, Draw d) { overlays.add(new Ov(from, to, d)); return this; }
    private Intro shake(Shake s) { shake = s; return this; }
    private Intro done() { events.sort(Comparator.comparingDouble(Ev::t)); return this; }

    // ------------------------------------------------------------------ camera paths

    static Key k(float t, double fwd, double up, double side, float yaw, float pitch, float roll, float fov) {
        return new Key(t, fwd, up, side, yaw, pitch, roll, fov, false, false);
    }

    /** Same, but the camera looks at you (and your body is shown). */
    static Key look(float t, double fwd, double up, double side, float roll, float fov) {
        return new Key(t, fwd, up, side, 0, 0, roll, fov, true, true);
    }

    static Key eyes(float t) { return k(t, 0, 0, 0, 0, 0, 0, 1); }

    private static double cr(double p0, double p1, double p2, double p3, double u) {
        double u2 = u * u, u3 = u2 * u;
        return 0.5 * (2 * p1 + (-p0 + p2) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u2 + (-p0 + 3 * p1 - 3 * p2 + p3) * u3);
    }

    /** Smooth spline through the keys. */
    static Path keys(Key... ks) {
        return (t, len) -> {
            if (t <= ks[0].t()) return shot(ks[0], ks[0], ks[0], ks[0], 0);
            for (int i = 0; i < ks.length - 1; i++) {
                Key a = ks[i], b = ks[i + 1];
                if (t <= b.t()) {
                    float u = (t - a.t()) / Math.max(1e-3f, b.t() - a.t());
                    return shot(ks[Math.max(0, i - 1)], a, b, ks[Math.min(ks.length - 1, i + 2)], u);
                }
            }
            Key last = ks[ks.length - 1];
            return shot(last, last, last, last, 0);
        };
    }

    private static Shot shot(Key p0, Key a, Key b, Key p3, float u) {
        return new Shot(cr(p0.fwd(), a.fwd(), b.fwd(), p3.fwd(), u), cr(p0.up(), a.up(), b.up(), p3.up(), u),
                cr(p0.side(), a.side(), b.side(), p3.side(), u),
                (float) cr(p0.yaw(), a.yaw(), b.yaw(), p3.yaw(), u), (float) cr(p0.pitch(), a.pitch(), b.pitch(), p3.pitch(), u),
                (float) cr(p0.roll(), a.roll(), b.roll(), p3.roll(), u), (float) cr(p0.fov(), a.fov(), b.fov(), p3.fov(), u),
                u < 0.5f ? a.look() : b.look(), u < 0.5f ? a.self() : b.self());
    }

    /** Circles around you while looking at you. */
    static Path orbit(double r0, double r1, double h0, double h1, float turns, float fov) {
        return (t, len) -> {
            float u = Math.min(1, t / Math.max(0.1f, len - 1.1f));
            float e = u * u * (3 - 2 * u);
            double ang = Math.PI * 2 * turns * e + Math.PI;
            double r = MathHelper.lerp(e, r0, r1), h = MathHelper.lerp(e, h0, h1);
            return new Shot(Math.cos(ang) * r, h, Math.sin(ang) * r, 0, 0, 0, fov, true, true);
        };
    }

    /** Spirals down from the sky to your eyes. */
    static Path spiral(double height, double radius, float turns, float rollAmt) {
        return (t, len) -> {
            float u = Math.min(1, t / Math.max(0.1f, len - 1.1f));
            float e = 1 - (1 - u) * (1 - u);
            double ang = Math.PI * 2 * turns * e;
            double r = radius * (1 - e);
            return new Shot(Math.cos(ang) * r, height * (1 - e), Math.sin(ang) * r, (float) Math.toDegrees(ang) * 0.3f,
                    MathHelper.lerp(e, 70, 5), (float) Math.sin(ang * 2) * rollAmt * (1 - e), 1.2f - 0.2f * e, false, false);
        };
    }

    // ------------------------------------------------------------------ screen effects

    static int a(int rgb, float alpha) {
        return (MathHelper.clamp((int) (alpha * 255), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    static float ease(float x) { x = MathHelper.clamp(x, 0, 1); return x * x * (3 - 2 * x); }

    static Draw fadeFrom(int rgb) { return (c, w, h, t, l, f) -> c.fill(0, 0, w, h, a(rgb, 1 - ease(l))); }
    static Draw fadeTo(int rgb) { return (c, w, h, t, l, f) -> c.fill(0, 0, w, h, a(rgb, ease(l))); }
    static Draw hold(int rgb) { return (c, w, h, t, l, f) -> c.fill(0, 0, w, h, a(rgb, 1)); }
    static Draw flash(int rgb) { return (c, w, h, t, l, f) -> c.fill(0, 0, w, h, a(rgb, (1 - l) * (1 - l))); }

    static Draw tint(int rgb, float max) {
        return (c, w, h, t, l, f) -> c.fill(0, 0, w, h, a(rgb, max * Math.min(1, Math.min(l * 4, (1 - l) * 4)) * f));
    }

    static Draw vignette(int rgb, float max) {
        return (c, w, h, t, l, f) -> vig(c, w, h, rgb, max * Math.min(1, Math.min(l * 3, (1 - l) * 3)) * f);
    }

    static void vig(DrawContext c, int w, int h, int rgb, float al) {
        if (al <= 0.01f) return;
        int bh = h / 4, bw = w / 5;
        c.fillGradient(0, 0, w, bh, a(rgb, al), a(rgb, 0));
        c.fillGradient(0, h - bh, w, h, a(rgb, 0), a(rgb, al));
        for (int i = 0; i < 8; i++) {
            float s = al * (1 - i / 8f);
            int x0 = bw * i / 8, x1 = bw * (i + 1) / 8;
            c.fill(x0, 0, x1, h, a(rgb, s * 0.5f));
            c.fill(w - x1, 0, w - x0, h, a(rgb, s * 0.5f));
        }
    }

    static Draw pulse(int rgb, float period, float max) {
        return (c, w, h, t, l, f) -> {
            float p = (t % period) / period;
            float beat = (float) (Math.exp(-p * 9) + 0.6 * Math.exp(-Math.max(0, p - 0.25) * 9) * (p > 0.25 ? 1 : 0));
            vig(c, w, h, rgb, Math.min(1, beat) * max * f);
        };
    }

    static Draw letterbox() {
        return (c, w, h, t, l, f) -> {
            int bar = (int) (h * 0.12f * Math.min(1, Math.min(l * 5, (1 - l) * 5)));
            c.fill(0, 0, w, bar, 0xFF000000);
            c.fill(0, h - bar, w, h, 0xFF000000);
        };
    }

    static Draw glitch(float strength) {
        return (c, w, h, t, l, f) -> {
            float s = strength * f;
            int n = (int) (6 + 22 * s);
            for (int i = 0; i < n; i++) {
                int y = R.nextInt(Math.max(1, h)), hh = 1 + R.nextInt(1 + (int) (8 * s)), off = (int) ((R.nextFloat() - 0.5f) * 60 * s);
                int col = switch (R.nextInt(4)) { case 0 -> 0x00FFFF; case 1 -> 0xFF00FF; case 2 -> 0xFFFFFF; default -> 0x000000; };
                int x0 = R.nextInt(Math.max(1, w / 2)) + off;
                c.fill(x0, y, x0 + R.nextInt(Math.max(1, w / 2)) + 20, y + hh, a(col, 0.25f + 0.5f * R.nextFloat() * s));
            }
            if (R.nextFloat() < 0.25f * s) c.fill(0, 0, w, h, a(R.nextBoolean() ? 0x00FFFF : 0xFF0044, 0.08f * s));
            if (R.nextFloat() < 0.12f * s) { int y = R.nextInt(Math.max(1, h)); c.fill(0, y, w, y + 10 + R.nextInt(30), a(0x000000, 0.7f)); }
        };
    }

    static Draw scanlines(float al) {
        return (c, w, h, t, l, f) -> { for (int y = (int) (t * 30) % 3; y < h; y += 3) c.fill(0, y, w, y + 1, a(0x000000, al * f)); };
    }

    static Draw noise(float al) {
        return (c, w, h, t, l, f) -> {
            int cell = 5;
            for (int i = 0; i < 1400; i++) {
                int x = R.nextInt(Math.max(1, w / cell)) * cell, y = R.nextInt(Math.max(1, h / cell)) * cell, g = R.nextInt(256);
                c.fill(x, y, x + cell, y + cell, a(g << 16 | g << 8 | g, al * f));
            }
        };
    }

    /** Your eyes opening with a few blinks. */
    static Draw eyelids(int blinks) {
        return (c, w, h, t, l, f) -> {
            float open;
            float seg = l * (blinks + 1);
            int i = (int) seg;
            float u = seg - i;
            float peak = i >= blinks ? 1f : 0.25f + 0.5f * i / Math.max(1, blinks);
            open = i >= blinks ? ease(u * 1.5f) : (float) Math.sin(Math.PI * u) * peak;
            int lid = (int) (h / 2f * (1 - open));
            for (int k = 0; k < 6; k++) { // soft curved edge
                int inset = (int) (w * 0.08f * (k / 6f) * (k / 6f));
                int step = Math.max(1, h / 60);
                c.fill(inset, lid + k * step, w - inset, lid + (k + 1) * step, a(0x000000, 0.85f - k * 0.13f));
                c.fill(inset, h - lid - (k + 1) * step, w - inset, h - lid - k * step, a(0x000000, 0.85f - k * 0.13f));
            }
            c.fill(0, 0, w, lid, 0xFF000000);
            c.fill(0, h - lid, w, h, 0xFF000000);
            c.fill(0, 0, w, h, a(0x000000, 0.35f * (1 - open)));
        };
    }

    static Draw title(String top, String sub, int color) {
        return (c, w, h, t, l, f) -> {
            float al = Math.min(1, Math.min(l * 4, (1 - l) * 4)) * f;
            if (al <= 0.02f) return;
            float slide = (1 - ease(l * 3)) * 12;
            String s = top.replace("{name}", playerName()).replace("{server}", serverName());
            Gfx.text(c, s, w / 2f, h * 0.38f + slide, a(color, al), 3f, true, true);
            if (sub != null) Gfx.text(c, sub.replace("{name}", playerName()).replace("{server}", serverName()), w / 2f, h * 0.38f + 32 + slide, a(0xDDDDDD, al), 1.2f, true, true);
        };
    }

    static Draw glitchTitle(String text, int color) {
        return (c, w, h, t, l, f) -> {
            float al = Math.min(1, Math.min(l * 6, (1 - l) * 4)) * f;
            String s = text.replace("{name}", playerName()).replace("{server}", serverName());
            float jx = R.nextFloat() < 0.3f ? (R.nextFloat() - 0.5f) * 8 : 0;
            Gfx.text(c, s, w / 2f + jx - 2, h * 0.42f, a(0xFF0044, al * 0.7f), 3f, true, false);
            Gfx.text(c, s, w / 2f + jx + 2, h * 0.42f, a(0x00FFFF, al * 0.7f), 3f, true, false);
            Gfx.text(c, s, w / 2f + jx, h * 0.42f, a(color, al), 3f, true, false);
        };
    }

    static Draw terminal(String... lines) {
        return (c, w, h, t, l, f) -> {
            int total = 0;
            for (String s : lines) total += s.length();
            int shown = (int) (total * Math.min(1, l * 1.3f));
            int y = (int) (h * 0.25f);
            for (String s : lines) {
                String line = s.replace("{name}", playerName()).replace("{server}", serverName());
                int n = Math.min(line.length(), shown);
                if (n <= 0) break;
                shown -= n;
                String vis = line.substring(0, n) + (shown <= 0 && (t * 3 % 1) < 0.5f ? "_" : "");
                Gfx.text(c, vis, w * 0.12f, y, a(0x33FF66, f), 1.1f, false, true);
                y += 13;
            }
        };
    }

    static Draw codeRain() {
        return (c, w, h, t, l, f) -> {
            String chars = "01アイウエオカキクケコ#$%&<>/\\";
            int cols = w / 10;
            for (int i = 0; i < cols; i++) {
                float speed = 40 + (i * 37 % 60);
                float head = (t * speed + i * 53) % (h + 120) - 60;
                for (int j = 0; j < 12; j++) {
                    float y = head - j * 10;
                    if (y < -10 || y > h) continue;
                    char ch = chars.charAt((i * 7 + j * 13 + (int) (t * 12)) % chars.length());
                    Gfx.text(c, String.valueOf(ch), i * 10 + 5, y, a(j == 0 ? 0xCCFFCC : 0x22FF55, (1 - j / 12f) * f * 0.9f), 1f, true, false);
                }
            }
        };
    }

    static Draw camcorder(String label, int color) {
        return (c, w, h, t, l, f) -> {
            int col = a(0xFFFFFF, 0.85f * f), m = 14, len = 18;
            c.fill(m, m, m + len, m + 2, col); c.fill(m, m, m + 2, m + len, col);
            c.fill(w - m - len, m, w - m, m + 2, col); c.fill(w - m - 2, m, w - m, m + len, col);
            c.fill(m, h - m - 2, m + len, h - m, col); c.fill(m, h - m - len, m + 2, h - m, col);
            c.fill(w - m - len, h - m - 2, w - m, h - m, col); c.fill(w - m - 2, h - m - len, w - m, h - m, col);
            if ((t * 2 % 1) < 0.6f) Gfx.fillCircle(c, m + 30, m + 12, 3, a(0xFF2020, f));
            Gfx.text(c, label, m + 38, m + 8, a(color, f), 1f, false, true);
            int secs = (int) (t * 100);
            Gfx.text(c, String.format("00:%02d:%02d", secs / 100, secs % 100), w - m - 60, m + 8, col, 1f, false, true);
        };
    }

    static Draw reticle(String label) {
        return (c, w, h, t, l, f) -> {
            int cx = w / 2, cy = h / 2;
            float sz = 30 + 40 * (1 - ease(l * 1.6f));
            int col = a(0xFF3B30, f);
            int s = (int) sz;
            c.fill(cx - s, cy - s, cx - s + 10, cy - s + 2, col); c.fill(cx - s, cy - s, cx - s + 2, cy - s + 10, col);
            c.fill(cx + s - 10, cy - s, cx + s, cy - s + 2, col); c.fill(cx + s - 2, cy - s, cx + s, cy - s + 10, col);
            c.fill(cx - s, cy + s - 2, cx - s + 10, cy + s, col); c.fill(cx - s, cy + s - 10, cx - s + 2, cy + s, col);
            c.fill(cx + s - 10, cy + s - 2, cx + s, cy + s, col); c.fill(cx + s - 2, cy + s - 10, cx + s, cy + s, col);
            c.fill(cx - 1, cy - 4, cx + 1, cy + 4, col); c.fill(cx - 4, cy - 1, cx + 4, cy + 1, col);
            if (l > 0.55f && (t * 4 % 1) < 0.7f) Gfx.text(c, label, cx, cy + s + 6, col, 1.2f, true, true);
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player != null) Gfx.text(c, String.format("X %d  Y %d  Z %d", mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()),
                    cx, cy - s - 14, a(0xFFFFFF, f * 0.8f), 0.9f, true, true);
        };
    }

    static Draw vhs(String label) {
        return (c, w, h, t, l, f) -> {
            Gfx.text(c, label, 20, 20, a(0xFFFFFF, f), 1.6f, false, true);
            int band = (int) ((t * 90) % (h + 40)) - 20;
            c.fill(0, band, w, band + 14, a(0xFFFFFF, 0.08f * f));
            for (int y = 0; y < h; y += 2) c.fill(0, y, w, y + 1, a(0x000000, 0.18f * f));
        };
    }

    static Draw frost() {
        return (c, w, h, t, l, f) -> {
            float al = Math.min(1, (1 - l) * 2) * f;
            vig(c, w, h, 0xCFEFFF, 0.8f * al);
            java.util.Random r = new java.util.Random(42);
            for (int i = 0; i < 14; i++) {
                int x = r.nextInt(Math.max(1, w)), y = r.nextInt(Math.max(1, h));
                for (int k = 0; k < 10; k++) {
                    int nx = x + r.nextInt(31) - 15, ny = y + r.nextInt(31) - 15;
                    line(c, x, y, nx, ny, a(0xFFFFFF, 0.6f * al));
                    x = nx; y = ny;
                }
            }
        };
    }

    static void line(DrawContext c, int x0, int y0, int x1, int y1, int col) {
        int n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= n; i++) {
            int x = x0 + (x1 - x0) * i / Math.max(1, n), y = y0 + (y1 - y0) * i / Math.max(1, n);
            c.fill(x, y, x + 1, y + 1, col);
        }
    }

    static String playerName() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player == null ? mc.getSession().getUsername() : mc.player.getName().getString();
    }

    static String serverName() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (PreJoin.server != null) return PreJoin.server;
        if (mc.getCurrentServerEntry() != null) return mc.getCurrentServerEntry().name;
        return mc.isInSingleplayer() ? "Singleplayer" : "Minecraft";
    }

    // ------------------------------------------------------------------ event helpers

    static BlockState b(net.minecraft.block.Block block) { return block.getDefaultState(); }

    private Intro trailFrom(float t0, float t1, double startUp, double endUp, boolean fire) {
        for (float t = t0; t < t1; t += 0.12f) {
            float u = (t - t0) / (t1 - t0);
            double up = MathHelper.lerp(u * u, startUp, endUp);
            on(t, () -> IntroPlayer.trail(IntroPlayer.at(0, up, 0), fire));
        }
        return this;
    }

    /** Repeats r every step seconds between t0 and t1 (rain, sparks, smoke...). */
    private Intro every(float t0, float t1, float step, Runnable r) {
        for (float t = t0; t < t1; t += step) on(t, r);
        return this;
    }

    private Intro boom(float t, float strength) {
        return on(t, () -> {
            Vec3d p = IntroPlayer.at(0, 0.3, 0);
            IntroPlayer.particles(ParticleTypes.EXPLOSION_EMITTER, p, 1, 0, 0);
            IntroPlayer.particles(ParticleTypes.EXPLOSION, p, 6, 4, 0);
            IntroPlayer.ring(ParticleTypes.CLOUD, p, 40, 1.5, 0.35);
            IntroPlayer.own("impact", 1f, 1f);
            IntroPlayer.sound("entity.generic.explode", 0.7f, 0.8f);
            IntroPlayer.kick(strength);
        });
    }

    // ------------------------------------------------------------------ the intros

    static final List<Intro> ALL = new ArrayList<>();

    static Intro add(Intro i) { ALL.add(i.done()); return i; }

    static {
        // 1 Meteor: you fall from space, burning, and crash into the ground leaving a burning crater
        add(new Intro("Meteor", "Fall from the sky in flames and crash into a burning crater", 8.5f, keys(
                k(0, 0, 160, 0, 0, 88, 0, 1.4f), k(2.5f, 0, 80, 0, 120, 85, 40, 1.5f), k(4.6f, 0, 3, 0, 300, 80, 90, 1.6f),
                k(4.8f, 0, -0.9, 0, 320, 20, 85, 1.1f), look(6.2f, 4, 2.5, 3, 10, 1f), look(7.2f, 2, 1.2, 1.5, 0, 1f), eyes(8.5f)))
                .on(0, () -> { IntroPlayer.own("fall", 1f, 1f); IntroPlayer.own("whoosh", 0.7f, 0.8f); })
                .trailFrom(0, 4.6f, 158, 2, true)
                .on(4.7f, () -> {
                    Vec3d p = IntroPlayer.at(0, 0.2, 0);
                    IntroPlayer.particles(ParticleTypes.EXPLOSION_EMITTER, p, 2, 1, 0);
                    IntroPlayer.ring(ParticleTypes.FLAME, p, 60, 1.2, 0.45);
                    IntroPlayer.ring(ParticleTypes.LARGE_SMOKE, p, 40, 2, 0.25);
                    IntroPlayer.particles(ParticleTypes.LAVA, p, 35, 3, 0.5);
                    IntroPlayer.own("impact", 0.9f, 1f);
                    IntroPlayer.sound("entity.generic.explode", 0.6f, 1f);
                    IntroPlayer.kick(2.2f);
                    // the crater: glowing magma, blackstone and fire around you
                    double[][] c = {{1.5, 0}, {-1.5, 0}, {0, 1.5}, {0, -1.5}, {1.5, 1.5}, {-1.5, -1.5}, {1.5, -1.5}, {-1.5, 1.5}};
                    for (int i = 0; i < c.length; i++) IntroPlayer.place(b(i % 3 == 0 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE), c[i][0], -0.85, c[i][1]);
                    for (int i = 0; i < 4; i++) IntroPlayer.place(b(Blocks.FIRE), c[i * 2][0] * 1.7, 0, c[i * 2][1] * 1.7);
                })
                .every(4.8f, 8f, 0.25f, () -> IntroPlayer.particles(ParticleTypes.SMOKE, IntroPlayer.at(0, 0.3, 0), 6, 3, 0.05))
                .on(5.4f, () -> IntroPlayer.own("heartbeat", 1f, 0.9f))
                .on(6.4f, () -> IntroPlayer.own("heartbeat", 0.95f, 0.7f))
                .fx(0, 0.7f, fadeFrom(0x000000)).fx(0.5f, 4.7f, tint(0xFF6A00, 0.35f)).fx(3.5f, 4.7f, vignette(0xFF3300, 0.8f))
                .fx(4.65f, 5.6f, flash(0xFFFFFF)).fx(4.6f, 5.3f, glitch(1f)).fx(4.8f, 8.5f, vignette(0x401000, 0.5f))
                .shake(t -> t < 4.7f ? (t / 4.7f) * (t / 4.7f) * 1.1f : 0));

        // 2 Wake up: fly down from above onto your bed, then wake up in it
        add(new Intro("Wake Up", "Fly down onto your bed and wake up", 8f, keys(
                k(0, 1.5, 10, 0, 0, 89, 0, 1.1f), k(2.6f, 1.5, 4, 0, 160, 89, 0, 1.05f), k(4.2f, 1.6, -0.95, 0, 180, -70, 80, 0.9f),
                k(5.6f, 1.4, -0.9, 0, 180, -50, 75, 0.95f), k(6.6f, 0.8, -0.4, 0, 90, -10, 30, 1f), eyes(8)))
                .on(0, () -> IntroPlayer.bed(Blocks.RED_BED, 1.5, 0))
                .on(0.2f, () -> IntroPlayer.own("wake", 1f, 0.9f))
                .on(0.4f, () -> IntroPlayer.particles(ParticleTypes.END_ROD, IntroPlayer.at(1.5, 1.2, 0), 10, 2, 0.01))
                .on(4.2f, () -> IntroPlayer.sound("block.wool.place", 0.8f, 0.8f))
                .on(4.6f, () -> IntroPlayer.own("heartbeat", 0.9f, 0.6f)).on(5.8f, () -> IntroPlayer.own("heartbeat", 0.95f, 0.5f))
                .fx(0, 1f, fadeFrom(0x000000)).fx(0, 4.3f, tint(0x223366, 0.35f)).fx(4.2f, 7.4f, eyelids(3)).fx(4, 8f, vignette(0x000000, 0.6f))
                .fx(1, 3.8f, title("zzz", null, 0xCCDDFF)));

        // 3 Glitch boot: the phone OS boots you into the world while the camera circles you
        add(new Intro("Glitch Boot", "Your world boots up like a glitchy computer", 7.5f, keys(
                look(0, 9, 6, 6, 0, 1.2f), look(2, -6, 4, 7, 0, 1.1f), look(3.6f, -5, 2, -3, 0, 1f), look(5, 2, 1, -1.5, 0, 1f), eyes(7.5f)))
                .on(0, () -> IntroPlayer.own("static", 1f, 0.6f)).on(0.3f, () -> IntroPlayer.own("glitch2", 1f, 0.8f))
                .on(1.0f, () -> IntroPlayer.own("beep", 1f, 0.6f)).on(2.9f, () -> IntroPlayer.own("boot", 1f, 0.9f))
                .on(3.6f, () -> { IntroPlayer.own("glitch1", 1.2f, 0.7f); IntroPlayer.ring(ParticleTypes.ELECTRIC_SPARK, IntroPlayer.at(0, 1, 0), 40, 0.8, 0.3); })
                .every(0, 3.6f, 0.4f, () -> IntroPlayer.particles(ParticleTypes.GLOW, IntroPlayer.at(0, 1, 0), 4, 2.5, 0.05))
                .fx(0, 3.6f, tint(0x000000, 0.85f)).fx(0, 3.4f, terminal("POCKET OS v1.10  ...  booting", "> linking to {server}", "> loading player {name}",
                        "> rendering terrain ............ OK", "> WAKE UP")).fx(0, 3.8f, noise(0.1f)).fx(3.5f, 4.6f, glitch(1f))
                .fx(3.5f, 4.2f, flash(0xFFFFFF)).fx(3.5f, 7.2f, scanlines(0.25f)));

        // 4 Anvil strike: an anvil smashes down right next to you
        add(new Intro("Anvil Strike", "An anvil crashes down beside you", 6.5f, keys(
                look(0, 5, 2.5, 3, 0, 1f), look(1.8f, 4, 1.5, 3.5f, 0, 0.95f), look(3.4f, 3, 1.2, 2.5, 0, 1f), eyes(6.5f)))
                .on(0.3f, () -> IntroPlayer.own("riser", 1.2f, 0.6f))
                .on(0.5f, () -> IntroPlayer.drop(b(Blocks.ANVIL), 1.5, 1.5, 40, 0.4, IntroPlayer.thud(b(Blocks.ANVIL), "block.anvil.land", 1.6f)))
                .fx(0, 0.6f, fadeFrom(0x000000)).fx(0, 6.5f, letterbox()));

        // 5 Lightning: a storm rolls in, bolts hit around you and the last one strikes where you stand
        add(new Intro("Thunderstrike", "A storm: bolts all around, then one strikes you", 7.5f, keys(
                k(0, 0, 40, -10, 0, 60, 0, 1.1f), look(1.4f, 10, 7, 4, 0, 1.05f), look(3, 5, 2.5, 3, 0, 1f), look(4.6f, 3, 1.2, 1.5, 0, 1f), eyes(7.5f)))
                .on(0.2f, () -> IntroPlayer.sound("entity.lightning_bolt.thunder", 0.8f, 0.6f))
                .on(0, () -> IntroPlayer.place(b(Blocks.LIGHTNING_ROD), 1.5, 0, 1.5))
                .every(0, 3f, 0.1f, () -> IntroPlayer.particles(ParticleTypes.FALLING_WATER, IntroPlayer.at(0, 8, 0), 25, 16, 0))
                .on(0.8f, () -> { IntroPlayer.lightning(9, -6); IntroPlayer.sound("entity.lightning_bolt.thunder", 1.2f, 0.5f); })
                .on(1.5f, () -> { IntroPlayer.lightning(-7, 8); IntroPlayer.sound("entity.lightning_bolt.impact", 1.1f, 0.6f); })
                .on(2.2f, () -> { IntroPlayer.lightning(5, 7); IntroPlayer.sound("entity.lightning_bolt.thunder", 0.9f, 0.6f); })
                .on(3.1f, () -> { IntroPlayer.lightning(0, 0); IntroPlayer.lightning(1.5, 1.5); IntroPlayer.sound("entity.lightning_bolt.impact", 1f, 1f); IntroPlayer.kick(1.6f); })
                .on(3.15f, () -> {
                    Vec3d p = IntroPlayer.at(0, 0.3, 0);
                    IntroPlayer.ring(ParticleTypes.ELECTRIC_SPARK, p, 60, 0.8, 0.6);
                    IntroPlayer.ring(ParticleTypes.ELECTRIC_SPARK, p.add(0, 1, 0), 40, 0.5, 0.4);
                    IntroPlayer.particles(ParticleTypes.ELECTRIC_SPARK, IntroPlayer.at(0, 3, 0), 80, 1, 1.2);
                    IntroPlayer.ring(ParticleTypes.LARGE_SMOKE, p, 30, 1.6, 0.12);
                    IntroPlayer.particles(ParticleTypes.WAX_OFF, IntroPlayer.at(1.5, 1, 1.5), 30, 1, 0.4);
                    IntroPlayer.place(b(Blocks.FIRE), 1, 0, -1);
                    IntroPlayer.place(b(Blocks.FIRE), -1, 0, 1);
                })
                .every(3.2f, 6.5f, 0.15f, () -> IntroPlayer.particles(ParticleTypes.ELECTRIC_SPARK, IntroPlayer.at(0, 1, 0), 3, 1.2, 0.2))
                .fx(0, 3.1f, tint(0x0A0A30, 0.55f)).fx(0.8f, 1.0f, flash(0xE8F0FF)).fx(1.5f, 1.7f, flash(0xE8F0FF)).fx(2.2f, 2.4f, flash(0xE8F0FF))
                .fx(3.1f, 3.9f, flash(0xE8F0FF)).fx(3.1f, 3.6f, glitch(0.7f)));

        // 6 Orbit reveal: a slow cinematic circle with your name
        add(new Intro("Orbit Reveal", "A cinematic circle around you with your name", 7.5f, orbit(9, 3, 5, 1.2, 0.75f, 0.95f))
                .on(0.1f, () -> IntroPlayer.own("riser", 0.9f, 0.5f)).on(2.8f, () -> IntroPlayer.own("bassdrop", 1f, 0.9f))
                .fx(0, 0.8f, fadeFrom(0x000000)).fx(0, 7.5f, letterbox()).fx(2.8f, 6, title("{name}", "joined {server}", 0xFFFFFF)));

        // 7 Satellite: zoom from orbit straight down onto you
        add(new Intro("Satellite", "A satellite locks onto you and zooms in", 7f, keys(
                k(0, 0, 220, 0, 0, 90, 0, 1f), k(2.5f, 0, 120, 0, 90, 90, 0, 0.8f), k(4.2f, 0, 12, 0, 180, 88, 0, 0.7f), k(5.4f, 0, 2, 0, 180, 40, 0, 1f), eyes(7)))
                .on(0.2f, () -> IntroPlayer.own("beep", 0.8f, 0.6f)).on(2.6f, () -> IntroPlayer.own("beep", 1.1f, 0.6f))
                .on(3.8f, () -> IntroPlayer.own("whoosh", 1.3f, 0.8f)).on(4.3f, () -> IntroPlayer.own("glitch3", 1f, 0.6f))
                .fx(0, 0.5f, fadeFrom(0x000000)).fx(0, 4.4f, reticle("TARGET LOCKED")).fx(0, 4.5f, scanlines(0.2f)).fx(4.2f, 4.6f, glitch(0.7f)));

        // 8 Ender warp: the camera teleports closer and closer to you in purple jumps
        add(new Intro("Ender Warp", "The camera warps towards you like an enderman", 6.5f, keys(
                look(0, -14, 3, 6, 0, 1.2f), look(0.6f, -14, 3, 6.4, 5, 1.2f), look(0.7f, -9, 2, -5, -5, 1.1f), look(1.3f, -9, 2, -5.4, 0, 1.1f),
                look(1.4f, -5, 2.5, 3, 8, 1.05f), look(2f, -5, 2.5, 3.3, 0, 1.05f), look(2.1f, -2.5, 1.2, -1.5, -6, 1f), look(3.2f, -1.6, 0.8, -0.8, 0, 1f), eyes(6.5f)))
                .on(0, () -> IntroPlayer.own("warp", 1f, 0.9f))
                .on(0.65f, () -> { IntroPlayer.sound("entity.enderman.teleport", 0.8f, 0.9f); IntroPlayer.particles(ParticleTypes.PORTAL, IntroPlayer.at(-14, 4.5, 6), 60, 1.5, 1); })
                .on(1.35f, () -> { IntroPlayer.sound("entity.enderman.teleport", 0.95f, 0.9f); IntroPlayer.particles(ParticleTypes.PORTAL, IntroPlayer.at(-9, 3.5, -5), 60, 1.5, 1); })
                .on(2.05f, () -> { IntroPlayer.sound("entity.enderman.teleport", 1.1f, 1f); IntroPlayer.particles(ParticleTypes.PORTAL, IntroPlayer.at(-5, 4, 3), 60, 1.5, 1); })
                .on(2.2f, () -> IntroPlayer.particles(ParticleTypes.REVERSE_PORTAL, IntroPlayer.at(0, 1, 0), 140, 2, 0.6))
                .every(0, 3f, 0.2f, () -> IntroPlayer.particles(ParticleTypes.PORTAL, IntroPlayer.at(0, 1, 0), 10, 1.2, 0.8))
                .fx(0, 3f, tint(0x7A00FF, 0.4f)).fx(0.6f, 0.8f, glitch(0.9f)).fx(1.3f, 1.5f, glitch(0.9f)).fx(2f, 2.2f, glitch(0.9f))
                .fx(2.1f, 2.6f, flash(0xD9B3FF)));

        // 9 Nether rift: a burning portal stands behind you and the camera flies out of it
        add(new Intro("Nether Rift", "Fly out of a nether portal behind you", 7f, keys(
                look(0, -5.5, 1.5, 0, 0, 1.3f), look(1.2f, -4, 1.4, 0, 15, 1.2f), look(2.6f, -1.5, 2.5, 3, -10, 1.05f), look(4, 3, 1.5, 2, 0, 1f), eyes(7)))
                .on(0, () -> IntroPlayer.portalFrame(Blocks.OBSIDIAN, b(Blocks.NETHER_PORTAL), 3))
                .on(0, () -> IntroPlayer.sound("block.portal.travel", 1.4f, 0.35f)).on(0.2f, () -> IntroPlayer.own("warp", 0.7f, 0.8f))
                .on(1.2f, () -> IntroPlayer.sound("block.portal.trigger", 1.2f, 0.6f))
                .every(0, 6f, 0.15f, () -> IntroPlayer.particles(ParticleTypes.PORTAL, IntroPlayer.at(-3, 2, 0), 12, 2.5, 0.6))
                .on(1.5f, () -> { IntroPlayer.ring(ParticleTypes.FLAME, IntroPlayer.at(0, 0.2, 0), 40, 1.6, 0.05); IntroPlayer.particles(ParticleTypes.LAVA, IntroPlayer.at(-2, 0.5, 0), 20, 3, 0.4); })
                .on(1.5f, () -> { IntroPlayer.place(b(Blocks.NETHERRACK), 1.5, -0.9, 1); IntroPlayer.place(b(Blocks.FIRE), 1.5, 0.1, 1); IntroPlayer.place(b(Blocks.NETHERRACK), -1, -0.9, -1.5); })
                .fx(0, 4.5f, tint(0xFF2200, 0.3f)).fx(0, 5, vignette(0x550000, 0.8f)).fx(1.1f, 1.6f, glitch(0.6f)));

        // 10 Drone flyby: fast low pass then swing behind you
        add(new Intro("Drone Flyby", "A drone races past and settles behind you", 6.5f, keys(
                look(0, 40, 3, -30, 0, 1.1f), look(1.6f, 12, 1.5, -6, -10, 1f), look(2.8f, -3, 2.2, 4, 10, 0.95f), look(4, -4, 1.5, 0.5, 0, 1f), eyes(6.5f)))
                .on(0.2f, () -> IntroPlayer.own("whoosh", 1.1f, 1f)).on(2, () -> IntroPlayer.own("whoosh", 1.4f, 0.7f))
                .fx(0, 0.4f, fadeFrom(0x000000)).fx(0, 6.5f, camcorder("DRONE", 0xFFFFFF)));

        // 11 Cinematic dolly: movie opening
        add(new Intro("Movie Opening", "Black bars, slow push-in and the server name", 8f, keys(
                look(0, 3, 0.8, 7, 0, 1f), look(5, 2.5, 0.6, 2.5, 0, 0.9f), look(6.3f, 1.5, 0.4, 0.5, 0, 1f), eyes(8)))
                .on(0, () -> IntroPlayer.own("riser", 0.7f, 0.6f)).on(3, () -> IntroPlayer.own("bassdrop", 0.9f, 0.8f))
                .fx(0, 2.6f, fadeFrom(0x000000)).fx(0, 8, letterbox()).fx(3, 6.5f, title("{server}", "starring {name}", 0xFFE8B0)));

        // 12 TNT delivery
        add(new Intro("TNT Delivery", "A lit TNT block drops in... and blows", 7f, keys(
                look(0, 6, 4, -3, 0, 1f), look(2.5f, 5, 2, -4, 0, 0.95f), look(4, 4, 1.5, -2, 0, 1.05f), eyes(7)))
                .on(0.4f, () -> IntroPlayer.drop(b(Blocks.TNT), 3, 2, 30, 0.25, () -> {
                    IntroPlayer.sound("entity.tnt.primed", 1f, 1f);
                    IntroPlayer.particles(ParticleTypes.SMOKE, IntroPlayer.at(3, 1, 2), 20, 0.5, 0.05);
                }))
                .boom(3.4f, 2f).on(3.4f, () -> IntroPlayer.particles(ParticleTypes.EXPLOSION, IntroPlayer.at(3, 0.5, 2), 8, 3, 0))
                .fx(0, 0.5f, fadeFrom(0x000000)).fx(3.4f, 4f, flash(0xFFF2CC)));

        // 13 Diamond rain
        add(new Intro("Diamond Rain", "Diamond blocks rain down around you", 7f, orbit(7, 4, 3, 1.5, 0.4f, 1f))
                .on(0.3f, () -> IntroPlayer.drop(b(Blocks.DIAMOND_BLOCK), 3, -2, 35, 0.3, IntroPlayer.thud(b(Blocks.DIAMOND_BLOCK), "block.amethyst_block.break", 0.7f)))
                .on(0.9f, () -> IntroPlayer.drop(b(Blocks.DIAMOND_BLOCK), -2, 3, 40, 0.3, IntroPlayer.thud(b(Blocks.DIAMOND_BLOCK), "block.amethyst_block.break", 0.7f)))
                .on(1.5f, () -> IntroPlayer.drop(b(Blocks.EMERALD_BLOCK), 2, 3, 38, 0.3, IntroPlayer.thud(b(Blocks.EMERALD_BLOCK), "block.amethyst_block.break", 0.7f)))
                .on(2.1f, () -> IntroPlayer.drop(b(Blocks.DIAMOND_BLOCK), -3, -2, 42, 0.3, IntroPlayer.thud(b(Blocks.DIAMOND_BLOCK), "block.amethyst_block.break", 0.8f)))
                .on(0.2f, () -> IntroPlayer.own("boot", 1.3f, 0.5f))
                .fx(0, 0.6f, fadeFrom(0xFFFFFF)).fx(3.5f, 6, title("RICH ARRIVAL", "{name}", 0x7FFFF4)));

        // 14 Obsidian monolith
        add(new Intro("Monolith", "A black monolith slams down behind you", 7f, keys(
                look(0, 8, 0.5, 0, 0, 1.1f), look(2.5f, 6, 1, 0, 0, 1f), look(4.2f, 3, 1.4, 1, 0, 1f), eyes(7)))
                .on(0.2f, () -> IntroPlayer.own("riser", 0.6f, 0.7f))
                .on(0.6f, () -> IntroPlayer.drop(b(Blocks.CRYING_OBSIDIAN), -2, 0, 50, 0.5, IntroPlayer.thud(b(Blocks.OBSIDIAN), "block.respawn_anchor.deplete", 1.8f)))
                .on(2.4f, () -> IntroPlayer.own("bassdrop", 0.8f, 1f))
                .on(2.4f, () -> IntroPlayer.particles(ParticleTypes.FALLING_OBSIDIAN_TEAR, IntroPlayer.at(-2, 2, 0), 30, 2, 0))
                .fx(0, 0.6f, fadeFrom(0x000000)).fx(0, 7, vignette(0x200030, 0.7f)));

        // 15 Beacon beam: ride down a beam of light onto a beacon next to you
        add(new Intro("Beacon", "Ride a beacon beam down from the sky", 7.5f, keys(
                k(0, 3, 70, 0, 0, 89, 0, 1.1f), k(2.6f, 3, 25, 0, 240, 85, 0, 1.05f), look(4.2f, 5, 2.5, 3, 0, 1f), look(5.4f, 2.5, 1.2, 1.5, 0, 1f), eyes(7.5f)))
                .on(0, () -> { for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) IntroPlayer.place(b(Blocks.IRON_BLOCK), 3 + dx, 0, dz); IntroPlayer.place(b(Blocks.BEACON), 3, 1, 0); })
                .on(0.1f, () -> IntroPlayer.sound("block.beacon.activate", 1f, 1f)).on(2, () -> IntroPlayer.sound("block.beacon.power_select", 1f, 0.8f))
                .every(0, 7f, 0.1f, () -> { for (int i = 0; i < 12; i++) { Vec3d p = IntroPlayer.at(3, 2 + R.nextDouble() * 80, 0);
                    dev.pocketphone.compat.Compat.particle(ParticleTypes.END_ROD, p.x + (R.nextDouble() - 0.5) * 0.4, p.y, p.z + (R.nextDouble() - 0.5) * 0.4, 0, -0.4, 0); } })
                .on(3.8f, () -> IntroPlayer.ring(ParticleTypes.END_ROD, IntroPlayer.at(3, 2.2, 0), 40, 1.2, 0.15))
                .fx(0, 1.2f, fadeFrom(0xFFFFFF)).fx(0, 4.5f, tint(0xBFE9FF, 0.25f)));

        // 16 Skyfall spiral
        add(new Intro("Skyfall", "Spiral down from the clouds", 7.5f, spiral(110, 25, 2.5f, 25f))
                .on(0, () -> IntroPlayer.own("fall", 1.2f, 0.8f)).on(5.6f, () -> { IntroPlayer.sound("entity.player.big_fall", 0.8f, 1f); IntroPlayer.kick(0.8f); })
                .on(5.6f, () -> IntroPlayer.ring(ParticleTypes.CLOUD, IntroPlayer.at(0, 0.1, 0), 30, 0.5, 0.25))
                .fx(0, 0.8f, fadeFrom(0xFFFFFF)).fx(0, 5.5f, tint(0xDDEEFF, 0.25f)));

        // 17 Shutter: a burst of photos from different angles
        add(new Intro("Photo Shoot", "Snap, snap, snap: cut shots from every side", 6.5f, (t, len) -> {
            int shot = (int) (t / 0.9f);
            double[][] spots = {{4, 1, 2}, {-3, 2, -3}, {2, 4, -1}, {-1.5, 0.5, 3}, {3, 0.3, -2}};
            double[] s = spots[Math.min(shot, spots.length - 1)];
            float u = (t % 0.9f) / 0.9f;
            return new Shot(s[0] * (1 - u * 0.1), s[1], s[2] * (1 - u * 0.1), 0, 0, 0, 1f - u * 0.05f, true, true);
        }).on(0, () -> IntroPlayer.own("shutter", 1f, 1f)).on(0.9f, () -> IntroPlayer.own("shutter", 1.1f, 1f))
                .on(1.8f, () -> IntroPlayer.own("shutter", 0.9f, 1f)).on(2.7f, () -> IntroPlayer.own("shutter", 1.05f, 1f))
                .on(3.6f, () -> IntroPlayer.own("shutter", 1f, 1f))
                .fx(0, 0.25f, flash(0xFFFFFF)).fx(0.9f, 1.15f, flash(0xFFFFFF)).fx(1.8f, 2.05f, flash(0xFFFFFF)).fx(2.7f, 2.95f, flash(0xFFFFFF))
                .fx(3.6f, 3.85f, flash(0xFFFFFF)).fx(0, 4.5f, camcorder("PHOTO", 0xFFFFFF)));

        // 18 Code rain: green code falls while the camera spins around you, then the world loads in
        add(new Intro("Code Rain", "Green code falls until the world appears", 7.5f, keys(
                look(0, 12, 8, 0, 0, 1.2f), look(2, 0, 9, 10, 0, 1.15f), look(3.6f, -6, 3, 3, 0, 1.05f), look(5, -2, 1, 0.5, 0, 1f), eyes(7.5f)))
                .on(0, () -> IntroPlayer.own("static", 0.8f, 0.5f)).on(0.5f, () -> IntroPlayer.own("glitch2", 0.8f, 0.6f))
                .on(3.4f, () -> IntroPlayer.own("boot", 0.8f, 0.8f)).on(3.4f, () -> IntroPlayer.own("glitch1", 1f, 0.7f))
                .every(0, 3.5f, 0.2f, () -> IntroPlayer.particles(ParticleTypes.HAPPY_VILLAGER, IntroPlayer.at(0, 3, 0), 8, 5, 0))
                .on(3.4f, () -> IntroPlayer.particles(ParticleTypes.COMPOSTER, IntroPlayer.at(0, 1, 0), 60, 2.5, 0.3))
                .fx(0, 3.6f, tint(0x000800, 0.8f)).fx(0, 5, codeRain()).fx(3.3f, 4.2f, glitch(1f)).fx(3.4f, 3.9f, flash(0x33FF66)));

        // 19 Rewind
        add(new Intro("Rewind", "VHS rewind back into your body", 6.5f, keys(
                look(0, -12, 3, 6, 0, 1f), look(2.5f, -6, 2, 3, 0, 1f), look(4, -2, 1, 1, 0, 1f), eyes(6.5f)))
                .on(0, () -> IntroPlayer.own("static", 1.2f, 0.6f)).on(0.3f, () -> IntroPlayer.own("glitch2", 1.3f, 0.5f))
                .on(4, () -> IntroPlayer.own("glitch3", 1f, 0.8f))
                .fx(0, 4.4f, vhs("◀◀ REWIND")).fx(0, 4.5f, tint(0x223355, 0.25f)).fx(4, 4.5f, glitch(0.9f)).fx(4.1f, 4.4f, noise(0.3f)));

        // 20 Heartbeat: the camera circles close around you in time with your heart
        add(new Intro("Heartbeat", "Your heart pounds as the camera circles you", 7f, orbit(2.6, 1.8, 1.2, 0.4, 1.1f, 0.9f))
                .on(0.3f, () -> IntroPlayer.own("heartbeat", 0.9f, 1f)).on(1.4f, () -> IntroPlayer.own("heartbeat", 0.95f, 1f))
                .on(2.5f, () -> IntroPlayer.own("heartbeat", 1f, 0.9f)).on(3.5f, () -> IntroPlayer.own("heartbeat", 1.05f, 0.7f))
                .on(0.3f, () -> IntroPlayer.particles(ParticleTypes.HEART, IntroPlayer.at(0, 2.2, 0), 3, 0.6, 0))
                .on(1.4f, () -> IntroPlayer.particles(ParticleTypes.HEART, IntroPlayer.at(0, 2.2, 0), 4, 0.8, 0))
                .on(2.5f, () -> IntroPlayer.particles(ParticleTypes.DAMAGE_INDICATOR, IntroPlayer.at(0, 1.4, 0), 8, 0.8, 0.1))
                .fx(0, 6.5f, pulse(0x990000, 1.1f, 0.9f)).fx(0, 0.8f, fadeFrom(0x000000)));

        // 21 Sculk: the deep dark screams you awake
        add(new Intro("Deep Dark", "A shrieker wakes you in the dark", 7f, keys(
                look(0, 3, 0.3, 0, 0, 1.1f), look(3, 2, 0.5, 2, 0, 1f), eyes(7)))
                .on(0.2f, () -> IntroPlayer.sound("block.sculk_shrieker.shriek", 1f, 0.9f)).on(1.5f, () -> IntroPlayer.sound("entity.warden.heartbeat", 1f, 1f))
                .on(0.3f, () -> IntroPlayer.particles(ParticleTypes.SCULK_SOUL, IntroPlayer.at(0, 0.5, 0), 25, 2.5, 0.08))
                .on(0.3f, () -> IntroPlayer.ring(ParticleTypes.SCULK_CHARGE_POP, IntroPlayer.at(0, 0.1, 0), 30, 1.2, 0.05))
                .fx(0, 1.2f, hold(0x000000)).fx(1.2f, 2.5f, fadeFrom(0x000000)).fx(0, 6.8f, vignette(0x001018, 1f)).fx(0, 0.8f, glitch(0.5f)));

        // 22 Totem revive: the camera spins around you as a totem pulls you back to life
        add(new Intro("Totem Revive", "A totem pulls you back to life", 7f, keys(
                look(0, 0.5, 4, 0.5, 0, 1.1f), look(1.5f, 3, 1.5, 2, 0, 1f), look(3, -2, 1.5, 3, 0, 1f), look(4.4f, -2, 1, -1.5, 0, 1f), eyes(7)))
                .on(0.3f, () -> {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    mc.gameRenderer.showFloatingItem(new ItemStack(Items.TOTEM_OF_UNDYING));
                    IntroPlayer.sound("item.totem.use", 1f, 1f);
                })
                .every(0.4f, 4f, 0.2f, () -> IntroPlayer.particles(ParticleTypes.TOTEM_OF_UNDYING, IntroPlayer.at(0, 1.2, 0), 25, 1.5, 0.6))
                .on(0.4f, () -> IntroPlayer.ring(ParticleTypes.HAPPY_VILLAGER, IntroPlayer.at(0, 0.2, 0), 30, 1, 0.05))
                .fx(0, 0.4f, hold(0x000000)).fx(0.3f, 1.3f, flash(0xFFE680)));

        // 23 Elytra dive
        add(new Intro("Elytra Dive", "Glide in on wings and land", 7.5f, keys(
                k(0, -70, 45, 20, 20, 25, -30, 1.25f), k(2.5f, -35, 20, 10, 15, 20, 25, 1.2f), k(4.5f, -8, 4, 2, 5, 15, -15, 1.1f),
                k(5.5f, -1, 0.4, 0, 0, 5, 0, 1f), eyes(7.5f)))
                .on(0, () -> IntroPlayer.sound("item.elytra.flying", 1f, 0.6f)).on(5.4f, () -> { IntroPlayer.sound("entity.player.small_fall", 1f, 1f); IntroPlayer.kick(0.4f); })
                .fx(0, 0.6f, fadeFrom(0x8FD0FF)).fx(0, 5.5f, vignette(0xFFFFFF, 0.25f)));

        // 24 Falling star: a gold block streaks down with fireworks
        add(new Intro("Falling Star", "A golden star falls with fireworks", 7f, keys(
                look(0, 7, 3, 4, 0, 1f), look(3, 5, 2, 3, 0, 1f), eyes(7)))
                .on(0.3f, () -> IntroPlayer.own("whoosh", 1.5f, 0.7f))
                .on(0.3f, () -> IntroPlayer.drop(b(Blocks.GOLD_BLOCK), 2, -3, 45, 0.6, () -> {
                    IntroPlayer.thud(b(Blocks.GOLD_BLOCK), "entity.firework_rocket.large_blast", 1f).run();
                    IntroPlayer.particles(ParticleTypes.FIREWORK, IntroPlayer.at(2, 1, -3), 60, 2, 0.4);
                    IntroPlayer.sound("entity.firework_rocket.twinkle", 1f, 1f);
                }))
                .fx(0, 0.5f, fadeFrom(0x000000)).fx(3.2f, 5.8f, title("★ {name} ★", null, 0xFFD54A)));

        // 25 Magma comet
        add(new Intro("Magma Comet", "A burning comet smashes into the ground", 7f, keys(
                look(0, 6, 3, -4, 0, 1f), look(2.5f, 5, 2, -3, 0, 1f), look(4, 3, 1.5, -1, 0, 1f), eyes(7)))
                .on(0.2f, () -> IntroPlayer.own("fall", 1.4f, 0.7f))
                .on(0.3f, () -> IntroPlayer.drop(b(Blocks.MAGMA_BLOCK), 3, 3, 50, 0.7, () -> {
                    IntroPlayer.thud(b(Blocks.MAGMA_BLOCK), "entity.generic.explode", 2f).run();
                    IntroPlayer.particles(ParticleTypes.LAVA, IntroPlayer.at(3, 0.5, 3), 40, 3, 0.6);
                    IntroPlayer.ring(ParticleTypes.FLAME, IntroPlayer.at(3, 0.2, 3), 40, 1, 0.4);
                    IntroPlayer.own("impact", 1.1f, 1f);
                }))
                .fx(0, 0.5f, fadeFrom(0x000000)).fx(2, 3, flash(0xFF8A00)).fx(0, 7, vignette(0x401000, 0.6f)));

        // 26 Ice shatter: you're frozen in a block of ice, the camera circles, then it shatters
        add(new Intro("Frozen", "You're frozen in ice until it shatters", 7f, keys(
                look(0, 4, 1.5, 2, 0, 1.05f), look(2.4f, -2, 2, 3.5, 0, 1f), look(2.7f, -1.8, 1.6, 3, 4, 1.02f), look(4, 2, 1, 1, 0, 1f), eyes(7)))
                .on(0, () -> { IntroPlayer.place(b(Blocks.PACKED_ICE), 0, 0, 0); IntroPlayer.place(b(Blocks.PACKED_ICE), 0, 1, 0); IntroPlayer.place(b(Blocks.SNOW_BLOCK), 1, 0, 1); IntroPlayer.place(b(Blocks.SNOW_BLOCK), -1, 0, -1); })
                .every(0, 2.4f, 0.15f, () -> IntroPlayer.particles(ParticleTypes.SNOWFLAKE, IntroPlayer.at(0, 3, 0), 10, 5, 0.02))
                .on(0.2f, () -> IntroPlayer.sound("block.glass.break", 0.5f, 0.4f)).on(1.4f, () -> IntroPlayer.sound("block.glass.break", 0.7f, 0.6f))
                .on(2.4f, () -> { IntroPlayer.breakPlaced(); IntroPlayer.sound("block.glass.break", 1f, 1f); IntroPlayer.own("glitch3", 1.4f, 0.4f); IntroPlayer.kick(0.8f); })
                .on(2.4f, () -> IntroPlayer.particles(new net.minecraft.particle.BlockStateParticleEffect(ParticleTypes.BLOCK, b(Blocks.PACKED_ICE)), IntroPlayer.at(0, 1, 0), 80, 1.5, 0.4))
                .on(2.4f, () -> IntroPlayer.particles(ParticleTypes.SNOWFLAKE, IntroPlayer.at(0, 1.5, 0), 60, 2.5, 0.3))
                .fx(0, 2.4f, tint(0xBFE8FF, 0.35f)).fx(0, 2.6f, frost()).fx(2.4f, 2.9f, flash(0xFFFFFF)));

        // 27 Dream: float down from the clouds and land in your bed
        add(new Intro("Dream", "Float down from the clouds into your bed", 8.5f, keys(
                k(0, 1.5, 60, 0, 0, 70, 0, 1.2f), k(4, 1.5, 6, 0, 120, 60, 5, 1.1f), k(5.5f, 1.6, -0.95, 0, 180, -60, 75, 0.95f),
                k(6.9f, 0.8, -0.5, 0, 90, -10, 30, 1f), eyes(8.5f)))
                .on(0, () -> IntroPlayer.bed(Blocks.PINK_BED, 1.5, 0))
                .on(0, () -> IntroPlayer.own("wake", 0.85f, 0.9f)).on(5.3f, () -> IntroPlayer.sound("block.wool.place", 0.8f, 0.8f))
                .on(0.3f, () -> IntroPlayer.particles(ParticleTypes.CLOUD, IntroPlayer.at(1.5, 50, 0), 50, 10, 0.05))
                .every(0.5f, 5.5f, 0.3f, () -> IntroPlayer.particles(ParticleTypes.END_ROD, IntroPlayer.at(1.5, 3 + R.nextDouble() * 20, 0), 3, 4, 0.02))
                .fx(0, 2, fadeFrom(0xFFFFFF)).fx(0, 5.3f, tint(0xFFE9F5, 0.3f)).fx(4.9f, 5.5f, fadeTo(0xFFFFFF)).fx(5.5f, 8.3f, eyelids(1))
                .fx(6.4f, 8f, title("Good morning", "{name}", 0xFFFFFF)));

        // 28 Static TV: switch channels into the game
        add(new Intro("Channel Surf", "Flip through TV static into the game", 6f, keys(
                look(0, 5, 2, 5, 0, 1f), look(1, -4, 3, 3, 0, 0.9f), look(2, 3, 6, -2, 0, 1.1f), look(3, 2, 1, 1, 0, 1f), eyes(6)))
                .on(0, () -> IntroPlayer.own("static", 1f, 0.8f)).on(1, () -> IntroPlayer.own("glitch3", 1f, 0.6f))
                .on(2, () -> IntroPlayer.own("glitch3", 0.8f, 0.6f)).on(3, () -> IntroPlayer.own("static", 1.4f, 0.5f))
                .fx(0, 0.5f, noise(0.9f)).fx(0.95f, 1.2f, noise(0.9f)).fx(1.95f, 2.2f, noise(0.9f)).fx(2.95f, 3.3f, noise(0.9f))
                .fx(0, 4.2f, scanlines(0.3f)).fx(0, 4, vhs("CH 0" + (1 + R.nextInt(9)))));

        // 29 Bass drop: a slow dark circle while the riser builds... then the drop slams the camera in
        add(new Intro("Bass Drop", "Tension builds... then the drop hits", 7f, keys(
                look(0, 10, 4, 0, 0, 1.2f), look(1.3f, 0, 4.5, 10, 0, 1.25f), look(2.5f, -10, 4, 0, 0, 1.3f), look(2.75f, -1.5, 0.6, 0, 0, 0.8f),
                look(3.8f, -1, 0.4, 0.5, 0, 1f), eyes(7)))
                .on(0, () -> IntroPlayer.own("riser", 1f, 1f)).on(2.6f, () -> { IntroPlayer.own("bassdrop", 1f, 1f); IntroPlayer.kick(1.8f); })
                .on(2.6f, () -> { IntroPlayer.ring(ParticleTypes.SONIC_BOOM, IntroPlayer.at(0, 1, 0), 1, 0, 0); IntroPlayer.ring(ParticleTypes.NOTE, IntroPlayer.at(0, 1, 0), 24, 1.5, 0.3); })
                .every(0, 2.6f, 0.5f, () -> IntroPlayer.ring(ParticleTypes.NOTE, IntroPlayer.at(0, 0.3, 0), 12, 2.5, 0))
                .fx(0, 2.6f, tint(0x000000, 0.7f)).fx(0, 2.6f, pulse(0x6600FF, 0.5f, 0.6f)).fx(2.6f, 3.3f, flash(0xFFFFFF)).fx(2.6f, 3.4f, glitch(1f)));

        // 30 End gateway: rise up through a beam of the void
        add(new Intro("Void Gate", "Rise out of the void through an end gateway", 7f, keys(
                k(0, 0, -30, 0, 0, -80, 0, 1.3f), k(2.6f, 0, -6, 0, 180, -70, 0, 1.2f), k(4, 0, 0.5, 0, 340, -10, 0, 1f), eyes(7)))
                .on(0, () -> IntroPlayer.own("warp", 1.2f, 0.8f)).on(2.6f, () -> IntroPlayer.sound("block.end_gateway.spawn", 1f, 0.6f))
                .on(2.7f, () -> IntroPlayer.ring(ParticleTypes.END_ROD, IntroPlayer.at(0, 0.3, 0), 50, 0.5, 0.35))
                .on(0.2f, () -> IntroPlayer.particles(ParticleTypes.REVERSE_PORTAL, IntroPlayer.at(0, 0, 0), 120, 2, 0.6))
                .fx(0, 2.6f, tint(0x050010, 0.75f)).fx(2.6f, 3.2f, flash(0xE6CCFF)).fx(0, 2.8f, glitch(0.4f)));
    }

    static String[] names() {
        return ALL.stream().map(i -> i.name).toArray(String[]::new);
    }

    static { if (ALL.size() != 30) throw new IllegalStateException("expected 30 intros, got " + ALL.size() + " " + Arrays.toString(names())); }
}
