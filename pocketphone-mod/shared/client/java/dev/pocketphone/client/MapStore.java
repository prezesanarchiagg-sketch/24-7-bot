package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.map.MapTiles;
import dev.pocketphone.map.MapTiles.Tile;
import dev.pocketphone.net.MapPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.EmptyChunk;
import net.minecraft.world.chunk.WorldChunk;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Remembers the terrain you've walked through, per server and dimension (config/pocketphone/maps/).
 * Places you visit again are re-recorded, so the map stays up to date. With the mod on the server,
 * everyone's map is merged there and shared; without it, maps can be exported and pasted in as files.
 */
public final class MapStore {
    private MapStore() {}

    private static final Map<String, Map<Long, Tile>> dims = new HashMap<>();
    private static final Set<String> dirty = new HashSet<>();
    private static final Map<String, ArrayDeque<Long>> uploadQueue = new HashMap<>();
    private static final Map<String, Long> lastSync = new HashMap<>();
    private static final Map<Long, Long> lastScan = new HashMap<>();
    private static String loadedServer;
    private static long lastSave, lastSyncAsk, lastUpload;
    /** Goes up whenever the map changes, so the 3D view knows to redraw. */
    public static int version;

    public static boolean serverShares() {
        return MinecraftClient.getInstance().getNetworkHandler() != null && ClientPlayNetworking.canSend(MapPayloads.Up.ID);
    }

    public static Map<Long, Tile> tiles(String dim) {
        ensureServer();
        return dims.computeIfAbsent(dim, MapStore::load);
    }

    public static Tile tile(String dim, int cx, int cz) {
        return tiles(dim).get(MapTiles.key(cx, cz));
    }

    public static int count(String dim) {
        return tiles(dim).size();
    }

    public static void onJoin() {
        ensureServer();
        lastSyncAsk = 0;
    }

    public static void reset() {
        saveAll();
        dims.clear();
        dirty.clear();
        uploadQueue.clear();
        lastSync.clear();
        lastScan.clear();
        loadedServer = null;
        version++;
    }

    private static void ensureServer() {
        String key = ClientPhone.serverKey == null ? "unknown" : ClientPhone.serverKey;
        if (!key.equals(loadedServer)) {
            saveAll();
            dims.clear();
            dirty.clear();
            uploadQueue.clear();
            lastSync.clear();
            lastScan.clear();
            loadedServer = key;
            version++;
        }
    }

    // ------------------------------------------------------------------ recording

    public static void tick(MinecraftClient mc) {
        if (mc.world == null || mc.player == null || ClientPhone.serverKey == null) return;
        long now = System.currentTimeMillis();
        String dim = ClientPhone.dimension();
        if (Settings.get().recordMap && mc.world.getTime() % 10 == 0) scanAround(mc.world, mc, dim, now);

        if (serverShares()) {
            if (Settings.get().shareMap && now - lastUpload > 1500) { lastUpload = now; upload(dim); }
            long every = mc.currentScreen instanceof PhoneScreen ? 20_000 : 120_000;
            if (now - lastSyncAsk > every) {
                lastSyncAsk = now;
                ClientPlayNetworking.send(new MapPayloads.Since(dim, lastSync.getOrDefault(dim, 0L)));
            }
        }
        if (now - lastSave > 60_000) { lastSave = now; saveAll(); }
    }

    private static void scanAround(ClientWorld world, MinecraftClient mc, String dim, long now) {
        int pcx = mc.player.getBlockX() >> 4, pcz = mc.player.getBlockZ() >> 4;
        int r = Math.min(8, mc.options.getClampedViewDistance());
        int budget = 6;
        for (int ring = 0; ring <= r && budget > 0; ring++) {
            for (int dx = -ring; dx <= ring && budget > 0; dx++) {
                for (int dz = -ring; dz <= ring && budget > 0; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int cx = pcx + dx, cz = pcz + dz;
                    long key = MapTiles.key(cx, cz) ^ ((long) dim.hashCode() << 20);
                    Long last = lastScan.get(key);
                    if (last != null && now - last < 15_000) continue;
                    lastScan.put(key, now);
                    if (scanChunk(world, mc, dim, cx, cz, now)) budget--;
                    else budget -= 0; // empty or unloaded chunks are cheap
                }
            }
        }
        if (lastScan.size() > 20_000) lastScan.clear();
    }

    private static boolean scanChunk(ClientWorld world, MinecraftClient mc, String dim, int cx, int cz, long now) {
        Chunk c = world.getChunk(cx, cz, ChunkStatus.FULL, false);
        if (!(c instanceof WorldChunk chunk) || c instanceof EmptyChunk) return false;
        boolean ceiling = world.getDimension().hasCeiling();
        int bottom = world.getBottomY();
        int startCeiling = Math.min((int) mc.player.getY() + 24, bottom + world.getHeight() - 2);
        Tile t = new Tile(cx, cz);
        BlockPos.Mutable pos = new BlockPos.Mutable();
        boolean any = false;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int x = (cx << 4) + lx, z = (cz << 4) + lz;
                int y;
                BlockState state;
                if (ceiling) {
                    y = startCeiling;
                    pos.set(x, y, z);
                    state = chunk.getBlockState(pos);
                    int steps = 0;
                    while (!state.isAir() && steps++ < 48 && y > bottom) { pos.setY(--y); state = chunk.getBlockState(pos); }
                    while (state.isAir() && steps++ < 160 && y > bottom) { pos.setY(--y); state = chunk.getBlockState(pos); }
                } else {
                    y = chunk.sampleHeightmap(Heightmap.Type.WORLD_SURFACE, lx, lz);
                    pos.set(x, y, z);
                    state = chunk.getBlockState(pos);
                    if (state.isAir() && y > bottom) { pos.setY(--y); state = chunk.getBlockState(pos); }
                }
                int i = lz * 16 + lx;
                if (state.isAir()) { t.color[i] = 0; t.height[i] = (short) bottom; continue; }
                any = true;
                t.color[i] = (byte) state.getMapColor(world, pos).id;
                t.height[i] = (short) y;
            }
        }
        if (!any) return false;
        Map<Long, Tile> map = tiles(dim);
        Tile old = map.get(t.key());
        if (old != null && old.sameAs(t)) return true;
        t.time = now;
        map.put(t.key(), t);
        dirty.add(dim);
        uploadQueue.computeIfAbsent(dim, k -> new ArrayDeque<>()).add(t.key());
        version++;
        return true;
    }

    // ------------------------------------------------------------------ server sync

    private static void upload(String dim) {
        ArrayDeque<Long> q = uploadQueue.get(dim);
        if (q == null || q.isEmpty()) return;
        Map<Long, Tile> map = tiles(dim);
        List<Tile> batch = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        while (!q.isEmpty() && batch.size() < 24) {
            Long k = q.poll();
            Tile t = map.get(k);
            if (t != null && seen.add(k)) batch.add(t);
        }
        if (batch.isEmpty()) return;
        byte[] data = MapTiles.encode(batch);
        while (data.length > MapPayloads.UP_MAX && batch.size() > 1) {
            List<Tile> rest = batch.subList(batch.size() / 2, batch.size());
            for (Tile t : rest) q.addFirst(t.key());
            batch = new ArrayList<>(batch.subList(0, batch.size() / 2));
            data = MapTiles.encode(batch);
        }
        if (data.length <= MapPayloads.UP_MAX) ClientPlayNetworking.send(new MapPayloads.Up(dim, data));
    }

    public static void onDown(MapPayloads.Down p) {
        try {
            int added = merge(p.dim(), MapTiles.decode(p.data(), 5000));
            if (p.serverNow() > 0) lastSync.put(p.dim(), p.serverNow());
            if (added > 0) version++;
        } catch (IOException e) {
            PocketPhone.LOG.warn("Bad map data from server", e);
        }
    }

    /** Adds tiles that are new or newer than ours. Returns how many changed. */
    private static int merge(String dim, Collection<Tile> tiles) {
        Map<Long, Tile> map = tiles(dim);
        int n = 0;
        for (Tile t : tiles) {
            Tile old = map.get(t.key());
            if (old != null && old.time >= t.time) continue;
            map.put(t.key(), t);
            n++;
        }
        if (n > 0) dirty.add(dim);
        return n;
    }

    // ------------------------------------------------------------------ files

    private static Path dir() {
        return ClientPhone.baseDir().resolve("maps").resolve(loadedServer == null ? "unknown" : loadedServer);
    }

    private static Map<Long, Tile> load(String dim) {
        flush(); // a save from a moment ago may still be writing this file
        Map<Long, Tile> map = new java.util.concurrent.ConcurrentHashMap<>();
        Path f = dir().resolve(dim + ".ppm");
        if (Files.exists(f)) {
            try {
                for (Tile t : MapTiles.decode(Files.readAllBytes(f), 1_000_000)) map.put(t.key(), t);
            } catch (Exception e) {
                PocketPhone.LOG.warn("Couldn't read saved map " + f, e);
            }
        }
        return map;
    }

    private static final java.util.concurrent.ExecutorService SAVER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Pocket Phone map saver");
        t.setDaemon(true);
        return t;
    });

    /** Saves changed maps. Packing and writing happen on a background thread so the game doesn't stutter. */
    public static void saveAll() {
        if (loadedServer == null || dirty.isEmpty()) return;
        Path dir = dir();
        Map<String, List<Tile>> snap = new HashMap<>();
        for (String dim : dirty) snap.put(dim, new ArrayList<>(dims.getOrDefault(dim, Map.of()).values()));
        dirty.clear();
        SAVER.execute(() -> {
            try {
                Files.createDirectories(dir);
                for (Map.Entry<String, List<Tile>> e : snap.entrySet()) {
                    Path tmp = dir.resolve(e.getKey() + ".ppm.tmp");
                    Files.write(tmp, MapTiles.encode(e.getValue()));
                    Files.move(tmp, dir.resolve(e.getKey() + ".ppm"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ex) {
                PocketPhone.LOG.warn("Couldn't save the map", ex);
            }
        });
    }

    /** Waits for any save in progress (when leaving a server). */
    public static void flush() {
        try { SAVER.submit(() -> {}).get(10, java.util.concurrent.TimeUnit.SECONDS); } catch (Exception ignored) {}
    }

    public static Path exportDir() {
        return MinecraftClient.getInstance().runDirectory.toPath().resolve("pocketphone-maps");
    }

    /** Writes every dimension you've mapped on this server into one .ppmap file to send to friends. */
    public static Path export() throws IOException {
        ensureServer();
        for (String dim : List.of("overworld", "the_nether", "the_end")) tiles(dim);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF("PPMAP1");
            out.writeUTF(loadedServer);
            List<String> names = new ArrayList<>();
            for (var e : dims.entrySet()) if (!e.getValue().isEmpty()) names.add(e.getKey());
            out.writeInt(names.size());
            for (String dim : names) {
                byte[] data = MapTiles.encode(dims.get(dim).values());
                out.writeUTF(dim);
                out.writeInt(data.length);
                out.write(data);
            }
        }
        Files.createDirectories(exportDir());
        Path f = exportDir().resolve(loadedServer + "_" + new SimpleDateFormat("yyyy-MM-dd_HH.mm").format(new Date()) + ".ppmap");
        Files.write(f, bytes.toByteArray());
        return f;
    }

    /** Pastes a friend's map in: anything newer than what you have is added. Returns tiles added. */
    public static int importFile(Path f) throws IOException {
        ensureServer();
        if (Files.size(f) > 200_000_000) throw new IOException("file is too big");
        int added = 0;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(f)))) {
            if (!"PPMAP1".equals(in.readUTF())) throw new IOException("not a Pocket Phone map file");
            in.readUTF(); // which server it came from; maps are pasted into the one you're on
            int n = in.readInt();
            if (n < 0 || n > 64) throw new IOException("bad map file");
            for (int i = 0; i < n; i++) {
                String dim = in.readUTF().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
                int len = in.readInt();
                if (len < 0 || len > 150_000_000) throw new IOException("bad map file");
                byte[] data = in.readNBytes(len);
                List<Tile> tiles = MapTiles.decode(data, 1_000_000);
                int a = merge(dim, tiles);
                added += a;
                // Share what you pasted with the server map too
                if (a > 0) for (Tile t : tiles) uploadQueue.computeIfAbsent(dim, k -> new ArrayDeque<>()).add(t.key());
            }
        }
        version++;
        saveAll();
        return added;
    }
}
