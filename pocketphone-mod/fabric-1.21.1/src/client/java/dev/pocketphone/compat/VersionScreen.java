package dev.pocketphone.compat;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Turns this version's input events into plain numbers for the shared phone screen. */
public abstract class VersionScreen extends Screen {
    protected VersionScreen(Text title) { super(title); }

    protected abstract boolean onMouseDown(double x, double y, int button);
    protected abstract void onMouseUp(double x, double y, int button);
    protected abstract void onMouseDrag(double x, double y, int button);
    protected abstract boolean onKeyDown(int key, int scancode, int modifiers);
    protected abstract void onKeyUp(int key, int scancode);
    protected abstract boolean onChar(String s);

    @Override public boolean mouseClicked(double x, double y, int button) { return onMouseDown(x, y, button); }
    @Override public boolean mouseReleased(double x, double y, int button) { onMouseUp(x, y, button); return true; }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) { onMouseDrag(x, y, button); return true; }
    @Override public boolean keyPressed(int key, int scancode, int modifiers) { return onKeyDown(key, scancode, modifiers); }
    @Override public boolean keyReleased(int key, int scancode, int modifiers) { onKeyUp(key, scancode); return true; }
    @Override public boolean charTyped(char chr, int modifiers) { return onChar(String.valueOf(chr)); }

    /** Files dragged onto the game window while this screen is open. */
    protected void onFiles(java.util.List<java.nio.file.Path> paths) {}

    @Override
    public void filesDragged(java.util.List<java.nio.file.Path> paths) {
        onFiles(paths);
    }
}
