package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Identifier;

import java.lang.reflect.Method;

/**
 * A real web page inside Minecraft, drawn by the Rinku mod (Chromium) when it's installed. Everything goes
 * through reflection so Pocket Phone works fine without it; the Browser app then falls back to its text reader.
 */
final class WebView {
    private static boolean tried, ok;
    private static Method isInitialized, createBrowser;

    private final Object browser;
    private int w, h;
    private boolean closed;

    private WebView(Object browser) { this.browser = browser; }

    /** True when the Rinku mod is in the mods folder. */
    static boolean installed() {
        return FabricLoader.getInstance().isModLoaded("rinku");
    }

    private static boolean init() {
        if (tried) return ok;
        tried = true;
        if (!installed()) return false;
        try {
            Class<?> r = Class.forName("de.keksuccino.rinku.Rinku", true, WebView.class.getClassLoader());
            isInitialized = r.getMethod("isInitialized");
            createBrowser = r.getMethod("createBrowser", String.class, boolean.class);
            ok = true;
        } catch (Throwable t) {
            PocketPhone.LOG.warn("Pocket Phone: couldn't hook into Rinku, the browser will use its text reader", t);
        }
        return ok;
    }

    /** True when real pages can be shown (Rinku installed and its Chromium is ready). */
    static boolean ready() {
        if (!init()) return false;
        try { return (boolean) isInitialized.invoke(null); } catch (Throwable t) { return false; }
    }

    static WebView open(String url) {
        if (!ready()) return null;
        try {
            return new WebView(createBrowser.invoke(null, url, false));
        } catch (Throwable t) {
            PocketPhone.LOG.warn("Pocket Phone: couldn't open a web page", t);
            return null;
        }
    }

    private static final java.util.Map<String, Method> methods = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<String> missing = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private Method find(String name, Class<?>[] types) {
        String key = name + java.util.Arrays.toString(types);
        Method m = methods.get(key);
        if (m != null || missing.contains(key)) return m;
        try {
            m = browser.getClass().getMethod(name, types);
            // some methods come from Chromium classes that aren't public; allow calling them anyway
            try { m.setAccessible(true); } catch (Throwable ignored) {}
            methods.put(key, m);
        } catch (NoSuchMethodException e) {
            missing.add(key);
            PocketPhone.LOG.warn("Pocket Phone: this Rinku version has no {}", name);
        }
        return m;
    }

    private Object call(String name, Class<?>[] types, Object... args) {
        if (closed) return null;
        Method m = find(name, types);
        if (m == null) return null;
        try {
            return m.invoke(browser, args);
        } catch (Throwable t) {
            PocketPhone.LOG.debug("Pocket Phone: web page call {} failed", name, t);
            return null;
        }
    }

    private static final Class<?>[] NONE = {}, I2 = {int.class, int.class}, I3 = {int.class, int.class, int.class};

    void load(String url) { call("loadURL", new Class<?>[]{String.class}, url); }
    void back() { call("goBack", NONE); }
    void forward() { call("goForward", NONE); }
    void reload() { call("reload", NONE); }
    boolean canBack() { return Boolean.TRUE.equals(call("canGoBack", NONE)); }
    boolean canForward() { return Boolean.TRUE.equals(call("canGoForward", NONE)); }
    boolean loading() { return Boolean.TRUE.equals(call("isLoading", NONE)); }
    String url() { Object u = call("getURL", NONE); return u == null ? "" : u.toString(); }
    void focus(boolean on) { call("setFocus", new Class<?>[]{boolean.class}, on); }

    /** Page size in real pixels. */
    void resize(int pw, int ph) {
        pw = Math.max(16, pw);
        ph = Math.max(16, ph);
        if (pw == w && ph == h) return;
        w = pw;
        h = ph;
        call("resize", I2, pw, ph);
    }

    int width() { return w; }
    int height() { return h; }

    Identifier texture() {
        if (!Boolean.TRUE.equals(call("isTextureReady", NONE))) return null;
        Object id = call("getTextureIdentifier", NONE);
        return id instanceof Identifier i ? i : null;
    }

    void mouseMove(int x, int y) { call("sendMouseMove", I2, x, y); }
    void mouseDown(int x, int y, int button) { call("sendMousePress", I3, x, y, button); }
    void mouseUp(int x, int y, int button) { call("sendMouseRelease", I3, x, y, button); }
    void wheel(int x, int y, double amount) { call("sendMouseWheel", new Class<?>[]{int.class, int.class, double.class, int.class}, x, y, amount, 0); }
    void keyDown(int key, int scancode, int mods) { call("sendKeyPress", new Class<?>[]{int.class, long.class, int.class}, key, (long) scancode, mods); }
    void keyUp(int key, int scancode, int mods) { call("sendKeyRelease", new Class<?>[]{int.class, long.class, int.class}, key, (long) scancode, mods); }
    void typed(char c, int mods) { call("sendKeyTyped", new Class<?>[]{char.class, int.class}, c, mods); }

    void close() {
        call("close", NONE);
        closed = true;
    }
}
