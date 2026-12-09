package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.compat.Compat;
import dev.pocketphone.map.MapTiles;
import dev.pocketphone.map.MapTiles.Tile;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The scenery behind someone in a video call. The phone camera is held out in front of them and looks back
 * at them, so the picture shows the land in the opposite direction to where they face. It's drawn from the
 * explored 3D map (a "voxel space" render: one ray per picture column, nearest land on top), with sky and fog.
 * Land nobody has explored yet shows as flat grey.
 */
public final class BehindView {
    private BehindView() {}

    /** Where a call camera is: feet position, facing yaw and dimension. */
    public record Cam(double x, double y, double z, float yaw, String dim, long time) {}

    private static final Map<UUID, Cam> peers = new HashMap<>();
    private static final Map<UUID, View> views = new HashMap<>();
    private static final double FAR = 140;

    private static final class View {
        final Identifier id;
        NativeImageBackedTexture tex;
        int w, h;
        int[] buf;
        long lastDraw;
        volatile int[] ready;
        volatile boolean busy;
        View(Identifier id) { this.id = id; }
    }

    public static void setPeer(UUID who, Cam cam) { peers.put(who, cam); }

    public static void clear() {
        peers.clear();
        MinecraftClient mc = MinecraftClient.getInstance();
        for (View v : views.values()) if (v.tex != null) mc.getTextureManager().destroyTexture(v.id);
        views.clear();
    }

    /** The camera for a player in a call, or null when we don't know where they are. */
    public static Cam camFor(UUID who) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (who.equals(ClientPhone.me) && mc.player != null)
            return new Cam(mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYaw(), ClientPhone.dimension(), System.currentTimeMillis());
        Cam c = peers.get(who);
        if (c != null && System.currentTimeMillis() - c.time() < 30_000) return c;
        return null;
    }

    /**
     * Draws the view into a texture of about w×h pixels and returns its id, or null if there's nothing to show.
     * Redraws a few times a second.
     */
    public static Identifier render(UUID who, int w, int h) {
        Cam cam = camFor(who);
        if (cam == null || cam.dim().contains("nether")) return null;
        View v = views.computeIfAbsent(who, k -> new View(PocketPhone.id("behind_" + (views.size() & 7))));
        MinecraftClient mc = MinecraftClient.getInstance();
        if (v.tex == null || v.w != w || v.h != h) {
            if (v.tex != null) mc.getTextureManager().destroyTexture(v.id);
            v.w = w;
            v.h = h;
            v.tex = Compat.texture(w, h);
            mc.getTextureManager().registerTexture(v.id, v.tex);
            v.lastDraw = 0;
        }
        long now = System.currentTimeMillis();
        int[] ready = v.ready;
        if (ready != null && ready.length == w * h) {
            v.ready = null;
            NativeImage img = v.tex.getImage();
            if (img != null) {
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) Compat.setArgb(img, x, y, ready[y * w + x]);
                v.tex.upload();
            }
        }
        if (now - v.lastDraw > 180 && !v.busy) {
            // Drawn on a background thread so calls don't make the game stutter.
            v.lastDraw = now;
            v.busy = true;
            View job = new View(v.id);
            job.w = w;
            job.h = h;
            job.buf = new int[w * h];
            Map<Long, Tile> tiles = MapStore.tiles(cam.dim());
            WORKER.execute(() -> {
                try { draw(job, cam, tiles); v.ready = job.buf; }
                catch (Throwable t) { PocketPhone.LOG.debug("Pocket Phone: call scenery failed", t); }
                finally { v.busy = false; }
            });
        }
        return v.id;
    }

    private static final java.util.concurrent.ExecutorService WORKER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Pocket Phone call scenery");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    public static int width(UUID who) { View v = views.get(who); return v == null ? 1 : v.w; }
    public static int height(UUID who) { View v = views.get(who); return v == null ? 1 : v.h; }

    // ------------------------------------------------------------------ drawing

    private static Map<Long, Tile> cur;
    private static Tile cache;
    private static int cacheCx = Integer.MIN_VALUE, cacheCz;
    private static int sampleColor;

    /** Height of the ground at (x, z), or Integer.MIN_VALUE when unexplored. Sets sampleColor. */
    private static int sample(int x, int z) {
        int cx = x >> 4, cz = z >> 4;
        if (cx != cacheCx || cz != cacheCz) {
            cache = cur.get(MapTiles.key(cx, cz));
            cacheCx = cx;
            cacheCz = cz;
        }
        if (cache == null) return Integer.MIN_VALUE;
        int i = (z & 15) * 16 + (x & 15);
        int id = cache.color[i] & 0xFF;
        if (id == 0) return Integer.MIN_VALUE;
        sampleColor = MapColor.get(id).color;
        return cache.height[i];
    }

    private static void draw(View v, Cam cam, Map<Long, Tile> tiles) {
        cur = tiles;
        cacheCx = Integer.MIN_VALUE;
        int w = v.w, h = v.h;
        int[] buf = v.buf;
        boolean end = cam.dim().contains("end");
        MinecraftClient mc = MinecraftClient.getInstance();
        float dayLight = 1f;
        if (mc.world != null && !end) {
            long t = mc.world.getTimeOfDay() % 24000;
            dayLight = t < 12500 ? 1f : t < 13500 ? 1f - (t - 12500) / 1000f * 0.75f : t < 22500 ? 0.25f : 0.25f + (t - 22500) / 1500f * 0.75f;
            dayLight = Math.max(0.25f, Math.min(1f, dayLight));
        }
        int skyTop = end ? 0xFF0E0A1A : shade(0xFF6FA8FF, dayLight);
        int skyLow = end ? 0xFF2A2140 : shade(0xFFC4E0FF, dayLight);
        int horizon = Math.round(h * 0.42f);
        // sky
        for (int y = 0; y < h; y++) {
            int c = lerp(skyTop, skyLow, Math.min(1f, y / (float) Math.max(1, horizon)));
            for (int x = 0; x < w; x++) buf[y * w + x] = c;
        }
        // The camera is in front of them at eye height, looking back the way they came.
        double yawRad = Math.toRadians(cam.yaw());
        double fx = -Math.sin(yawRad), fz = Math.cos(yawRad);
        double camX = cam.x() + fx * 1.2, camZ = cam.z() + fz * 1.2;
        double camY = cam.y() + 1.5;
        double lookYaw = yawRad + Math.PI;
        double fov = Math.toRadians(70);
        double scale = (w / 2.0) / Math.tan(fov / 2);
        int greyY = (int) Math.floor(cam.y() - 1);
        int fog = skyLow;
        for (int x = 0; x < w; x++) {
            double a = lookYaw + Math.atan((x - w / 2.0) / scale);
            double dx = -Math.sin(a), dz = Math.cos(a);
            double cosFix = Math.cos(a - lookYaw);
            int yBuf = h; // lowest row not yet drawn
            double d = 1.0;
            int prevH = Integer.MIN_VALUE;
            while (d < FAR && yBuf > 0) {
                double px = camX + dx * d, pz = camZ + dz * d;
                int gx = (int) Math.floor(px), gz = (int) Math.floor(pz);
                int hgt = sample(gx, gz);
                int col;
                if (hgt == Integer.MIN_VALUE) {
                    hgt = greyY;
                    col = ((gx + gz) & 1) == 0 ? 0xFF8C8C8C : 0xFF848484;
                } else {
                    col = 0xFF000000 | sampleColor;
                    // light the slopes facing the camera so hills have shape
                    if (prevH != Integer.MIN_VALUE) col = shade(col, hgt > prevH ? 1.08f : hgt < prevH ? 0.82f : 1f);
                }
                prevH = hgt;
                double depth = d * cosFix;
                int sy = (int) Math.round(horizon + (camY - (hgt + 1)) * scale / depth);
                if (sy < yBuf) {
                    float f = (float) Math.min(1, Math.pow(d / FAR, 1.6));
                    int c = lerp(shade(col, dayLight), fog, f);
                    for (int y = Math.max(0, sy); y < yBuf; y++) buf[y * w + x] = c;
                    yBuf = Math.max(0, sy);
                }
                d += 0.25 + d * 0.012;
            }
        }
    }

    private static int shade(int argb, float f) {
        int r = Math.min(255, Math.round(((argb >> 16) & 255) * f));
        int g = Math.min(255, Math.round(((argb >> 8) & 255) * f));
        int b = Math.min(255, Math.round((argb & 255) * f));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static int lerp(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }
}
