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
        vert(a[0], a[1], a[2], argb, nx, ny, nz);
        vert(b[0], b[1], b[2], argb, nx, ny, nz);
        vert(c[0], c[1], c[2], argb, nx, ny, nz);
        vert(d[0], d[1], d[2], argb, nx, ny, nz);
    }

    /** A box between two corners. Sides are shaded a little so it reads as 3D even when glowing. */
    public Mesh box(float x1, float y1, float z1, float x2, float y2, float z2, int argb) {
        int side = shade(argb, 0.82f), bottom = shade(argb, 0.68f);
        float[] a = {x1, y1, z1}, b = {x2, y1, z1}, c = {x2, y2, z1}, d = {x1, y2, z1};
        float[] e = {x1, y1, z2}, f = {x2, y1, z2}, g = {x2, y2, z2}, h = {x1, y2, z2};
        // model space: -y is up
        face(a, b, f, e, argb, 0, -1, 0);   // top
        face(h, g, c, d, bottom, 0, 1, 0);  // bottom
        face(d, c, b, a, side, 0, 0, -1);   // front
        face(e, f, g, h, side, 0, 0, 1);    // back
        face(a, e, h, d, shade(argb, 0.9f), -1, 0, 0);
        face(b, c, g, f, shade(argb, 0.9f), 1, 0, 0);
        return this;
    }

    /** A box centred on (x, y, z). */
    public Mesh cube(float x, float y, float z, float size, int argb) {
        float h = size / 2;
        return box(x - h, y - h, z - h, x + h, y + h, z + h, argb);
    }

    /** A flat four-corner shape (seen from both sides). */
    public Mesh quad(float x1, float y1, float z1, float x2, float y2, float z2,
                     float x3, float y3, float z3, float x4, float y4, float z4, int argb) {
        face(new float[]{x1, y1, z1}, new float[]{x2, y2, z2}, new float[]{x3, y3, z3}, new float[]{x4, y4, z4}, argb, 0, 0, -1);
        return this;
    }

    static int shade(int argb, float f) {
        int r = Math.min(255, Math.round(((argb >> 16) & 255) * f));
        int g = Math.min(255, Math.round(((argb >> 8) & 255) * f));
        int b = Math.min(255, Math.round((argb & 255) * f));
        return (argb & 0xFF000000) | r << 16 | g << 8 | b;
    }

    /** Sends the boxes to the game, placed by entry. */
    public void emit(MatrixStack.Entry entry, VertexConsumer vc, int light, int overlay) {
        for (int i = 0; i < n; i += 7) {
            vc.vertex(entry, v[i], v[i + 1], v[i + 2]).color(Float.floatToRawIntBits(v[i + 3])).texture(0.5f, 0.5f)
                    .overlay(overlay).light(light).normal(entry, v[i + 4], v[i + 5], v[i + 6]);
        }
    }
}
