package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.compat.Compat;
import dev.pocketphone.map.MapTiles.Tile;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.Map;

/**
 * Draws the explored map as a 3D isometric block view into a texture.
 * Unexplored ground is a flat grey sheet; explored columns stand at their real height,
 * with lit tops and shaded sides like Minecraft blocks.
 */
public final class MapRender {
    private MapRender() {}

    public static final Identifier TEX = PocketPhone.id("map3d");
    private static NativeImageBackedTexture texture;
    private static int texW, texH;
    private static long lastKey = Long.MIN_VALUE;
    private static long lastDraw;

    // View
    public static double centerX, centerZ;
    public static boolean follow = true;
    public static int rot;          // 0..3, quarter turns
    public static int zoom = 2;     // image pixels per block (half-width of a block's diamond)
    public static double centerY = 64;

    public static final int[] ZOOMS = {1, 2, 3, 4, 6};

    private static final int GREY_TOP = 0xFF8C8C8C, GREY_LINE = 0xFF7E7E7E;

    public static int width() { return texW; }
    public static int height() { return texH; }

    /** Converts a world position into image pixel coordinates. */
    public static float[] project(double x, double y, double z) {
        double dx = x - centerX, dz = z - centerZ;
        double u, v;
        switch (rot) {
            case 1 -> { u = -dz; v = dx; }
            case 2 -> { u = -dx; v = -dz; }
            case 3 -> { u = dz; v = -dx; }
            default -> { u = dx; v = dz; }
        }
        float a = zoom;
        float sx = (float) (texW / 2f + (u - v) * a);
        float sy = (float) (texH / 2f + (u + v) * a / 2f - clampH(y - centerY) * a * 0.9f);
        return new float[]{sx, sy};
    }

    /** Image pixel back to world x/z (on the centre height). */
    public static double[] unproject(double px, double py) {
        double a = zoom;
        double d = (px - texW / 2.0) / a, sum = 2 * (py - texH / 2.0) / a;
        double u = (sum + d) / 2, v = (sum - d) / 2;
        double wx, wz;
        switch (rot) {
            case 1 -> { wx = v; wz = -u; }
            case 2 -> { wx = -u; wz = -v; }
            case 3 -> { wx = -v; wz = u; }
            default -> { wx = u; wz = v; }
        }
        return new double[]{centerX + wx, centerZ + wz};
    }

    /** Moves the centre by a drag of (dx, dy) image pixels. */
    public static void pan(double dx, double dy) {
        follow = false;
        double a = zoom;
        double u = (dx / a + 2 * dy / a) / 2, v = (2 * dy / a - dx / a) / 2;
        double wx, wz;
        switch (rot) {
            case 1 -> { wx = v; wz = -u; }
            case 2 -> { wx = -u; wz = -v; }
            case 3 -> { wx = -v; wz = u; }
            default -> { wx = u; wz = v; }
        }
        centerX -= wx;
        centerZ -= wz;
    }

    private static double clampH(double h) {
        return Math.max(-48, Math.min(48, h));
    }

    /** Re-renders when something changed (at most a few times a second). */
    public static void update(int w, int h, String dim) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (follow && mc.player != null) {
            centerX = mc.player.getX();
            centerZ = mc.player.getZ();
            centerY = mc.player.getY() - 1;
        }
        if (texture == null || texW != w || texH != h) {
            if (texture != null) mc.getTextureManager().destroyTexture(TEX);
            texW = w;
            texH = h;
            texture = Compat.texture(w, h);
            mc.getTextureManager().registerTexture(TEX, texture);
            lastKey = Long.MIN_VALUE;
        }
        long key = (((long) Math.floor(centerX)) * 31 + (long) Math.floor(centerZ)) * 31 + (long) centerY;
        key = key * 31 + rot;
        key = key * 31 + zoom;
        key = key * 31 + MapStore.version;
        key = key * 31 + dim.hashCode();
        long now = System.currentTimeMillis();
        Job done = finished;
        if (done != null) {
            finished = null;
            if (done.texW == texW && done.texH == texH) {
                NativeImage img = texture.getImage();
                if (img != null) {
                    for (int y = 0; y < texH; y++) for (int x = 0; x < texW; x++) Compat.setArgb(img, x, y, done.buf[y * texW + x]);
                    texture.upload();
                }
            }
        }
        if (key == lastKey || now - lastDraw < 120 || running) return;
        lastKey = key;
        lastDraw = now;
        Job job = new Job(w, h, key);
        Map<Long, Tile> tiles = MapStore.tiles(dim);
        running = true;
        WORKER.execute(() -> {
            try { job.draw(tiles); finished = job; }
            catch (Throwable t) { PocketPhone.LOG.debug("Pocket Phone: map drawing failed", t); }
            finally { running = false; }
        });
    }

    private static volatile boolean running;
    private static volatile Job finished;
    private static final java.util.concurrent.ExecutorService WORKER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Pocket Phone map");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    // ------------------------------------------------------------------ drawing

    /** One drawing of the map, done off the game thread with its own copy of the view. */
    private static final class Job {
        final int texW, texH, zoom, rot;
        final double centerX, centerY, centerZ;
        final int[] buf;
        final long key;

        Job(int w, int h, long key) {
            texW = w; texH = h; zoom = MapRender.zoom; rot = MapRender.rot;
            centerX = MapRender.centerX; centerY = MapRender.centerY; centerZ = MapRender.centerZ;
            buf = new int[w * h];
            this.key = key;
        }

        private Map<Long, Tile> cur;
            private Tile cache;
            private int cacheCx = Integer.MIN_VALUE, cacheCz;
            private static final int UNKNOWN = Integer.MIN_VALUE;

        /** Height of a column, or UNKNOWN. Sets lastColor. */
            private int lastColor;
            private int column(int x, int z) {
            int cx = x >> 4, cz = z >> 4;
            if (cx != cacheCx || cz != cacheCz) {
                cache = cur.get(dev.pocketphone.map.MapTiles.key(cx, cz));
                cacheCx = cx;
                cacheCz = cz;
            }
            if (cache == null) return UNKNOWN;
            int i = (z & 15) * 16 + (x & 15);
            int id = cache.color[i] & 0xFF;
            if (id == 0) return UNKNOWN;
            lastColor = MapColor.get(id).color;
            return cache.height[i];
        }

            private void draw(Map<Long, Tile> tiles) {
            cur = tiles;
            cacheCx = Integer.MIN_VALUE;
            java.util.Arrays.fill(buf, 0xFF2B2D31);
            int a = zoom;
            float k = a * 0.9f;
            int bx = (int) Math.floor(centerX), bz = (int) Math.floor(centerZ);
            int maxDiff = texW / (2 * a) + 2;
            int maxSum = (int) ((texH / 2f + 48 * k) / (a / 2f)) + 2;
            int sea = (int) Math.round(Math.max(-48, Math.min(48, 62 - centerY)) * k);
            for (int sum = -maxSum; sum <= maxSum; sum++) {
                for (int diff = -maxDiff; diff <= maxDiff; diff++) {
                    if (((sum + diff) & 1) != 0) continue;
                    int u = (sum + diff) / 2, v = (sum - diff) / 2;
                    int wx, wz;
                    switch (rot) {
                        case 1 -> { wx = v; wz = -u; }
                        case 2 -> { wx = -u; wz = -v; }
                        case 3 -> { wx = -v; wz = u; }
                        default -> { wx = u; wz = v; }
                    }
                    wx += bx;
                    wz += bz;
                    int sx = texW / 2 + diff * a;
                    int baseY = texH / 2 + sum * a / 2;
                    int h = column(wx, wz);
                    if (h == UNKNOWN) {
                        int top = baseY - sea;
                        boolean line = ((wx & 15) == 0) || ((wz & 15) == 0);
                        fill(sx - a, top, sx + a, top + Math.max(1, a), line && a >= 2 ? GREY_LINE : GREY_TOP);
                        continue;
                    }
                    int color = lastColor;
                    int dh = (int) Math.round(clampH(h - centerY) * k);
                    int top = baseY - dh;
                    // Light the top like Minecraft maps: brighter going up, darker going down
                    int back = columnRotated(u - 1, v, bx, bz);
                    float light = back == UNKNOWN || back == h ? 1f : back < h ? 1.12f : 0.86f;
                    fill(sx - a, top, sx + a, top + Math.max(1, a), shade(color, light));
                    // Sides down to the neighbours in front
                    int left = columnRotated(u, v + 1, bx, bz);
                    int right = columnRotated(u + 1, v, bx, bz);
                    int lh = left == UNKNOWN ? (int) Math.round(clampH(62 - centerY) * k) : (int) Math.round(clampH(left - centerY) * k);
                    int rh = right == UNKNOWN ? (int) Math.round(clampH(62 - centerY) * k) : (int) Math.round(clampH(right - centerY) * k);
                    int ldepth = dh - lh, rdepth = dh - rh;
                    if (ldepth > 0) fill(sx - a, top + Math.max(1, a), sx, top + Math.max(1, a) + ldepth, shade(color, 0.62f));
                    if (rdepth > 0) fill(sx, top + Math.max(1, a), sx + a, top + Math.max(1, a) + rdepth, shade(color, 0.78f));
                }
            }
        }

            private int columnRotated(int u, int v, int bx, int bz) {
            int wx, wz;
            switch (rot) {
                case 1 -> { wx = v; wz = -u; }
                case 2 -> { wx = -u; wz = -v; }
                case 3 -> { wx = -v; wz = u; }
                default -> { wx = u; wz = v; }
            }
            int save = lastColor;
            int h = column(wx + bx, wz + bz);
            lastColor = save;
            return h;
        }

        private void fill(int x1, int y1, int x2, int y2, int color) {
            if (x1 < 0) x1 = 0;
            if (y1 < 0) y1 = 0;
            if (x2 > texW) x2 = texW;
            if (y2 > texH) y2 = texH;
            for (int y = y1; y < y2; y++) {
                int row = y * texW;
                for (int x = x1; x < x2; x++) buf[row + x] = color;
            }
        }
    }

    private static int shade(int rgb, float f) {
        int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * f));
        int g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * f));
        int b = Math.min(255, (int) ((rgb & 0xFF) * f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

}
