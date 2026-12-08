package dev.pocketphone.client;

import com.google.gson.Gson;
import net.minecraft.client.MinecraftClient;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Extra layers on the 3D map: friends shown live, your own drawings and claimed areas.
 * Claims can be shared with friends/clan: {@code [Phone*claim] name|x1|z1|x2|z2|dim|color}.
 */
public final class MapExtras {
    public static final class Stroke { public String dim = ""; public int color; public List<int[]> pts = new ArrayList<>(); }
    public static final class Claim { public String name = "", dim = "", owner = ""; public int x1, z1, x2, z2, color; }
    public record Live(UUID id, String name, double x, double y, double z, String dim, long time) {}

    private static final class Data { List<Stroke> strokes = new ArrayList<>(); List<Claim> claims = new ArrayList<>(); }

    private static Data data;
    private static String loadedFor;
    public static final Map<UUID, Live> live = new HashMap<>();
    private static long lastAsk;
    private static boolean mapOpen;
    private static String inClaim;

    public static final int[] COLORS = {0xFFFF3B30, 0xFFFFD60A, 0xFF34C759, 0xFF0A84FF, 0xFFAF52DE, 0xFFFFFFFF};

    private static Path file() {
        return ClientPhone.baseDir().resolve("mapdraw").resolve((ClientPhone.serverKey == null ? "unknown" : ClientPhone.serverKey) + ".json");
    }

    static Data data() {
        String key = ClientPhone.serverKey;
        if (data == null || key != null && !key.equals(loadedFor)) {
            loadedFor = key;
            data = new Data();
            try {
                if (Files.exists(file())) {
                    Data d = new Gson().fromJson(Files.readString(file(), StandardCharsets.UTF_8), Data.class);
                    if (d != null) { if (d.strokes != null) data.strokes = d.strokes; if (d.claims != null) data.claims = d.claims; }
                }
            } catch (Exception e) {
                dev.pocketphone.PocketPhone.LOG.warn("Pocket Phone: couldn't read map drawings", e);
            }
        }
        return data;
    }

    public static List<Stroke> strokes() { return data().strokes; }
    public static List<Claim> claims() { return data().claims; }

    public static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new Gson().toJson(data()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            dev.pocketphone.PocketPhone.LOG.warn("Pocket Phone: couldn't save map drawings", e);
        }
    }

    public static void reset() { data = null; loadedFor = null; live.clear(); inClaim = null; }

    public static void clearDrawings(String dim) { strokes().removeIf(s -> s.dim.equals(dim)); save(); }

    public static Claim claim(String name, int x1, int z1, int x2, int z2, String dim, int color) {
        Claim c = new Claim();
        c.name = name.replace('|', '/').strip();
        if (c.name.isEmpty()) c.name = "My area";
        c.x1 = Math.min(x1, x2); c.x2 = Math.max(x1, x2);
        c.z1 = Math.min(z1, z2); c.z2 = Math.max(z1, z2);
        c.dim = dim;
        c.color = color;
        MinecraftClient mc = MinecraftClient.getInstance();
        c.owner = mc.player == null ? "" : mc.player.getName().getString();
        claims().add(c);
        save();
        return c;
    }

    static String encode(Claim c) {
        return c.name + "|" + c.x1 + "|" + c.z1 + "|" + c.x2 + "|" + c.z2 + "|" + c.dim + "|" + Integer.toHexString(c.color);
    }

    /** Sends a claim to every online friend so it shows on their map too. */
    public static int share(Claim c) {
        int n = 0;
        for (ClientPhone.Friend f : ClientPhone.friends) if (f.online) { ClientPhone.whisperTo(f.name, "[Phone*claim] " + encode(c)); n++; }
        return n;
    }

    public static void onClaim(UUID from, String name, String text) {
        if (ClientPhone.friend(from) == null) return;
        String[] p = text.split("\\|");
        if (p.length < 7) return;
        try {
            Claim c = new Claim();
            c.name = p[0]; c.x1 = Integer.parseInt(p[1]); c.z1 = Integer.parseInt(p[2]); c.x2 = Integer.parseInt(p[3]); c.z2 = Integer.parseInt(p[4]);
            c.dim = p[5]; c.color = (int) Long.parseLong(p[6], 16); c.owner = name;
            claims().removeIf(o -> o.owner.equals(name) && o.name.equals(c.name));
            claims().add(c);
            save();
            ClientPhone.toast("location", name + " claimed an area", c.name + " · on your map");
        } catch (NumberFormatException ignored) {}
    }

    /** A location answer from a friend we didn't ask to track: show them on the map only. */
    public static void onLocation(UUID from, String name, String[] p) {
        try {
            live.put(from, new Live(from, name, Integer.parseInt(p[0]) + 0.5, Integer.parseInt(p[1]), Integer.parseInt(p[2]) + 0.5, p.length > 3 ? p[3] : "", System.currentTimeMillis()));
        } catch (NumberFormatException ignored) {}
    }

    /** The map is on screen: ask online friends where they are every few seconds. */
    public static void mapShown() { mapOpen = true; }

    public static void tick(MinecraftClient mc) {
        if (mapOpen && System.currentTimeMillis() - lastAsk > 5000 && ClientPhone.synced) {
            lastAsk = System.currentTimeMillis();
            for (ClientPhone.Friend f : ClientPhone.friends) if (f.online && !ClientPhone.waypoints.containsKey(f.uuid)) ClientPhone.whisperTo(f.name, "[Phone*loc?] ");
        }
        mapOpen = false;
        live.values().removeIf(l -> System.currentTimeMillis() - l.time() > 30_000);
        // entering / leaving claimed areas
        if (mc.player != null && mc.world != null && mc.world.getTime() % 20 == 0) {
            String dim = ClientPhone.dimension();
            int x = (int) Math.floor(mc.player.getX()), z = (int) Math.floor(mc.player.getZ());
            String now = null;
            for (Claim c : claims()) if (c.dim.equals(dim) && x >= c.x1 && x <= c.x2 && z >= c.z1 && z <= c.z2) { now = c.owner + "|" + c.name; break; }
            if (now != null && !now.equals(inClaim)) {
                String[] p = now.split("\\|", 2);
                ClientPhone.toast("location", "Entering " + p[1], "Claimed by " + p[0]);
            }
            inClaim = now;
        }
    }

    private MapExtras() {}
}
