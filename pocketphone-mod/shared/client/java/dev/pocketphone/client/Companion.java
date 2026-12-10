package dev.pocketphone.client;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Pets that walk after their player, and the glowing ribbon a trail leaves behind. Both are kept in world space and
 * handed to the player renderer in its model space (pixels, y down, facing -z, origin 1.501 blocks above the feet).
 */
public final class Companion {
    private Companion() {}

    private static final class Pet {
        double x, y, z, vx, vz;
        float yaw;
        float hop;
        long last;
    }

    private static final class Point {
        final double x, y, z;
        final long born;
        Point(double x, double y, double z, long born) { this.x = x; this.y = y; this.z = z; this.born = born; }
    }

    private static final Map<UUID, Pet> pets = new HashMap<>();
    private static final Map<UUID, ArrayDeque<Point>> trails = new HashMap<>();
    private static final long TRAIL_LIFE = 1_400_000_000L;

    /** Pets that float instead of walking on the ground. */
    public static boolean flies(String pet) {
        return switch (pet) {
            case "bee", "ghost", "robot", "dragon", "ufo", "jelly" -> true;
            default -> false;
        };
    }

    /**
     * Moves the pet one frame closer to its spot behind the player and returns where to draw it:
     * {x, y, z, yaw, hop} in model pixels and degrees.
     */
    public static float[] pet(UUID id, String kind, double px, double py, double pz, float bodyYaw) {
        long now = System.nanoTime();
        double b = Math.toRadians(bodyYaw);
        double fx = -Math.sin(b), fz = Math.cos(b);   // forward
        double rx = -Math.cos(b), rz = -Math.sin(b);  // right hand side
        boolean fly = flies(kind);
        double tx = px + rx * 0.85 - fx * 0.75, tz = pz + rz * 0.85 - fz * 0.75;
        double ty = py + (fly ? 1.35 : 0.12);
        if (pets.size() > 64) pets.clear();
        Pet p = pets.get(id);
        if (p == null || now - p.last > 1_000_000_000L
                || Math.abs(p.x - tx) + Math.abs(p.z - tz) > 12 || Math.abs(p.y - ty) > 8) {
            p = new Pet();
            p.x = tx; p.y = ty; p.z = tz; p.yaw = 0;
            p.last = now;
            pets.put(id, p);
        }
        double dt = Math.min(0.1, (now - p.last) / 1e9);
        p.last = now;
        // walk after the player: keep a little slack so it trots behind instead of sticking to you
        double dx = tx - p.x, dz = tz - p.z, dist = Math.sqrt(dx * dx + dz * dz);
        double k = dist < 0.25 ? 0 : 1 - Math.exp(-dt * (fly ? 3.0 : 4.5) * Math.min(1.6, 0.4 + dist));
        double ox = p.x, oz = p.z;
        p.x += dx * k;
        p.z += dz * k;
        p.y += (ty - p.y) * (1 - Math.exp(-dt * (fly ? 3 : 10)));
        if (dt > 0) {
            p.vx = p.vx * 0.8 + (p.x - ox) / dt * 0.2;
            p.vz = p.vz * 0.8 + (p.z - oz) / dt * 0.2;
        }
        double speed = Math.sqrt(p.vx * p.vx + p.vz * p.vz);
        // face where it walks; when it stops, turn to look at the player
        double lx, lz;
        if (speed > 0.4) { lx = p.vx; lz = p.vz; } else { lx = px - p.x; lz = pz - p.z; }
        float[] m = toModel(px, py, pz, b, p.x + lx, p.y, p.z + lz);
        float[] at = toModel(px, py, pz, b, p.x, p.y, p.z);
        float want = (float) Math.toDegrees(Math.atan2(-(m[0] - at[0]), -(m[2] - at[2])));
        float diff = wrap(want - p.yaw);
        p.yaw = wrap(p.yaw + diff * (float) (1 - Math.exp(-dt * 8)));
        p.hop = fly ? 0 : (float) (Math.abs(Math.sin(now / 1e9 * 11)) * Math.min(1, speed / 3) * 3.5);
        return new float[]{at[0], at[1], at[2], p.yaw, p.hop};
    }

    /** Remembers where players with a trail walked (every client tick). */
    public static void tick(net.minecraft.client.MinecraftClient mc) {
        if (mc.world == null) { trails.clear(); pets.clear(); return; }
        if (!Settings.get().trailRibbon) return;
        for (net.minecraft.entity.player.PlayerEntity p : mc.world.getPlayers()) {
            if (Cosmetics.of(p.getUuid()).trail() > 0) trailStep(p.getUuid(), p.getX(), p.getY(), p.getZ());
        }
    }

    static void trailStep(UUID id, double px, double py, double pz) {
        long now = System.nanoTime();
        if (trails.size() > 64) trails.clear();
        ArrayDeque<Point> q = trails.computeIfAbsent(id, k -> new ArrayDeque<>());
        while (!q.isEmpty() && now - q.peekFirst().born > TRAIL_LIFE) q.pollFirst();
        Point last = q.peekLast();
        if (last != null && Math.abs(last.x - px) + Math.abs(last.y - py) + Math.abs(last.z - pz) > 6) q.clear();
        if (last == null || Math.abs(last.x - px) + Math.abs(last.y - py) + Math.abs(last.z - pz) > 0.15) {
            q.addLast(new Point(px, py, pz, now));
            if (q.size() > 60) q.pollFirst();
        }
    }

    /** Builds the glowing ribbon that streams behind the player. */
    public static void ribbon(UUID id, String trail, int color, double px, double py, double pz, float bodyYaw, Mesh glow) {
        ArrayDeque<Point> q = trails.get(id);
        if (q == null || q.isEmpty()) return;
        long now = System.nanoTime();
        double b = Math.toRadians(bodyYaw);
        Point[] pts = q.toArray(new Point[0]);
        int n = pts.length;
        float[][] ms = new float[n + 1][];
        float[] age = new float[n + 1];
        for (int i = 0; i < n; i++) {
            ms[i] = toModel(px, py, pz, b, pts[i].x, pts[i].y, pts[i].z);
            age[i] = Math.min(1, (now - pts[i].born) / (float) TRAIL_LIFE);
        }
        ms[n] = toModel(px, py, pz, b, px, py, pz);
        age[n] = 0;
        float lo = 0.6f, hi = trail.equals("flame") || trail.equals("soul") ? 9f : 6.5f;
        double time = now / 1e9;
        for (int i = 0; i < n; i++) {
            float[] a = ms[i], c = ms[i + 1];
            if (Math.abs(a[0] - c[0]) + Math.abs(a[2] - c[2]) < 0.01f) continue;
            int ca = colour(trail, color, i, n, time), cc = colour(trail, color, i + 1, n, time);
            float fa = 1 - age[i], fc = 1 - age[i + 1];
            int ba = alpha(ca, 0.75f * fa), bc = alpha(cc, 0.75f * fc);
            int ta = alpha(ca, 0.05f * fa), tc = alpha(cc, 0.05f * fc);
            float ha = hi * (0.5f + 0.5f * fa), hc = hi * (0.5f + 0.5f * fc);
            // bottom edge follows the feet, top edge fades out
            glow.quad4(a[0], a[1] - lo, a[2], c[0], c[1] - lo, c[2], c[0], c[1] - lo - hc, c[2], a[0], a[1] - lo - ha, a[2], ba, bc, tc, ta);
            // a flat glowing band on the ground, so it shows from behind and above too
            float dx = c[0] - a[0], dz = c[2] - a[2], len = (float) Math.sqrt(dx * dx + dz * dz);
            float wa = 4.5f * (0.35f + 0.65f * fa) / len, wc = 4.5f * (0.35f + 0.65f * fc) / len;
            float gy = Math.max(a[1], c[1]) - 0.25f;
            int ga = alpha(ca, 0.6f * fa), gc = alpha(cc, 0.6f * fc);
            glow.quad4(a[0] - dz * wa, gy, a[2] + dx * wa, c[0] - dz * wc, gy, c[2] + dx * wc,
                    c[0] + dz * wc, gy, c[2] - dx * wc, a[0] + dz * wa, gy, a[2] - dx * wa, ga, gc, gc, ga);
            glow.quad4(a[0] - dz * wa * 0.3f, gy - 0.05f, a[2] + dx * wa * 0.3f, c[0] - dz * wc * 0.3f, gy - 0.05f, c[2] + dx * wc * 0.3f,
                    c[0] + dz * wc * 0.3f, gy - 0.05f, c[2] - dx * wc * 0.3f, a[0] + dz * wa * 0.3f, gy - 0.05f, a[2] - dx * wa * 0.3f,
                    alpha(0xFFFFFFFF, 0.5f * fa), alpha(0xFFFFFFFF, 0.5f * fc), alpha(0xFFFFFFFF, 0.5f * fc), alpha(0xFFFFFFFF, 0.5f * fa));
            // a bright core line along the ground
            int ka = alpha(0xFFFFFFFF, 0.55f * fa * fa), kc = alpha(0xFFFFFFFF, 0.55f * fc * fc);
            glow.quad4(a[0], a[1] - lo, a[2], c[0], c[1] - lo, c[2], c[0], c[1] - lo - 0.9f, c[2], a[0], a[1] - lo - 0.9f, a[2], ka, kc, alpha(kc, 0), alpha(ka, 0));
        }
    }

    private static int colour(String trail, int base, int i, int n, double t) {
        return switch (trail) {
            case "rainbow" -> 0xFF000000 | java.awt.Color.HSBtoRGB((float) (i * 0.06 - t * 0.5) % 1f + 1f, 0.85f, 1f) & 0xFFFFFF;
            case "flame" -> Mesh.mix(0xFFFFE082, 0xFFFF5722, (float) i / Math.max(1, n));
            case "soul" -> Mesh.mix(0xFFB2EBF2, 0xFF00ACC1, (float) i / Math.max(1, n));
            case "magic" -> Mesh.mix(0xFFE1BEE7, 0xFF8E24AA, (float) (0.5 + 0.5 * Math.sin(i * 0.7 + t * 4)));
            case "notes" -> Mesh.mix(0xFF66BB6A, 0xFF42A5F5, (float) (0.5 + 0.5 * Math.sin(i * 0.5 + t * 3)));
            default -> base | 0xFF000000;
        };
    }

    private static int alpha(int argb, float a) {
        return Math.max(0, Math.min(255, Math.round(((argb >>> 24) & 255) * a))) << 24 | (argb & 0xFFFFFF);
    }

    /** World point to the player renderer's model pixels. */
    static float[] toModel(double px, double py, double pz, double bodyYawRad, double wx, double wy, double wz) {
        double dx = wx - px, dy = wy - (py + 1.501), dz = wz - pz;
        double c = Math.cos(bodyYawRad), s = Math.sin(bodyYawRad);
        // model +x is the player's left, -z their front, +y down
        float mx = (float) (16 * (dx * c + dz * s));
        float my = (float) (-16 * dy);
        float mz = (float) (16 * (dx * s - dz * c));
        return new float[]{mx, my, mz};
    }

    private static float wrap(float d) {
        d %= 360;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }
}
