package dev.pocketphone.client;

import dev.pocketphone.compat.VersionScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** The emote wheel: point at an emote and click (or let go of the key). */
public final class EmoteScreen extends VersionScreen {
    private int hover = -1;
    private final int keyCode;

    public EmoteScreen(int keyCode) {
        super(Text.literal("Emotes"));
        this.keyCode = keyCode;
    }

    @Override public boolean shouldPause() { return false; }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        int cx = width / 2, cy = height / 2, r = 70;
        int n = Emotes.ALL.size();
        double dx = mx - cx, dy = my - cy;
        hover = Math.hypot(dx, dy) < 18 ? -1 : (int) Math.floorMod(Math.round(Math.atan2(dx, -dy) / (2 * Math.PI) * n), n);
        Gfx.fillCircle(ctx, cx, cy, r + 22, 0x88000000);
        for (int i = 0; i < n; i++) {
            double a = i * 2 * Math.PI / n;
            int x = cx + (int) (Math.sin(a) * r), y = cy - (int) (Math.cos(a) * r);
            boolean on = i == hover;
            Gfx.fillCircle(ctx, x, y, on ? 19 : 16, on ? 0xFFFF2D55 : 0xCC2C2C2E);
            Emotes.Emote e = Emotes.ALL.get(i);
            Gfx.text(ctx, e.glyph(), x, y - 9, 0xFFFFFFFF, 1.4f, true, true);
            Gfx.text(ctx, e.name(), x, y + 5, 0xFFFFFFFF, 0.7f, true, true);
        }
        Gfx.text(ctx, hover >= 0 ? Emotes.ALL.get(hover).name() : "Emotes", cx, cy - 4, 0xFFFFFFFF, 1f, true, true);
    }

    private void pick() {
        int h = hover;
        close();
        if (h >= 0) Emotes.start(h);
    }

    @Override protected boolean onMouseDown(double x, double y, int button) { pick(); return true; }
    @Override protected void onMouseUp(double x, double y, int button) {}
    @Override protected void onMouseDrag(double x, double y, int button) {}
    @Override protected boolean onKeyDown(int key, int scancode, int modifiers) {
        if (key == 256) { close(); return true; }
        if (key >= 49 && key <= 56) { hover = key - 49; pick(); return true; }
        return true;
    }
    @Override protected void onKeyUp(int key, int scancode) { if (key == keyCode && hover >= 0) pick(); }
    @Override protected boolean onChar(String s) { return true; }
}
