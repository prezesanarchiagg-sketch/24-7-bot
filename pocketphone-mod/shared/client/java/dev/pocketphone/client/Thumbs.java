package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.compat.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Small spinning 3D previews of cosmetics for the Cosmetics app. The models are drawn by a tiny software renderer
 * (depth buffer, smooth colours, 2x supersampling) into one small texture per item, so they look the same on every
 * Minecraft version.
 */
public final class Thumbs {
    public enum Kind { HAT, BACK, CAPE, PET, AURA, PHONE, STICKER, TOKEN }

    private static final int S = 48, SS = 2, R = S * SS;      // final size, supersampling, render size
    private static final long FRAME_MS = 50;                    // re-draw each preview at most 20 times a second

    private static final class Slot {
        Identifier id;
        NativeImageBackedTexture tex;
        long drawnAt;
        boolean empty;
    }

    private static final Map<String, Slot> slots = new HashMap<>();
    private static final Mesh solid = new Mesh(), glow = new Mesh();
    private static final int[] color = new int[R * R];
    private static final float[] depth = new float[R * R];
    private static int next;

    private Thumbs() {}

    /** Draws the preview of one item at (x, y), size × size. Returns false if there's nothing to show ("None"). */
    public static boolean draw(DrawContext ctx, Kind kind, String id, int index, int itemColor, int x, int y, int size, boolean spinFast) {
        if (id.equals("none")) return false;
        String key = kind + ":" + id;
        Slot s = slots.get(key);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (s == null) {
            s = new Slot();
            s.id = PocketPhone.id("thumb" + (next++));
            s.tex = Compat.texture(S, S);
            mc.getTextureManager().registerTexture(s.id, s.tex);
            s.drawnAt = -1;
            slots.put(key, s);
        }
        long now = System.currentTimeMillis();
        if (now - s.drawnAt >= FRAME_MS) {
            s.drawnAt = now;
            double t = now / 1000.0;
            float yaw = (float) (t * (spinFast ? 90 : 40) + index * 47) % 360;
            s.empty = !render(kind, id, itemColor, t, yaw, s.tex);
        }
        if (s.empty) return false;
        Compat.texture(ctx, s.id, x, y, size, size, S, S);
        return true;
    }

    // ------------------------------------------------------------------ building the model

    private static void build(Kind kind, String id, int itemColor, double t) {
        solid.clear();
        glow.clear();
        switch (kind) {
            case HAT -> CosmeticRender.head(id, t, solid, glow);
            case BACK -> CosmeticRender.back(id, t, solid, glow);
            case CAPE -> CosmeticRender.cape(id, t, 0.25f, solid, glow);
            case PET -> CosmeticRender.pet(id, t, solid, glow);
            case AURA -> CosmeticRender.aura(id, t, solid, glow);
            case PHONE -> phone(id, t);
            case STICKER -> sticker(id, itemColor);
            case TOKEN -> token(id, itemColor, t);
        }
    }

    private static void phone(String id, double t) {
        int design = 0;
        for (int i = 0; i < Cosmetics.PHONES.size(); i++) if (Cosmetics.PHONES.get(i).id().equals(id)) design = i;
        int[] c = PhoneSkin.colors(design, 0);
        solid.box(-3.4f, -6.6f, -0.55f, 3.4f, 6.6f, 0.55f, c[0])
                .box(-3.0f, -6.2f, -0.62f, 3.0f, 6.2f, -0.55f, 0xFF0E0E12)
                .box(-1.9f, -5.9f, 0.55f, -0.3f, -4.3f, 0.8f, Mesh.tone(c[0], 0.7f))
                .box(3.4f, -3.5f, -0.2f, 3.6f, -1.8f, 0.2f, Mesh.tone(c[0], 0.8f));
        // screen: a little wallpaper and a clock
        int[] wp = Theme.wallpaper();
        glow.quad(-2.9f, -6.1f, -0.64f, 2.9f, -6.1f, -0.64f, 2.9f, 6.1f, -0.64f, -2.9f, 6.1f, -0.64f, wp[0] | 0xFF000000, wp[1] | 0xFF000000);
        glow.box(-1.4f, -4.3f, -0.66f, 1.4f, -3.4f, -0.65f, 0xFFFFFFFF).box(-1.0f, 5.2f, -0.66f, 1.0f, 5.45f, -0.65f, 0xCCFFFFFF);
        glow.box(-3.0f, -6.2f, -0.6f, -2.85f, 6.2f, -0.56f, Mesh.tone(c[1] | 0xFF000000, 1.3f));
    }

    private static final Map<String, String[]> ART = Map.of(
            "heart", new String[]{".X.X.", "XXXXX", "XXXXX", ".XXX.", "..X.."},
            "star", new String[]{"..X..", ".XXX.", "XXXXX", ".XXX.", ".X.X."},
            "creeper", new String[]{"XX.XX", "XX.XX", "..X..", ".XXX.", ".X.X."},
            "diamond", new String[]{"..X..", ".XXX.", "XXXXX", ".XXX.", "..X.."},
            "smile", new String[]{".....", ".X.X.", ".....", "X...X", ".XXX."},
            "skull", new String[]{".XXX.", "X.X.X", "XXXXX", ".XXX.", ".X.X."},
            "flame", new String[]{"..X..", ".XX..", ".XXX.", "XXXXX", ".XXX."},
            "rainbow", new String[]{".XXX.", "X...X", "X.X.X", "X...X", "....."});

    private static void sticker(String id, int c) {
        solid.box(-3.4f, -6.6f, -0.55f, 3.4f, 6.6f, 0.55f, 0xFF2A2A30);
        String[] art = ART.getOrDefault(id, ART.get("star"));
        for (int r = 0; r < 5; r++) for (int col = 0; col < 5; col++) {
            if (art[r].charAt(col) != 'X') continue;
            int cc = id.equals("rainbow") ? Visuals.hue(r * 0.15) : c;
            float px = -2.5f + col, py = -2.8f + r;
            solid.box(px, py, 0.55f, px + 1, py + 1, 0.95f, cc);
        }
    }

    private static final Map<String, String[]> EMBLEM = Map.ofEntries(
            Map.entry("note", new String[]{"..XXX", "..X.X", "..X..", "XXX..", "XXX.."}),
            Map.entry("bolt", new String[]{"..XX.", ".XX..", "XXXX.", "..XX.", ".XX.."}),
            Map.entry("circle", new String[]{".XXX.", "X...X", "X...X", "X...X", ".XXX."}),
            Map.entry("ghost", new String[]{".XXX.", "X.X.X", "XXXXX", "XXXXX", "X.X.X"}),
            Map.entry("dot", new String[]{".....", ".X.X.", "..X..", ".X.X.", "....."}));

    private static String[] emblemFor(String id) {
        String a = switch (id) {
            case "hearts", "petals" -> "heart";
            case "flame", "soul", "souls" -> "flame";
            case "sparkle", "fireworks", "confetti", "magic" -> "star";
            case "notes" -> "note";
            case "bubbles" -> "circle";
            case "lightning" -> "bolt";
            case "ghost" -> "ghost";
            case "rainbow" -> "rainbow";
            case "ender", "glow" -> "diamond";
            case "totem" -> "smile";
            default -> "dot";
        };
        return ART.containsKey(a) ? ART.get(a) : EMBLEM.get(a);
    }

    /** Effects that are only particles get a chunky 3D emblem with sparks circling it. */
    private static void token(String id, int c, double t) {
        String[] art = emblemFor(id);
        boolean rainbow = id.equals("rainbow") || id.equals("confetti");
        for (int r = 0; r < 5; r++) for (int col = 0; col < 5; col++) {
            if (art[r].charAt(col) != 'X') continue;
            int cc = rainbow ? Visuals.hue(r * 0.17 + col * 0.03) : Mesh.tone(c | 0xFF000000, 1.0f - r * 0.06f);
            float px = -2.5f + col, py = -2.5f + r;
            solid.box(px, py, -0.7f, px + 1, py + 1, 0.7f, cc);
        }
        glow.push().rotY((float) (t * 140));
        for (int i = 0; i < 4; i++) glow.push().rotY(i * 90f).cube(0, (float) Math.sin(t * 3 + i) * 2.2f, 4.2f, 0.7f, i % 2 == 0 ? c | 0xFF000000 : 0xFFFFFFFF).pop();
        glow.pop();
    }

    // ------------------------------------------------------------------ the renderer

    private record Tri(float[] p, int[] c, boolean lit, float zMid) {}

    private static boolean render(Kind kind, String id, int itemColor, double t, float yaw, NativeImageBackedTexture tex) {
        build(kind, id, itemColor, t);
        if (solid.floats() == 0 && glow.floats() == 0) return false;
        // bounds, to centre and fit the model
        float minX = 1e9f, minY = 1e9f, minZ = 1e9f, maxX = -1e9f, maxY = -1e9f, maxZ = -1e9f;
        for (Mesh m : new Mesh[]{solid, glow}) {
            float[] v = m.data();
            for (int i = 0; i < m.floats(); i += 7) {
                minX = Math.min(minX, v[i]); maxX = Math.max(maxX, v[i]);
                minY = Math.min(minY, v[i + 1]); maxY = Math.max(maxY, v[i + 1]);
                minZ = Math.min(minZ, v[i + 2]); maxZ = Math.max(maxZ, v[i + 2]);
            }
        }
        float cx = (minX + maxX) / 2, cy = (minY + maxY) / 2, cz = (minZ + maxZ) / 2;
        float ex = maxX - minX, ey = maxY - minY, ez = maxZ - minZ;
        float radius = (float) Math.sqrt(ex * ex + ey * ey + ez * ez) / 2;
        float scale = R * 0.47f / Math.max(0.5f, radius);
        double ya = Math.toRadians(yaw), pa = Math.toRadians(18);
        float cyw = (float) Math.cos(ya), syw = (float) Math.sin(ya), cp = (float) Math.cos(pa), sp = (float) Math.sin(pa);
        // light from the upper left, in front
        float lx = -0.45f, ly = -0.75f, lz = -0.5f;

        List<Tri> opaque = new ArrayList<>(), clear = new ArrayList<>();
        for (Mesh m : new Mesh[]{solid, glow}) {
            boolean lit = m == solid;
            float[] v = m.data();
            for (int i = 0; i + 28 <= m.floats(); i += 28) {
                float[] q = new float[12];
                int[] c = new int[4];
                for (int k = 0; k < 4; k++) {
                    int o = i + k * 7;
                    float x = v[o] - cx, y = v[o + 1] - cy, z = v[o + 2] - cz;
                    float x1 = x * cyw + z * syw, z1 = -x * syw + z * cyw;   // yaw
                    float y2 = y * cp - z1 * sp, z2 = y * sp + z1 * cp;       // pitch: look a little from above
                    q[k * 3] = R / 2f + x1 * scale;
                    q[k * 3 + 1] = R / 2f + y2 * scale;
                    q[k * 3 + 2] = z2;
                    c[k] = Float.floatToRawIntBits(v[o + 3]);
                }
                if (lit) {
                    // turn the normal the same way and add a soft light
                    float nx = v[i + 4], ny = v[i + 5], nz = v[i + 6];
                    float nx1 = nx * cyw + nz * syw, nz1 = -nx * syw + nz * cyw;
                    float ny2 = ny * cp - nz1 * sp, nz2 = ny * sp + nz1 * cp;
                    float d = Math.abs(nx1 * lx + ny2 * ly + nz2 * lz);
                    float f = 0.82f + 0.28f * d;
                    for (int k = 0; k < 4; k++) c[k] = Mesh.tone(c[k], f);
                }
                boolean see = true;
                for (int k = 0; k < 4; k++) if ((c[k] >>> 24) < 0xF0) see = false;
                float zm = (q[2] + q[5] + q[8] + q[11]) / 4;
                (see ? opaque : clear).add(new Tri(q, c, lit, zm));
            }
        }
        java.util.Arrays.fill(color, 0);
        java.util.Arrays.fill(depth, Float.MAX_VALUE);
        for (Tri tr : opaque) quad(tr, false);
        clear.sort((a, b) -> Float.compare(b.zMid(), a.zMid())); // far ones first
        for (Tri tr : clear) quad(tr, true);

        NativeImage img = tex.getImage();
        if (img == null) return false;
        boolean any = false;
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            // average 2x2 (premultiplied)
            int a = 0, r = 0, g = 0, b = 0;
            for (int dy = 0; dy < SS; dy++) for (int dx = 0; dx < SS; dx++) {
                int p = color[(y * SS + dy) * R + x * SS + dx];
                int pa2 = p >>> 24;
                a += pa2; r += ((p >> 16) & 255) * pa2; g += ((p >> 8) & 255) * pa2; b += (p & 255) * pa2;
            }
            int out = 0;
            if (a > 0) {
                out = (a / (SS * SS)) << 24 | (r / a) << 16 | (g / a) << 8 | (b / a);
                any = true;
            }
            Compat.setArgb(img, x, y, out);
        }
        tex.upload();
        return any;
    }

    private static void quad(Tri tr, boolean blend) {
        float[] q = tr.p();
        int[] c = tr.c();
        tri(q, 0, 1, 2, c, blend);
        tri(q, 0, 2, 3, c, blend);
    }

    private static void tri(float[] q, int i0, int i1, int i2, int[] c, boolean blend) {
        float x0 = q[i0 * 3], y0 = q[i0 * 3 + 1], z0 = q[i0 * 3 + 2];
        float x1 = q[i1 * 3], y1 = q[i1 * 3 + 1], z1 = q[i1 * 3 + 2];
        float x2 = q[i2 * 3], y2 = q[i2 * 3 + 1], z2 = q[i2 * 3 + 2];
        float area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
        if (Math.abs(area) < 1e-4f) return;
        int bx0 = Math.max(0, (int) Math.floor(Math.min(x0, Math.min(x1, x2))));
        int bx1 = Math.min(R - 1, (int) Math.ceil(Math.max(x0, Math.max(x1, x2))));
        int by0 = Math.max(0, (int) Math.floor(Math.min(y0, Math.min(y1, y2))));
        int by1 = Math.min(R - 1, (int) Math.ceil(Math.max(y0, Math.max(y1, y2))));
        int c0 = c[i0], c1 = c[i1], c2 = c[i2];
        for (int y = by0; y <= by1; y++) {
            float py = y + 0.5f;
            for (int x = bx0; x <= bx1; x++) {
                float px = x + 0.5f;
                float w0 = ((x1 - px) * (y2 - py) - (x2 - px) * (y1 - py)) / area;
                float w1 = ((x2 - px) * (y0 - py) - (x0 - px) * (y2 - py)) / area;
                float w2 = 1 - w0 - w1;
                if (w0 < 0 || w1 < 0 || w2 < 0) continue;
                float z = w0 * z0 + w1 * z1 + w2 * z2;
                int idx = y * R + x;
                if (z >= depth[idx]) continue;
                int col = lerp3(c0, c1, c2, w0, w1, w2);
                if (!blend) { depth[idx] = z; color[idx] = col | 0xFF000000; }
                else color[idx] = over(col, color[idx]);
            }
        }
    }

    private static int lerp3(int a, int b, int c, float wa, float wb, float wc) {
        int al = (int) (((a >>> 24) & 255) * wa + ((b >>> 24) & 255) * wb + ((c >>> 24) & 255) * wc);
        int r = (int) (((a >> 16) & 255) * wa + ((b >> 16) & 255) * wb + ((c >> 16) & 255) * wc);
        int g = (int) (((a >> 8) & 255) * wa + ((b >> 8) & 255) * wb + ((c >> 8) & 255) * wc);
        int bl = (int) ((a & 255) * wa + (b & 255) * wb + (c & 255) * wc);
        return Math.min(255, al) << 24 | Math.min(255, r) << 16 | Math.min(255, g) << 8 | Math.min(255, bl);
    }

    /** src over dst, straight alpha. */
    private static int over(int src, int dst) {
        float sa = (src >>> 24) / 255f, da = (dst >>> 24) / 255f;
        float oa = sa + da * (1 - sa);
        if (oa <= 0) return 0;
        int r = (int) ((((src >> 16) & 255) * sa + ((dst >> 16) & 255) * da * (1 - sa)) / oa);
        int g = (int) ((((src >> 8) & 255) * sa + ((dst >> 8) & 255) * da * (1 - sa)) / oa);
        int b = (int) (((src & 255) * sa + (dst & 255) * da * (1 - sa)) / oa);
        return Math.round(oa * 255) << 24 | Math.min(255, r) << 16 | Math.min(255, g) << 8 | Math.min(255, b);
    }
}
