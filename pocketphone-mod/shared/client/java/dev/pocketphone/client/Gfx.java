package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;

import java.util.UUID;

/** Small drawing helpers: rounded rectangles, circles, scaled text and player heads. */
public final class Gfx {
    private Gfx() {}

    public static void roundRect(DrawContext ctx, int x1, int y1, int x2, int y2, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
        ctx.fill(x1, y1 + r, x2, y2 - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(r * r - dy * dy));
            ctx.fill(x1 + inset, y1 + i, x2 - inset, y1 + i + 1, color);
            ctx.fill(x1 + inset, y2 - i - 1, x2 - inset, y2 - i, color);
        }
    }

    public static void fillCircle(DrawContext ctx, int cx, int cy, int r, int color) {
        for (int dy = -r; dy < r; dy++) {
            double yy = dy + 0.5;
            int dx = (int) Math.round(Math.sqrt(r * r - yy * yy));
            ctx.fill(cx - dx, cy + dy, cx + dx, cy + dy + 1, color);
        }
    }

    public static void head(DrawContext ctx, UUID uuid, int x, int y, int size) {
        Compat.head(ctx, uuid, x, y, size);
    }

    public static void text(DrawContext ctx, String s, float x, float y, int color, float scale, boolean centered, boolean shadow) {
        var tr = MinecraftClient.getInstance().textRenderer;
        Compat.push(ctx);
        Compat.translate(ctx, x, y);
        Compat.scale(ctx, scale, scale);
        ctx.drawText(tr, s, centered ? -tr.getWidth(s) / 2 : 0, 0, color, shadow);
        Compat.pop(ctx);
    }

    public static void text(DrawContext ctx, OrderedText s, float x, float y, int color, float scale) {
        var tr = MinecraftClient.getInstance().textRenderer;
        Compat.push(ctx);
        Compat.translate(ctx, x, y);
        Compat.scale(ctx, scale, scale);
        ctx.drawText(tr, s, 0, 0, color, false);
        Compat.pop(ctx);
    }

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    public static float ease(float t) {
        t = Math.max(0, Math.min(1, t));
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    public static int alpha(int color, float a) {
        int al = Math.round(((color >>> 24) & 0xFF) * Math.max(0, Math.min(1, a)));
        return (al << 24) | (color & 0xFFFFFF);
    }
}
