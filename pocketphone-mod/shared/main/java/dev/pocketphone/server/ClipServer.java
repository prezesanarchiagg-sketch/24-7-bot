package dev.pocketphone.server;

import com.google.gson.*;
import dev.pocketphone.PocketPhone;
import dev.pocketphone.compat.ServerCompat;
import dev.pocketphone.net.ClipPayloads;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.WorldSavePath;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Tikitakis on the server: stores uploaded clips in world/pocketphone/clips/ and sends them to
 * players who want to watch. Everything else in the phone works without this.
 */
public final class ClipServer {
    private ClipServer() {}

    public static final int MAX_CLIPS = 60;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static final class Clip {
        long id;
        UUID author;
        String name, handle, title, text;
        long time;
        int views;
        final Set<UUID> likes = new HashSet<>();
    }

    private static final class Pending {
        final byte[][] parts;
        int received, size;
        Pending(int total) { parts = new byte[total][]; }
    }

    private static final List<Clip> clips = new ArrayList<>();
    private static final Map<UUID, Map<Integer, Pending>> uploads = new HashMap<>();
    private static final Map<UUID, Long> lastUpload = new HashMap<>();
    private static Path dir;
    private static long nextId = 1;

    public static void init() {
        ServerLifecycleEvents.SERVER_STARTED.register(ClipServer::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { clips.clear(); uploads.clear(); dir = null; });
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> uploads.remove(h.getPlayer().getUuid()));
        ServerPlayNetworking.registerGlobalReceiver(ClipPayloads.Upload.ID, (p, ctx) -> onUpload(ctx.player(), p));
        ServerPlayNetworking.registerGlobalReceiver(ClipPayloads.Action.ID, (p, ctx) -> {
            try { onAction(ctx.player(), p); } catch (Exception e) { PocketPhone.LOG.warn("Bad clip action", e); }
        });
    }

    private static void onAction(ServerPlayerEntity p, ClipPayloads.Action a) {
        MinecraftServer server = ServerCompat.server(p);
        if (server == null || dir == null) return;
        Clip c = find(a.id());
        switch (a.type()) {
            case "list" -> sendFeed(p);
            case "get" -> {
                if (c == null) return;
                try {
                    byte[] data = Files.readAllBytes(dir.resolve(c.id + ".ppc"));
                    int total = Math.max(1, (data.length + ClipPayloads.DOWN_CHUNK - 1) / ClipPayloads.DOWN_CHUNK);
                    for (int i = 0; i < total; i++) {
                        byte[] part = Arrays.copyOfRange(data, i * ClipPayloads.DOWN_CHUNK, Math.min(data.length, (i + 1) * ClipPayloads.DOWN_CHUNK));
                        ServerPlayNetworking.send(p, new ClipPayloads.Data(c.id, i, total, part));
                    }
                } catch (IOException e) {
                    PocketPhone.LOG.warn("Couldn't read clip {}", c.id, e);
                }
            }
            case "view" -> { if (c != null) { c.views++; save(); } }
            case "like" -> {
                if (c == null) return;
                if (!c.likes.remove(p.getUuid())) c.likes.add(p.getUuid());
                save();
                sendFeed(p);
            }
            case "delete" -> {
                if (c == null || !(c.author.equals(p.getUuid()) || ServerCompat.isOp(p))) return;
                clips.remove(c);
                try { Files.deleteIfExists(dir.resolve(c.id + ".ppc")); } catch (IOException ignored) {}
                save();
                for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList()) sendFeed(o);
            }
            default -> {}
        }
    }

    private static void onUpload(ServerPlayerEntity p, ClipPayloads.Upload u) {
        MinecraftServer server = ServerCompat.server(p);
        if (server == null || dir == null) return;
        int maxChunks = ClipPayloads.MAX_CLIP_BYTES / ClipPayloads.UP_CHUNK + 1;
        if (u.total() < 1 || u.total() > maxChunks || u.index() < 0 || u.index() >= u.total()) return;
        Map<Integer, Pending> mine = uploads.computeIfAbsent(p.getUuid(), k -> new HashMap<>());
        if (!mine.containsKey(u.uploadId()) && mine.size() >= 2) mine.clear();
        Pending pend = mine.computeIfAbsent(u.uploadId(), k -> new Pending(u.total()));
        if (pend.parts.length != u.total() || pend.parts[u.index()] != null) return;
        pend.parts[u.index()] = u.data();
        pend.size += u.data().length;
        if (++pend.received < u.total()) return;
        mine.remove(u.uploadId());

        long now = System.currentTimeMillis();
        Long last = lastUpload.get(p.getUuid());
        if (last != null && now - last < 20_000) { notice(p, "error", "Wait a little before posting another clip."); return; }
        byte[] data = new byte[pend.size];
        int off = 0;
        for (byte[] part : pend.parts) { System.arraycopy(part, 0, data, off, part.length); off += part.length; }
        if (data.length < 4 || data[0] != 'P' || data[1] != 'P' || data[2] != 'C' || data[3] != '1') return;

        JsonObject meta;
        try { meta = JsonParser.parseString(u.meta()).getAsJsonObject(); } catch (Exception e) { meta = new JsonObject(); }
        Clip c = new Clip();
        c.id = nextId++;
        c.author = p.getUuid();
        c.name = p.getName().getString();
        c.handle = trim(str(meta, "handle", c.name), 24);
        c.title = trim(str(meta, "title", ""), 80);
        c.text = trim(str(meta, "text", ""), 120);
        c.time = now;
        try {
            Files.createDirectories(dir);
            Files.write(dir.resolve(c.id + ".ppc"), data);
        } catch (IOException e) {
            notice(p, "error", "The server couldn't save your clip.");
            return;
        }
        clips.add(c);
        while (clips.size() > MAX_CLIPS) {
            Clip old = clips.remove(0);
            try { Files.deleteIfExists(dir.resolve(old.id + ".ppc")); } catch (IOException ignored) {}
        }
        lastUpload.put(p.getUuid(), now);
        save();
        notice(p, "info", "Your clip is live on Tikitakis!");
        for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList()) {
            sendFeed(o);
            if (o != p) notice(o, "tiki", "@" + c.handle + " posted: " + (c.title.isEmpty() ? "a new clip" : c.title));
        }
    }

    private static void sendFeed(ServerPlayerEntity p) {
        JsonArray a = new JsonArray();
        for (int i = clips.size() - 1; i >= 0; i--) {
            Clip c = clips.get(i);
            JsonObject o = new JsonObject();
            o.addProperty("id", c.id);
            o.addProperty("author", c.author.toString());
            o.addProperty("name", c.name);
            o.addProperty("handle", c.handle);
            o.addProperty("title", c.title);
            o.addProperty("text", c.text);
            o.addProperty("time", c.time);
            o.addProperty("views", c.views);
            o.addProperty("likes", c.likes.size());
            o.addProperty("liked", c.likes.contains(p.getUuid()));
            a.add(o);
        }
        ServerPlayNetworking.send(p, new ClipPayloads.Feed(a.toString()));
    }

    private static void notice(ServerPlayerEntity p, String kind, String text) {
        ServerPlayNetworking.send(p, new ClipPayloads.Notice(kind, text));
    }

    private static Clip find(long id) {
        for (Clip c : clips) if (c.id == id) return c;
        return null;
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : def;
    }

    private static String trim(String s, int max) {
        s = s.strip().replace('§', ' ');
        return s.length() > max ? s.substring(0, max) : s;
    }

    // ------------------------------------------------------------------ storage

    private static void load(MinecraftServer server) {
        clips.clear();
        dir = server.getSavePath(WorldSavePath.ROOT).resolve("pocketphone").resolve("clips");
        Path meta = dir.resolve("clips.json");
        if (!Files.exists(meta)) return;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(meta, StandardCharsets.UTF_8)).getAsJsonObject();
            nextId = root.get("nextId").getAsLong();
            for (JsonElement e : root.getAsJsonArray("clips")) {
                JsonObject o = e.getAsJsonObject();
                Clip c = new Clip();
                c.id = o.get("id").getAsLong();
                c.author = UUID.fromString(o.get("author").getAsString());
                c.name = str(o, "name", "?");
                c.handle = str(o, "handle", c.name);
                c.title = str(o, "title", "");
                c.text = str(o, "text", "");
                c.time = o.get("time").getAsLong();
                c.views = o.get("views").getAsInt();
                for (JsonElement l : o.getAsJsonArray("likes")) c.likes.add(UUID.fromString(l.getAsString()));
                if (Files.exists(dir.resolve(c.id + ".ppc"))) clips.add(c);
            }
        } catch (Exception e) {
            PocketPhone.LOG.warn("Couldn't read Tikitakis clips", e);
        }
    }

    private static void save() {
        if (dir == null) return;
        JsonObject root = new JsonObject();
        root.addProperty("nextId", nextId);
        JsonArray a = new JsonArray();
        for (Clip c : clips) {
            JsonObject o = new JsonObject();
            o.addProperty("id", c.id);
            o.addProperty("author", c.author.toString());
            o.addProperty("name", c.name);
            o.addProperty("handle", c.handle);
            o.addProperty("title", c.title);
            o.addProperty("text", c.text);
            o.addProperty("time", c.time);
            o.addProperty("views", c.views);
            JsonArray likes = new JsonArray();
            c.likes.forEach(u -> likes.add(u.toString()));
            o.add("likes", likes);
            a.add(o);
        }
        root.add("clips", a);
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("clips.json"), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            PocketPhone.LOG.warn("Couldn't save Tikitakis clips", e);
        }
    }
}
