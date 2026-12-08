package dev.pocketphone.client;

/**
 * An app on the phone that lives in its own file. PhoneScreen gives it a {@link PhoneScreen.Ui} to draw with
 * and passes on typing, keys and mouse drags.
 */
public abstract class MiniApp {
    /** Draw the app. Called every frame while it is open. */
    public abstract void draw(PhoneScreen.Ui ui);

    /** Text box "name" was submitted (Enter). Return true to keep typing in it. */
    public boolean submit(PhoneScreen.Ui ui, String name, String text) { return false; }

    /** A key was pressed while not typing. Return true if the app used it (it won't reach the game). */
    public boolean key(PhoneScreen.Ui ui, int key) { return false; }

    /** Mouse pressed on the screen where no button is. Return true to start a drag. */
    public boolean mouseDown(PhoneScreen.Ui ui, double x, double y) { return false; }

    public void mouseDrag(PhoneScreen.Ui ui, double x, double y) {}

    public void mouseUp(PhoneScreen.Ui ui) {}

    /** Mouse wheel; return true if the app used it (otherwise the page scrolls). */
    public boolean wheel(PhoneScreen.Ui ui, double amount) { return false; }

    /** True while the app wants every key and typed letter (e.g. typing into a web page). Esc stops it. */
    public boolean capturesKeys() { return false; }

    public void rawKey(int key, int scancode, int mods, boolean down) {}

    public void typed(String chars) {}

    /** Esc pressed while {@link #capturesKeys()} was true. */
    public void releaseKeys() {}

    /** Black background (games, music) instead of the normal light/dark one. */
    public boolean dark() { return false; }

    /** Called when the app is opened. */
    public void opened(PhoneScreen.Ui ui) {}

    /** Called when leaving the app or closing the phone. */
    public void closed() {}
}
