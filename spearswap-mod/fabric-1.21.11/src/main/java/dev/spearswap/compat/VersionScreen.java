package dev.spearswap.compat;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

/** Turns this version's input events into plain numbers for the shared settings screen. */
public abstract class VersionScreen extends Screen {
    protected VersionScreen(Text title) { super(title); }
    protected abstract boolean onMouseDown(double x, double y, int button);
    protected abstract boolean onKeyDown(int key, int scancode);
    @Override public boolean mouseClicked(Click click, boolean doubled) { return onMouseDown(click.x(), click.y(), click.button()); }
    @Override public boolean keyPressed(KeyInput key) { return onKeyDown(key.key(), key.scancode()); }
}
