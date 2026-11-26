package pl.napojhelper;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;

/** Ustawienia HUD: przeciąganie myszką, skala, przezroczystość, co pokazywać. */
public class SettingsScreen extends Screen {
    private final Screen parent;
    private boolean dragging;
    private double offX, offY;

    public SettingsScreen(Screen parent) {
        super(Text.literal("Napoj Helper — ustawienia HUD"));
        this.parent = parent;
    }

    private static class Slider extends SliderWidget {
        private final String label;
        private final double min, max;
        private final Consumer<Double> set;
        private final DoubleFunction<String> fmt;

        Slider(int x, int y, int w, int h, String label, double min, double max, double val, Consumer<Double> set, DoubleFunction<String> fmt) {
            super(x, y, w, h, Text.empty(), (val - min) / (max - min));
            this.label = label; this.min = min; this.max = max; this.set = set; this.fmt = fmt;
            updateMessage();
        }
        double real() { return min + value * (max - min); }
        @Override protected void updateMessage() { setMessage(Text.literal(label + ": " + fmt.apply(real()))); }
        @Override protected void applyValue() { set.accept(real()); }
    }

    private CyclingButtonWidget<Boolean> toggle(int x, int y, int w, int h, String label, Supplier<Boolean> get, Consumer<Boolean> set) {
        return CyclingButtonWidget.onOffBuilder(get.get())
                .build(x, y, w, h, Text.literal(label), (b, v) -> { set.accept(v); NapojHelper.cfg.markDirty(); });
    }

    @Override
    protected void init() {
        Config c = NapojHelper.cfg;
        int colW = 130, gap = 4;
        int x2 = width - colW - 6, x1 = x2 - colW - gap;
        int y = 18;
        int row = Math.max(17, Math.min(22, (height - y - 4) / 11));
        int bh = row - 2;

        // kolumna 1: wygląd
        addDrawableChild(new Slider(x1, y, colW, bh, "Skala", 0.4, 2.0, c.hudScale, v -> c.hudScale = Math.round(v * 20) / 20.0, v -> String.format("%.0f%%", v * 100)));
        addDrawableChild(new Slider(x1, y + row, colW, bh, "Tło", 0, 255, c.hudBgAlpha, v -> c.hudBgAlpha = (int) Math.round(v), v -> String.format("%.0f%%", v / 2.55)));
        addDrawableChild(toggle(x1, y + row * 2, colW, bh, "Kompaktowy", () -> c.hudCompact, v -> c.hudCompact = v));
        addDrawableChild(new Slider(x1, y + row * 3, colW, bh, "Palet na liście", 1, 8, c.hudMaxPallets, v -> c.hudMaxPallets = (int) Math.round(v), v -> String.valueOf(Math.round(v))));
        addDrawableChild(toggle(x1, y + row * 4, colW, bh, "Zegar", () -> c.showClock, v -> c.showClock = v));
        addDrawableChild(toggle(x1, y + row * 5, colW, bh, "Czas w strefie", () -> c.showSession, v -> c.showSession = v));
        addDrawableChild(toggle(x1, y + row * 6, colW, bh, "Napoje", () -> c.showDrinks, v -> c.showDrinks = v));
        addDrawableChild(toggle(x1, y + row * 7, colW, bh, "Lama", () -> c.showLlama, v -> c.showLlama = v));
        addDrawableChild(toggle(x1, y + row * 8, colW, bh, "Palety / trasa", () -> c.showRoute, v -> c.showRoute = v));
        addDrawableChild(toggle(x1, y + row * 9, colW, bh, "Linie scoreboarda", () -> c.sbShowWatched, v -> c.sbShowWatched = v));
        addDrawableChild(toggle(x1, y + row * 10, colW, bh, "Opis tylko najbl.", () -> c.expandOnlyNext, v -> c.expandOnlyNext = v));
        addDrawableChild(toggle(x2, y + row * 10, colW, bh, "Eventy bez godzin", () -> c.showUnknownEvents, v -> c.showUnknownEvents = v));

        // kolumna 2: eventy
        addDrawableChild(toggle(x2, y, colW, bh, "Eventy", () -> c.showEvents, v -> c.showEvents = v));
        int i = 1;
        for (Config.EventDef e : c.events) {
            if (i > 7) break;
            String n = e.name.length() > 14 ? e.name.substring(0, 13) + "…" : e.name;
            addDrawableChild(toggle(x2, y + row * i, colW, bh, n, () -> e.show, v -> e.show = v));
            i++;
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Reset pozycji"), b -> { c.hudX = 4; c.hudY = 4; c.markDirty(); })
                .dimensions(x2, y + row * 8, colW, bh).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Gotowe"), b -> close())
                .dimensions(x2, y + row * 9, colW, bh).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // najpierw podgląd HUD, potem przyciski na wierzchu (bez rozmycia tła)
        ctx.fill(0, 0, width, height, 0x50000000);
        if (client != null) Hud.draw(ctx, client, NapojHelper.cfg, true);
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawCenteredTextWithShadow(textRenderer, "Przeciągnij HUD myszką · H otwiera to okno", width / 2, 5, 0xFFFFFF55);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (super.mouseClicked(click, doubled)) return true;
        if (click.button() == 0 && click.x() >= Hud.lastX && click.x() <= Hud.lastX + Hud.lastW
                && click.y() >= Hud.lastY && click.y() <= Hud.lastY + Hud.lastH) {
            dragging = true;
            offX = click.x() - Hud.lastX;
            offY = click.y() - Hud.lastY;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragging) {
            NapojHelper.cfg.hudX = (int) Math.max(0, click.x() - offX);
            NapojHelper.cfg.hudY = (int) Math.max(0, click.y() - offY);
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (dragging) { dragging = false; NapojHelper.cfg.markDirty(); return true; }
        return super.mouseReleased(click);
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {}

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void close() {
        NapojHelper.cfg.save();
        if (client != null) client.setScreen(parent);
    }
}
