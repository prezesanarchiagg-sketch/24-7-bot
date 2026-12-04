package dev.kitsune.visuals;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Emote wheel: buttons arranged in a circle. */
public final class EmoteScreen extends Screen {
    public EmoteScreen() {
        super(Text.translatable("screen.kitsune-visuals.emotes"));
    }

    @Override
    protected void init() {
        Emotes.Emote[] all = Emotes.Emote.values();
        int cx = width / 2, cy = height / 2, radius = Math.min(width, height) / 4 + 20;
        for (int i = 0; i < all.length; i++) {
            Emotes.Emote e = all[i];
            double ang = -Math.PI / 2 + Math.PI * 2 * i / all.length;
            int x = cx + (int) (Math.cos(ang) * radius) - 40;
            int y = cy + (int) (Math.sin(ang) * radius) - 10;
            addDrawableChild(ButtonWidget.builder(Text.literal(e.label), b -> {
                close();
                Emotes.play(e);
            }).dimensions(x, y, 80, 20).build());
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Stop"), b -> {
            Emotes.stop();
            close();
        }).dimensions(cx - 30, cy - 10, 60, 20).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 20,
                Colors.argb(Colors.chroma(0), 1f));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
