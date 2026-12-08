package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import dev.pocketphone.compat.VersionScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/** The Browser app's page filling the whole game window (for films and bigger sites). Esc goes back to the phone. */
public final class WebScreen extends VersionScreen {
    private static final int BAR = 18;
    private final BrowserApp app;
    private final WebView web;
    private String editing; // address being typed, or null
    private int mods;

    WebScreen(BrowserApp app, WebView web) {
        super(Text.literal("Browser"));
        this.app = app;
        this.web = web;
    }

    private double scale() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.getWindow().getFramebufferWidth() / (double) Math.max(1, mc.getWindow().getScaledWidth());
    }

    private int px(double x) { return (int) Math.round(x * scale()); }
    private int py(double y) { return (int) Math.round((y - BAR) * scale()); }
    private boolean inPage(double x, double y) { return y >= BAR; }

    @Override
    protected void init() {
        web.resize(px(width), px(height - BAR));
        web.focus(true);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0xFF000000);
        web.resize(px(width), px(height - BAR));
        Identifier tex = web.texture();
        if (tex != null) Compat.texture(ctx, tex, 0, BAR, width, height - BAR, web.width(), web.height());
        else ctx.drawCenteredTextWithShadow(textRenderer, "Loading…", width / 2, height / 2, 0xFFB0B0B8);
        ctx.fill(0, 0, width, BAR, 0xFF1C1C1E);
        int x = 4;
        x = barButton(ctx, x, "←", web.canBack());
        x = barButton(ctx, x, "→", web.canForward());
        x = barButton(ctx, x, web.loading() ? "✕" : "⟳", true);
        int urlRight = width - 92;
        ctx.fill(x + 2, 3, urlRight, BAR - 3, editing != null ? 0xFF3A3A3C : 0xFF2C2C2E);
        String shown = editing != null ? editing + (System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "") : web.url();
        ctx.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(shown, urlRight - x - 8), x + 6, 5, 0xFFFFFFFF);
        ctx.fill(width - 88, 3, width - 46, BAR - 3, 0xFF34C759);
        ctx.drawCenteredTextWithShadow(textRenderer, "Phone", width - 67, 5, 0xFFFFFFFF);
        ctx.fill(width - 42, 3, width - 4, BAR - 3, 0xFF0A84FF);
        ctx.drawCenteredTextWithShadow(textRenderer, "On PC", width - 23, 5, 0xFFFFFFFF);
    }

    private int barButton(DrawContext ctx, int x, String glyph, boolean on) {
        ctx.fill(x, 3, x + 14, BAR - 3, on ? 0xFF3A3A3C : 0xFF242426);
        ctx.drawCenteredTextWithShadow(textRenderer, glyph, x + 7, 5, on ? 0xFFFFFFFF : 0xFF6E6E73);
        return x + 16;
    }

    @Override
    protected boolean onMouseDown(double x, double y, int button) {
        if (y < BAR) {
            editing = null;
            if (x >= 4 && x < 18) web.back();
            else if (x >= 20 && x < 34) web.forward();
            else if (x >= 36 && x < 50) { if (web.loading()) web.load(web.url()); else web.reload(); }
            else if (x >= width - 88 && x < width - 46) close();
            else if (x >= width - 42) BrowserApp.openOnComputer(web.url());
            else if (x >= 52) editing = "";
            return true;
        }
        editing = null;
        web.focus(true);
        web.mouseMove(px(x), py(y));
        web.mouseDown(px(x), py(y), button);
        return true;
    }

    @Override
    protected void onMouseUp(double x, double y, int button) {
        if (inPage(x, y)) web.mouseUp(px(x), py(y), button);
    }

    @Override
    protected void onMouseDrag(double x, double y, int button) {
        web.mouseMove(px(x), py(y));
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (inPage(x, y)) web.mouseMove(px(x), py(y));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (inPage(x, y)) web.wheel(px(x), py(y), vertical);
        return true;
    }

    @Override
    protected boolean onKeyDown(int key, int scancode, int modifiers) {
        mods = modifiers;
        if (editing != null) {
            boolean ctrl = (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
            switch (key) {
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                    String u = BrowserApp.toUrl(editing);
                    editing = null;
                    if (u != null) { web.load(u); BrowserApp.addHistory(Settings.get(), u); }
                }
                case GLFW.GLFW_KEY_ESCAPE -> editing = null;
                case GLFW.GLFW_KEY_BACKSPACE -> { if (!editing.isEmpty()) editing = editing.substring(0, editing.length() - 1); }
                case GLFW.GLFW_KEY_V -> { if (ctrl) editing += MinecraftClient.getInstance().keyboard.getClipboard().strip(); }
                default -> {}
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) { close(); return true; }
        web.keyDown(key, scancode, modifiers);
        return true;
    }

    @Override
    protected void onKeyUp(int key, int scancode) {
        if (editing == null) web.keyUp(key, scancode, mods);
    }

    @Override
    protected boolean onChar(String s) {
        if (editing != null) {
            for (char c : s.toCharArray()) if (c >= 32 && editing.length() < 500) editing += c;
            return true;
        }
        for (char c : s.toCharArray()) web.typed(c, mods);
        return true;
    }

    @Override
    public boolean shouldPause() { return false; }

    private boolean toPhone;

    @Override
    public void close() {
        toPhone = true;
        app.leftFullScreen();
        MinecraftClient.getInstance().setScreen(new PhoneScreen(PhoneScreen.App.EXTRA));
    }

    @Override
    public void removed() {
        if (!toPhone) app.closeWeb(); // left some other way (disconnect, another screen)
    }
}
