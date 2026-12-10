package dev.pocketphone.client;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A little bag of coloured boxes for the 3D cosmetics. Boxes are placed with a local matrix stack, then
 * sent to the game's renderer in one go (works with both the old and new render pipelines).
 */
public final class Mesh {
    private final MatrixStack local = new MatrixStack();
    private float[] v = new float[7 * 96];
    private int n; // floats used

    public Mesh push() { local.push(); return this; }
    public Mesh pop() { local.pop(); return this; }
    public Mesh move(float x, float y, float z) { local.translate(x, y, z); return this; }
    public Mesh rotX(float deg) { local.multiply(RotationAxis.POSITIVE_X.rotationDegrees(deg)); return this; }
    public Mesh rotY(float deg) { local.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(deg)); return this; }
    public Mesh rotZ(float deg) { local.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(deg)); return this; }
    public Mesh scale(float s) { local.scale(s, s, s); return this; }

    public boolean isEmpty() { return n == 0; }

    /** Raw vertex data for the item previews: x, y, z, colour, nx, ny, nz per vertex, 4 vertices per face. */
    float[] data() { return v; }

    int floats() { return n; }

    void clear() { n = 0; }

    private final Vector3f tmp = new Vector3f();

    private void vert(float x, float y, float z, int argb, float nx, float ny, float nz) {
        if (n + 7 > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
        Matrix4f pm = local.peek().getPositionMatrix();
        Matrix3f nm = local.peek().getNormalMatrix();
        pm.transformPosition(x, y, z, tmp);
        v[n++] = tmp.x; v[n++] = tmp.y; v[n++] = tmp.z;
        v[n++] = Float.intBitsToFloat(argb);
        nm.transform(nx, ny, nz, tmp);
        v[n++] = tmp.x; v[n++] = tmp.y; v[n++] = tmp.z;
    }

    private void face(float[] a, float[] b, float[] c, float[] d, int argb, float nx, float ny, float nz) {
        face(a, b, c, d, argb, argb, argb, argb, nx, ny, nz);
    }

    private void face(float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd, float nx, float ny, float nz) {
        vert(a[0], a[1], a[2], ca, nx, ny, nz);
        vert(b[0], b[1], b[2], cb, nx, ny, nz);
        vert(c[0], c[1], c[2], cc, nx, ny, nz);
        vert(d[0], d[1], d[2], cd, nx, ny, nz);
    }

    /**
     * A box between two corners. Shaded like it's lit from above and a little from the left: a bright top, sides
     * that fade from light at the top to a cool shadow at the bottom, and a dark underside. This gives depth even
     * to glowing parts.
     */
    public Mesh box(float x1, float y1, float z1, float x2, float y2, float z2, int argb) {
        float[] a = {x1, y1, z1}, b = {x2, y1, z1}, c = {x2, y2, z1}, d = {x1, y2, z1};
        float[] e = {x1, y1, z2}, f = {x2, y1, z2}, g = {x2, y2, z2}, h = {x1, y2, z2};
        int top = tone(argb, 1.12f), bottom = tone(argb, 0.5f);
        // model space: -y is up, so y1 is the top edge of the side faces
        face(a, b, f, e, top, tone(argb, 1.06f), tone(argb, 1.0f), tone(argb, 1.08f), 0, -1, 0);
        face(h, g, c, d, bottom, 0, 1, 0);
        side(d, c, b, a, argb, 0.86f, 0, 0, -1);   // front
        side(e, f, g, h, argb, 0.74f, 0, 0, 1);    // back
        side(a, e, h, d, argb, 0.97f, -1, 0, 0);   // left: towards the light
        side(b, c, g, f, argb, 0.78f, 1, 0, 0);    // right
        return this;
    }

    /** A side face whose colour runs from lit (top edge) to shadow (bottom edge). */
    private void side(float[] p, float[] q, float[] r, float[] s, int argb, float base, float nx, float ny, float nz) {
        float lo = Math.min(Math.min(p[1], q[1]), Math.min(r[1], s[1])), hi = Math.max(Math.max(p[1], q[1]), Math.max(r[1], s[1]));
        float span = Math.max(0.001f, hi - lo);
        face(p, q, r, s, tone(argb, base * (1.1f - 0.38f * (p[1] - lo) / span)), tone(argb, base * (1.1f - 0.38f * (q[1] - lo) / span)),
                tone(argb, base * (1.1f - 0.38f * (r[1] - lo) / span)), tone(argb, base * (1.1f - 0.38f * (s[1] - lo) / span)), nx, ny, nz);
    }

    /** A box centred on (x, y, z). */
    public Mesh cube(float x, float y, float z, float size, int argb) {
        float h = size / 2;
        return box(x - h, y - h, z - h, x + h, y + h, z + h, argb);
    }

    /** A flat four-corner shape (seen from both sides). The first corner is the root: a little darker. */
    public Mesh quad(float x1, float y1, float z1, float x2, float y2, float z2,
                     float x3, float y3, float z3, float x4, float y4, float z4, int argb) {
        return quad(x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, tone(argb, 0.7f), argb);
    }

    /** A flat shape that fades from the root colour (first corner) to the tip colour (the far corners). */
    public Mesh quad(float x1, float y1, float z1, float x2, float y2, float z2,
                     float x3, float y3, float z3, float x4, float y4, float z4, int root, int tip) {
        int mid = mix(root, tip, 0.55f);
        face(new float[]{x1, y1, z1}, new float[]{x2, y2, z2}, new float[]{x3, y3, z3}, new float[]{x4, y4, z4}, root, mid, tip, mid, 0, 0, -1);
        return this;
    }

    /** A flat shape with its own colour at each corner (for fading ribbons). */
    public Mesh quad4(float x1, float y1, float z1, float x2, float y2, float z2,
                      float x3, float y3, float z3, float x4, float y4, float z4, int c1, int c2, int c3, int c4) {
        float[] a = {x1, y1, z1}, b = {x2, y2, z2}, c = {x3, y3, z3}, d = {x4, y4, z4};
        face(a, b, c, d, c1, c2, c3, c4, 0, 0, -1);
        face(d, c, b, a, c4, c3, c2, c1, 0, 0, 1);
        return this;
    }

    static int shade(int argb, float f) { return tone(argb, f); }

    /**
     * Lighter or darker without going muddy: shadows lean cool and keep their colour, highlights lean warm and
     * towards white.
     */
    static int tone(int argb, float f) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        if (f >= 1) {
            float k = Math.min(1, (f - 1) * 1.6f);
            r = Math.round(r + (255 - r) * k);
            g = Math.round(g + (248 - g) * k * 0.92f);
            b = Math.round(b + (230 - b) * k * 0.8f);
        } else {
            r = Math.round(r * f);
            g = Math.round(g * (f * 0.96f + 0.02f));
            b = Math.round(b * Math.min(1, f + 0.12f) + 6 * (1 - f));
        }
        return (argb & 0xFF000000) | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    static int mix(int c1, int c2, float t) {
        int a = Math.round(((c1 >>> 24) & 255) * (1 - t) + ((c2 >>> 24) & 255) * t);
        int r = Math.round(((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
        int g = Math.round(((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
        int b = Math.round((c1 & 255) * (1 - t) + (c2 & 255) * t);
        return a << 24 | r << 16 | g << 8 | b;
    }

    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }

    /** Sends the boxes to the game, placed by entry. */
    public void emit(MatrixStack.Entry entry, VertexConsumer vc, int light, int overlay) {
        for (int i = 0; i < n; i += 7) {
            vc.vertex(entry, v[i], v[i + 1], v[i + 2]).color(Float.floatToRawIntBits(v[i + 3])).texture(0.5f, 0.5f)
                    .overlay(overlay).light(light).normal(entry, v[i + 4], v[i + 5], v[i + 6]);
        }
    }
}
