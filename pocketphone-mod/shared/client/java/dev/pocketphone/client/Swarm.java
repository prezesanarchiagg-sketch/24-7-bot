package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Talks to the SwarmBots mod (if it's installed) through reflection, so Pocket Phone works fine without it.
 * Only the safe controls are exposed: launching/stopping your bots and giving them orders.
 */
final class Swarm {
    record Bot(String name, int index, boolean inWorld, String pos, String health, String food, String task, long online) {}

    /** Fake bots for testing the app without the mod (-Dpocketphone.debugSwarm=true). */
    static final boolean DEBUG = Boolean.getBoolean("pocketphone.debugSwarm");
    private static boolean debugFollow;
    private static int debugCount = 4;

    private static final String P = "dev.swarmbots.";
    private static final Map<String, Method> methods = new ConcurrentHashMap<>();
    private static boolean tried, ok;

    private Swarm() {}

    static boolean installed() { return DEBUG || FabricLoader.getInstance().isModLoaded("swarmbots"); }

    private static boolean ready() {
        if (DEBUG) return false;
        if (tried) return ok;
        tried = true;
        if (!installed()) return false;
        try {
            Class.forName(P + "controller.ControlServer", false, Swarm.class.getClassLoader());
            ok = true;
        } catch (Throwable t) {
            PocketPhone.LOG.warn("Pocket Phone: couldn't hook into SwarmBots", t);
        }
        return ok;
    }

    private static Object call(String cls, String name, Class<?>[] types, Object... args) {
        if (!ready()) return null;
        String key = cls + "#" + name + "/" + types.length;
        try {
            Method m = methods.get(key);
            if (m == null) {
                m = Class.forName(P + cls, true, Swarm.class.getClassLoader()).getMethod(name, types);
                m.setAccessible(true);
                methods.put(key, m);
            }
            return m.invoke(null, args);
        } catch (Throwable t) {
            PocketPhone.LOG.debug("Pocket Phone: SwarmBots call {} failed", key, t);
            return null;
        }
    }

    private static final Class<?>[] NONE = {};

    private static Object config() { return call("SwarmConfig", "get", NONE); }

    private static Object field(Object o, String name) {
        if (o == null) return null;
        try {
            Field f = o.getClass().getField(name);
            return f.get(o);
        } catch (Throwable t) { return null; }
    }

    private static Object invoke(Object o, String name) {
        try {
            Method m = o.getClass().getMethod(name);
            m.setAccessible(true);
            return m.invoke(o);
        } catch (Throwable t) { return null; }
    }

    // ------------------------------------------------------------------ status

    static List<Bot> bots() {
        List<Bot> out = new ArrayList<>();
        if (DEBUG) {
            String[] tasks = {"following", "mining", "idle", "fighting", "farming", "idle"};
            for (int i = 0; i < debugCount; i++)
                out.add(new Bot("Bot" + (i + 1), i, i != 2, (120 + i * 3) + " 64 " + (-40 + i), (20 - i * 3) + "", (18 - i) + "", tasks[i % tasks.length], 60_000L * (i + 3)));
            return out;
        }
        Object list = call("controller.ControlServer", "connected", NONE);
        if (!(list instanceof List<?> l)) return out;
        for (Object c : l) {
            try {
                out.add(new Bot(str(invoke(c, "name")), num(invoke(c, "index")), Boolean.TRUE.equals(invoke(c, "inWorld")),
                        str(invoke(c, "position")), str(invoke(c, "health")), str(invoke(c, "food")), str(invoke(c, "task")),
                        invoke(c, "onlineMillis") instanceof Long ms ? ms : 0));
            } catch (Throwable ignored) {}
        }
        return out;
    }

    /** Bots running (started but maybe not connected yet). */
    static int running() {
        if (DEBUG) return debugCount;
        Object n = call("controller.BotLauncher", "aliveCount", NONE);
        return n instanceof Integer i ? i : 0;
    }

    static int wanted() {
        if (DEBUG) return debugCount;
        Object v = field(config(), "botCount");
        return v instanceof Integer i ? i : 1;
    }

    static void setWanted(int n) {
        n = Math.max(1, Math.min(30, n));
        if (DEBUG) { debugCount = n; return; }
        Object c = config();
        if (c == null) return;
        try {
            c.getClass().getField("botCount").setInt(c, n);
            c.getClass().getMethod("save").invoke(c);
        } catch (Throwable ignored) {}
    }

    static boolean light() {
        Object v = field(config(), "lightBots");
        return DEBUG || Boolean.TRUE.equals(v);
    }

    static String server() {
        if (DEBUG) return "this world";
        Object c = config();
        Object s = c == null ? null : invoke(c, "effectiveServer");
        return s == null ? "" : s.toString();
    }

    static String formation() {
        Object v = field(config(), "formation");
        return v == null ? (DEBUG ? "line" : "") : v.toString();
    }

    static void nextFormation() {
        Object c = config();
        if (c == null) return;
        try {
            Object f = c.getClass().getMethod("nextFormation").invoke(c);
            if (f instanceof String s) c.getClass().getField("formation").set(c, s);
            c.getClass().getMethod("save").invoke(c);
        } catch (Throwable ignored) {}
    }

    // ------------------------------------------------------------------ actions

    static String launch() {
        if (DEBUG) return "Launching " + debugCount + " bots…";
        Object r = call("controller.BotLauncher", "launch", new Class<?>[]{int.class}, wanted());
        return r == null ? "Couldn't launch bots" : r.toString();
    }

    static String stopAll() {
        if (DEBUG) return "Closing all bots…";
        Object r = call("controller.BotLauncher", "stopEverything", NONE);
        return r == null ? "Closing all bots…" : r.toString();
    }

    static boolean following() {
        if (DEBUG) return debugFollow;
        return Boolean.TRUE.equals(call("controller.ControlServer", "isFollowing", NONE));
    }

    static void setFollowing(boolean on) {
        if (DEBUG) { debugFollow = on; return; }
        call("controller.ControlServer", "setFollowing", new Class<?>[]{boolean.class}, on);
    }

    /** Sends an order to "all" or one bot's name. Returns how many bots got it. */
    static int send(String target, String command) {
        if (DEBUG) return target.equals("all") ? debugCount : 1;
        Object n = call("controller.ControlServer", "send", new Class<?>[]{String.class, String.class}, target, command);
        return n instanceof Integer i ? i : 0;
    }

    static int comeHere(String target) {
        var p = MinecraftClient.getInstance().player;
        if (p == null) return 0;
        setFollowing(false);
        return send(target, String.format(Locale.ROOT, "GOTO %.2f %.2f %.2f", p.getX(), p.getY(), p.getZ()));
    }

    static int lookLikeMe(String target) {
        var p = MinecraftClient.getInstance().player;
        if (p == null) return 0;
        return send(target, String.format(Locale.ROOT, "LOOK %.2f %.2f", p.getYaw(), p.getPitch()));
    }

    // ------------------------------------------------------------------ presets & waypoints

    static List<String> presets() {
        List<String> out = new ArrayList<>();
        if (DEBUG) return List.of("Strip mine", "Guard base", "Wood run");
        if (field(config(), "presets") instanceof List<?> l) for (Object p : l) out.add(String.valueOf(field(p, "name")));
        return out;
    }

    static String runPreset(int i) {
        if (DEBUG) return "Running " + presets().get(i);
        if (!(field(config(), "presets") instanceof List<?> l) || i >= l.size()) return "";
        try {
            Class<?> pc = Class.forName(P + "SwarmConfig$Preset", true, Swarm.class.getClassLoader());
            Object r = call("controller.Presets", "run", new Class<?>[]{pc}, l.get(i));
            return r == null ? "" : r.toString();
        } catch (Throwable t) { return ""; }
    }

    record Waypoint(String name, int x, int y, int z) {}

    static List<Waypoint> waypoints() {
        List<Waypoint> out = new ArrayList<>();
        if (DEBUG) return List.of(new Waypoint("Base", 100, 64, -20), new Waypoint("Mine", 140, 12, 30));
        if (field(config(), "waypoints") instanceof List<?> l)
            for (Object w : l) out.add(new Waypoint(String.valueOf(field(w, "name")), num(field(w, "x")), num(field(w, "y")), num(field(w, "z"))));
        return out;
    }

    static String gotoWaypoint(String target, String name) {
        if (DEBUG) return "Going to " + name;
        setFollowing(false);
        Object r = call("controller.SwarmActions", "gotoWaypoint", new Class<?>[]{String.class, String.class}, target, name);
        return r == null ? "" : r.toString();
    }

    static String saveSpot(String name) {
        if (DEBUG) return "Saved " + name;
        Object r = call("controller.SwarmActions", "addWaypoint", new Class<?>[]{String.class}, name);
        return r == null ? "" : r.toString();
    }

    /** Copies a schematic into SwarmBots' folder and has the bots build it in front of you. */
    static String buildSchematic(java.nio.file.Path file) {
        if (!installed()) return "SwarmBots isn't installed.";
        if (DEBUG) return "Bots are building " + file.getFileName();
        try {
            Object dir = call("controller.SwarmActions", "schematicsDir", NONE);
            if (!(dir instanceof java.nio.file.Path d)) return "Couldn't reach SwarmBots.";
            java.nio.file.Files.createDirectories(d);
            java.nio.file.Path target = d.resolve(file.getFileName().toString());
            if (!target.equals(file)) java.nio.file.Files.copy(file, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Object r = call("controller.SwarmActions", "buildSchematic", new Class<?>[]{String.class}, file.getFileName().toString());
            return r == null ? "Couldn't start the build." : r.toString();
        } catch (Exception e) {
            return "Couldn't copy the schematic: " + e.getMessage();
        }
    }

    /** Opens SwarmBots' own full menu (returns to the phone when closed). */
    static void openFullMenu() {
        MinecraftClient mc = MinecraftClient.getInstance();
        Object s = call("gui.SwarmTabScreen", "openLast", new Class<?>[]{Screen.class}, mc.currentScreen);
        if (s instanceof Screen screen) mc.setScreen(screen);
    }

    private static String str(Object o) { return o == null ? "" : o.toString(); }

    private static int num(Object o) { return o instanceof Number n ? n.intValue() : 0; }
}
