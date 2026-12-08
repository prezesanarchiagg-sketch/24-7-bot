package dev.pocketphone.compat;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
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

    @Override public boolean mouseClicked(Click click, boolean doubled) { return onMouseDown(click.x(), click.y(), click.button()); }
    @Override public boolean mouseReleased(Click click) { onMouseUp(click.x(), click.y(), click.button()); return true; }
    @Override public boolean mouseDragged(Click click, double dx, double dy) { onMouseDrag(click.x(), click.y(), click.button()); return true; }
    @Override public boolean keyPressed(KeyInput key) { return onKeyDown(key.key(), key.scancode(), key.modifiers()); }
    @Override public boolean keyReleased(KeyInput key) { onKeyUp(key.key(), key.scancode()); return true; }
    @Override public boolean charTyped(CharInput input) { return input.isValidChar() && onChar(input.asString()); }

    /** Files dragged onto the game window while this screen is open. */
    protected void onFiles(java.util.List<java.nio.file.Path> paths) {}

    @Override
    public void onFilesDropped(java.util.List<java.nio.file.Path> paths) {
        onFiles(paths);
    }
}
