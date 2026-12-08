package dev.pocketphone.server;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.map.MapTiles;
import dev.pocketphone.map.MapTiles.Tile;
import dev.pocketphone.net.MapPayloads;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.WorldSavePath;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The shared map: every player with Pocket Phone uploads the terrain they explore, the server keeps the
 * newest version of each chunk, and everyone downloads the merged map. Stored in world/pocketphone/map/.
 */
public final class MapServer {
    private MapServer() {}

    private static final int MAX_TILES_PER_DIM = 400_000;
    private static final int TILES_PER_DOWN = 700;

    private record Entry(Tile tile, long received) {}

    private static final Map<String, Map<Long, Entry>> dims = new ConcurrentHashMap<>();
    private static final Set<String> dirty = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Long> lastUp = new HashMap<>();
    private static Path dir;
    private static int ticks;

    public static void init() {
        ServerLifecycleEvents.SERVER_STARTED.register(MapServer::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> save(false));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { dims.clear(); dirty.clear(); dir = null; });
        ServerTickEvents.END_SERVER_TICK.register(s -> { if (++ticks % (20 * 300) == 0) save(true); });
        ServerPlayNetworking.registerGlobalReceiver(MapPayloads.Up.ID, (p, ctx) -> onUp(ctx.player(), p));
        ServerPlayNetworking.registerGlobalReceiver(MapPayloads.Since.ID, (p, ctx) -> onSince(ctx.player(), p));
    }

    private static String cleanDim(String dim) {
        String d = dim.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
        return d.isEmpty() ? "overworld" : d;
    }

    private static void onUp(ServerPlayerEntity player, MapPayloads.Up p) {
        long now = System.currentTimeMillis();
        Long last = lastUp.get(player.getUuid());
        if (last != null && now - last < 400) return;
        lastUp.put(player.getUuid(), now);
        List<Tile> tiles;
        try {
            tiles = MapTiles.decode(p.data(), 256);
        } catch (Exception e) {
            return;
        }
        String dim = cleanDim(p.dim());
        Map<Long, Entry> map = dims.computeIfAbsent(dim, k -> new ConcurrentHashMap<>());
        for (Tile t : tiles) {
            t.time = Math.min(t.time, now); // nobody gets to claim the future
            Entry old = map.get(t.key());
            if (old != null && old.tile().time >= t.time) continue;
            if (old == null && map.size() >= MAX_TILES_PER_DIM) continue;
            map.put(t.key(), new Entry(t, now));
            dirty.add(dim);
        }
    }

    private static void onSince(ServerPlayerEntity player, MapPayloads.Since p) {
        String dim = cleanDim(p.dim());
        long now = System.currentTimeMillis();
        Map<Long, Entry> map = dims.getOrDefault(dim, Map.of());
        List<Tile> batch = new ArrayList<>();
        for (Entry e : map.values()) {
            if (e.received() <= p.since()) continue;
            batch.add(e.tile());
            if (batch.size() >= TILES_PER_DOWN) {
                ServerPlayNetworking.send(player, new MapPayloads.Down(p.dim(), 0, MapTiles.encode(batch)));
                batch = new ArrayList<>();
            }
        }
        // The last packet carries the time, so the client only moves "since" forward once it has everything.
        ServerPlayNetworking.send(player, new MapPayloads.Down(p.dim(), now, MapTiles.encode(batch)));
    }

    // ------------------------------------------------------------------ storage

    private static void load(MinecraftServer server) {
        dims.clear();
        dir = server.getSavePath(WorldSavePath.ROOT).resolve("pocketphone").resolve("map");
        if (!Files.isDirectory(dir)) return;
        try (var files = Files.list(dir)) {
            for (Path f : files.toList()) {
                String name = f.getFileName().toString();
                if (!name.endsWith(".ppm")) continue;
                String dim = name.substring(0, name.length() - 4);
                Map<Long, Entry> map = new ConcurrentHashMap<>();
                for (Tile t : MapTiles.decode(Files.readAllBytes(f), MAX_TILES_PER_DIM)) map.put(t.key(), new Entry(t, t.time));
                dims.put(dim, map);
            }
        } catch (Exception e) {
            PocketPhone.LOG.warn("Couldn't read the Pocket Phone map", e);
        }
    }

    private static void save(boolean background) {
        if (dir == null || dirty.isEmpty()) return;
        Map<String, List<Tile>> copy = new HashMap<>();
        for (String dim : new ArrayList<>(dirty)) {
            List<Tile> list = new ArrayList<>();
            for (Entry e : dims.getOrDefault(dim, Map.of()).values()) list.add(e.tile());
            copy.put(dim, list);
        }
        dirty.clear();
        Path target = dir;
        Runnable write = () -> {
            try {
                Files.createDirectories(target);
                for (var e : copy.entrySet()) {
                    Path tmp = target.resolve(e.getKey() + ".ppm.tmp");
                    Files.write(tmp, MapTiles.encode(e.getValue()));
                    Files.move(tmp, target.resolve(e.getKey() + ".ppm"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (Exception ex) {
                PocketPhone.LOG.warn("Couldn't save the Pocket Phone map", ex);
            }
        };
        if (background) new Thread(write, "PocketPhone map save").start();
        else write.run();
    }
}
