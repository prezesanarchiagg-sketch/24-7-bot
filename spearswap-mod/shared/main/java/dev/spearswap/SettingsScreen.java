package dev.spearswap;

import dev.spearswap.compat.VersionScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** In-game settings: click a key, press the new one. Opened with J or /spearswap. */
public class SettingsScreen extends VersionScreen {
    private final Screen parent;
    private KeyBinding waiting;
    private boolean logged;

    private static final String[] KEY_NAMES = {"Swap to spear", "Swap to mace", "Swap to sword", "Swap to axe", "Auto swap on/off", "Open this menu"};

    private record Toggle(String name, BooleanSupplier get, Consumer<Boolean> set) {}
    private static final Toggle[] TOGGLES = {
            new Toggle("Spear key also jabs (insta left click)", () -> Config.spearKeyAttacks, v -> Config.spearKeyAttacks = v),
            new Toggle("Mace key also attacks", () -> Config.maceKeyAttacks, v -> Config.maceKeyAttacks = v),
            new Toggle("Sword key also attacks", () -> Config.swordKeyAttacks, v -> Config.swordKeyAttacks = v),
            new Toggle("Axe key also attacks", () -> Config.axeKeyAttacks, v -> Config.axeKeyAttacks = v),
            new Toggle("Auto swap after a spear jab", () -> Config.autoSwap, v -> Config.autoSwap = v),
            new Toggle("Take items from the inventory", () -> Config.pullFromInventory, v -> Config.pullFromInventory = v),
            new Toggle("Press again to go back", () -> Config.pressAgainToGoBack, v -> Config.pressAgainToGoBack = v),
    };
    private static final int BTN_W = 110;
    private static final int ROWS = KEY_NAMES.length + TOGGLES.length;

    public SettingsScreen(Screen parent) { super(Text.literal("Spear Swap")); this.parent = parent; }

    /** Row height that fits every row on screen. */
    private int row() { return Math.max(12, Math.min(20, (height - 40) / ROWS)); }
    private int bh() { return row() - 2; }
    private int left() { return width / 2 - 160; }
    private int top() { return Math.max(26, height / 2 - (ROWS * row() + 6) / 2 + 6); }
    private int btnX() { return left() + 320 - BTN_W; }
    private int rowY(int i) { return top() + i * row() + (i >= KEY_NAMES.length ? 6 : 0); }
    private int doneX() { return width - 56; }
    private int doneY() { return 4; }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        c.drawCenteredTextWithShadow(textRenderer, Text.literal("Spear Swap: click a key, then press the new one (Esc = none)"), width / 2, top() - 14, 0xFFFFFFFF);
        for (int i = 0; i < ROWS; i++) {
            int y = rowY(i);
            boolean isKey = i < KEY_NAMES.length;
            String label = isKey ? KEY_NAMES[i] : TOGGLES[i - KEY_NAMES.length].name();
            c.drawTextWithShadow(textRenderer, Text.literal(label), left(), y + (bh() - 8) / 2 + 1, 0xFFFFFFFF);
            String value;
            int color = 0xFFFFFFFF;
            if (isKey) {
                KeyBinding k = SpearSwapClient.ALL[i];
                value = k == waiting ? "> press a key <" : k.getBoundKeyLocalizedText().getString();
                if (k == waiting) color = 0xFFFFFF55;
            } else {
                boolean on = TOGGLES[i - KEY_NAMES.length].get().getAsBoolean();
                value = on ? "ON" : "OFF";
                color = on ? 0xFF55FF55 : 0xFFFF5555;
            }
            button(c, btnX(), y, BTN_W, value, color, mx, my);
        }
        if (System.getProperty("spearswap.test") != null && !logged) {
            logged = true;
            double f = client.getWindow().getScaleFactor();
            SpearSwapClient.LOG.info("SSBTN {} {}", (int) ((btnX() + BTN_W / 2) * f), (int) ((rowY(0) + bh() / 2) * f));
        }
        button(c, doneX(), doneY(), 52, "Done", 0xFFFFFFFF, mx, my);
    }

    private void button(DrawContext c, int x, int y, int w, String text, int color, int mx, int my) {
        int h = bh();
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        c.fill(x, y, x + w, y + h, hover ? 0xFF5A5A5A : 0xFF333333);
        c.fill(x, y, x + w, y + 1, 0xFF888888);
        c.drawCenteredTextWithShadow(textRenderer, Text.literal(text), x + w / 2, y + (h - 8) / 2 + 1, color);
    }

    private void bind(InputUtil.Key key) {
        waiting.setBoundKey(key);
        KeyBinding.updateKeysByCode();
        client.options.write();
        waiting = null;
    }

    @Override
    protected boolean onMouseDown(double x, double y, int button) {
        if (waiting != null) { bind(InputUtil.Type.MOUSE.createFromCode(button)); return true; }
        if (button != 0) return false;
        for (int i = 0; i < ROWS; i++) {
            int ry = rowY(i);
            if (x >= btnX() && x < btnX() + BTN_W && y >= ry && y < ry + bh()) {
                if (i < KEY_NAMES.length) waiting = SpearSwapClient.ALL[i];
                else { Toggle t = TOGGLES[i - KEY_NAMES.length]; t.set().accept(!t.get().getAsBoolean()); Config.save(); }
                return true;
            }
        }
        if (x >= doneX() && x < doneX() + 52 && y >= doneY() && y < doneY() + bh()) { close(); return true; }
        return false;
    }

    @Override
    protected boolean onKeyDown(int key, int scancode) {
        if (waiting != null) {
            bind(key == GLFW.GLFW_KEY_ESCAPE ? InputUtil.UNKNOWN_KEY : InputUtil.Type.KEYSYM.createFromCode(key));
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) { close(); return true; }
        return false;
    }

    @Override
    public void close() { Config.save(); client.setScreen(parent); }

    @Override
    public boolean shouldPause() { return false; }
}
