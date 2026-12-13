package dev.spearswap.compat;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Turns this version's input events into plain numbers for the shared settings screen. */
public abstract class VersionScreen extends Screen {
    protected VersionScreen(Text title) { super(title); }
    protected abstract boolean onMouseDown(double x, double y, int button);
    protected abstract boolean onKeyDown(int key, int scancode);
    @Override public boolean mouseClicked(double x, double y, int button) { return onMouseDown(x, y, button); }
    @Override public boolean keyPressed(int key, int scancode, int modifiers) { return onKeyDown(key, scancode); }
}
