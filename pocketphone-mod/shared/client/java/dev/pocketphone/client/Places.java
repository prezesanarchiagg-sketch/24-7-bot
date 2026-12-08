package dev.pocketphone.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.entity.player.PlayerEntity;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Saved places for this server: homes and bases, spots friends shared, portal spots from the Nether calculator,
 * and where you died. Places marked "show" get a marker on your screen with the distance.
 */
public final class Places {
    private Places() {}

    public static final class Place {
        public String name = "";
        public int x, y, z;
        public String dim = "overworld";
        public int color = 0xFF34C759;
        public boolean show = true;
        public String kind = "home";   // home, shared, portal, death, clan
        public String from = "";       // who shared it
        public long time;
    }

    public static final List<Place> places = new ArrayList<>();
    /** Places friends shared since you last opened the Homes app. */
    public static int unseenShared;
    private static String loadedFor;
    private static boolean wasDead;

    public static final int[] COLORS = {0xFF34C759, 0xFF0A84FF, 0xFFFF9500, 0xFFFF2D55, 0xFFAF52DE, 0xFFFFD60A, 0xFF64D2FF, 0xFFFFFFFF};

    private static Path file() {
        return ClientPhone.baseDir().resolve("places").resolve((ClientPhone.serverKey == null ? "unknown" : ClientPhone.serverKey) + ".json");
    }

    public static void ensure() {
        String key = ClientPhone.serverKey;
        if (key == null || key.equals(loadedFor)) return;
        loadedFor = key;
        places.clear();
        try {
            Path f = file();
            if (Files.exists(f)) {
                List<Place> l = new Gson().fromJson(Files.readString(f, StandardCharsets.UTF_8), new TypeToken<List<Place>>() {}.getType());
                if (l != null) places.addAll(l);
            }
        } catch (Exception e) {
            dev.pocketphone.PocketPhone.LOG.warn("Pocket Phone: couldn't read places", e);
        }
    }

    public static void save() {
        if (loadedFor == null) return;
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, new Gson().toJson(places), StandardCharsets.UTF_8);
        } catch (Exception e) {
            dev.pocketphone.PocketPhone.LOG.warn("Pocket Phone: couldn't save places", e);
        }
    }

    public static void reset() {
        loadedFor = null;
        places.clear();
        wasDead = false;
    }

    public static Place add(String name, int x, int y, int z, String dim, String kind, String from) {
        ensure();
        Place p = new Place();
        p.name = name.isBlank() ? "Place" : name;
        p.x = x; p.y = y; p.z = z;
        p.dim = dim;
        p.kind = kind;
        p.from = from == null ? "" : from;
        p.time = System.currentTimeMillis();
        p.color = switch (kind) {
            case "death" -> 0xFFFF3B30;
            case "portal" -> 0xFFAF52DE;
            case "shared" -> 0xFF0A84FF;
            case "clan" -> 0xFFFFD60A;
            default -> 0xFF34C759;
        };
        places.add(0, p);
        save();
        return p;
    }

    public static Place addHere(String name, String kind) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return null;
        return add(name, (int) Math.floor(mc.player.getX()), (int) Math.floor(mc.player.getY()), (int) Math.floor(mc.player.getZ()), ClientPhone.dimension(), kind, "");
    }

    public static String encode(Place p) {
        return clean(p.name) + "|" + p.x + "|" + p.y + "|" + p.z + "|" + p.dim;
    }

    private static String clean(String s) {
        s = s.replace('|', '/').replace('§', ' ').strip();
        return s.length() > 40 ? s.substring(0, 40) : s;
    }

    /** "[Phone*home] name|x|y|z|dim" from a friend. */
    public static void onShared(String fromName, String text, String kind) {
        String[] p = text.split("\\|");
        if (p.length < 5) return;
        try {
            Place pl = add(clean(p[0]), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim()), Integer.parseInt(p[3].trim()), p[4].trim(), kind, fromName);
            unseenShared++;
            ClientPhone.toast("location", fromName + " shared a place", pl.name + " · " + pl.x + " " + pl.y + " " + pl.z);
        } catch (NumberFormatException ignored) {}
    }

    public static void share(Place p, String friendName) {
        ClientPhone.whisperTo(friendName, "[Phone*home] " + encode(p));
    }

    /** Notices when you die: saves the spot, shows a marker and (if allowed) tells friends. */
    public static void tick(MinecraftClient mc) {
        if (mc.player == null) return;
        boolean dead = mc.player.isDead() || mc.currentScreen instanceof DeathScreen;
        if (dead && !wasDead) {
            ensure();
            int x = (int) Math.floor(mc.player.getX()), y = (int) Math.floor(mc.player.getY()), z = (int) Math.floor(mc.player.getZ());
            String when = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
            Place d = add("Died at " + when, x, y, z, ClientPhone.dimension(), "death", "");
            int deaths = 0;
            for (java.util.Iterator<Place> it = places.iterator(); it.hasNext(); ) {
                Place p = it.next();
                if (p == d || !p.kind.equals("death")) continue;
                p.show = false;
                if (++deaths >= 9) it.remove(); // keep the last 10 deaths
            }
            save();
            ClientPhone.toast("alert", "☠ You died", x + " " + y + " " + z + " · follow the red marker to get your items");
            if (Settings.get().tellFriendsDeath && ClientPhone.synced) {
                for (ClientPhone.Friend f : ClientPhone.friends)
                    if (f.online) ClientPhone.whisperTo(f.name, "[Phone*died] " + x + " " + y + " " + z + " " + ClientPhone.dimension());
            }
        }
        wasDead = dead;
        // reached your items: hide the death marker
        if (!dead && mc.world != null && mc.world.getTime() % 20 == 0) {
            for (Place p : places) {
                if (p.kind.equals("death") && p.show && p.dim.equals(ClientPhone.dimension())
                        && mc.player.squaredDistanceTo(p.x + 0.5, p.y, p.z + 0.5) < 9) {
                    p.show = false;
                    save();
                    ClientPhone.toast("location", "Death spot reached", "Marker hidden. Grab your stuff!");
                }
            }
        }
    }

    public static void onFriendDied(String name, String text) {
        String[] p = text.trim().split("\\s+");
        if (p.length < 3) return;
        String dim = p.length > 3 ? " (" + p[3].replace("the_", "").replace('_', ' ') + ")" : "";
        ClientPhone.toast("alert", "☠ " + name + " died", p[0] + " " + p[1] + " " + p[2] + dim);
    }

    // ------------------------------------------------------------------ on-screen markers

    public static void drawMarkers(DrawContext ctx, TextRenderer tr, MinecraftClient mc, int w, int h) {
        if (mc.player == null || mc.options.hudHidden || !Settings.get().showPlaces) return;
        ensure();
        PlayerEntity p = mc.player;
        String dim = ClientPhone.dimension();
        double vfov = Math.toRadians(mc.options.getFov().getValue());
        double hfov = 2 * Math.atan(Math.tan(vfov / 2) * w / (double) h);
        for (Place pl : places) {
            if (!pl.show || !pl.dim.equals(dim)) continue;
            double dx = pl.x + 0.5 - p.getX(), dy = pl.y + 1.0 - p.getEyeY(), dz = pl.z + 0.5 - p.getZ();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            double dist = Math.sqrt(horiz * horiz + dy * dy);
            double rel = wrap(Math.toDegrees(Math.atan2(-dx, dz)) - p.getYaw());
            double relP = -Math.toDegrees(Math.atan2(dy, horiz)) - p.getPitch();
            int sx, sy;
            boolean on = Math.abs(rel) < 89 && Math.abs(relP) < 89;
            if (on) {
                sx = (int) (w / 2 + Math.tan(Math.toRadians(rel)) / Math.tan(hfov / 2) * w / 2);
                sy = (int) (h / 2 + Math.tan(Math.toRadians(relP)) / Math.tan(vfov / 2) * h / 2);
                on = sx > 10 && sx < w - 10 && sy > 10 && sy < h - 10;
            } else {
                sx = rel < 0 ? 0 : w;
                sy = h / 2;
            }
            sx = Math.max(14, Math.min(w - 14, sx));
            sy = Math.max(20, Math.min(h - 40, sy));
            int col = pl.color;
            ctx.fill(sx - 4, sy - 4, sx + 5, sy + 5, 0xFF000000);
            ctx.fill(sx - 3, sy - 3, sx + 4, sy + 4, col);
            String glyph = switch (pl.kind) { case "death" -> "☠"; case "portal" -> "◈"; case "shared" -> "⌂"; case "clan" -> "⚑"; default -> "⌂"; };
            String label = glyph + " " + pl.name + " · " + (dist >= 1000 ? String.format(Locale.ROOT, "%.1fkm", dist / 1000) : (int) dist + "m");
            if (!on) label = (rel < 0 ? "◀ " : "") + label + (rel >= 0 ? " ▶" : "");
            int lw = tr.getWidth(label);
            int lx = Math.max(2, Math.min(w - lw - 2, sx - lw / 2));
            ctx.fill(lx - 2, sy + 7, lx + lw + 2, sy + 18, 0x90000000);
            ctx.drawText(tr, label, lx, sy + 9, col, false);
        }
    }

    private static double wrap(double deg) {
        deg %= 360;
        if (deg >= 180) deg -= 360;
        if (deg < -180) deg += 360;
        return deg;
    }
}
