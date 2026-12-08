package dev.pocketphone.server;

import com.google.gson.*;
import dev.pocketphone.PocketPhone;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Everything the phone remembers, saved in the world folder:
 * pocketphone/data.json plus pocketphone/photos/<id>.png.
 */
public class PhoneData {
    public static final int MAX_MESSAGES_PER_CHAT = 100;
    public static final int MAX_POSTS = 30;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public record Msg(UUID from, String text, long time) {}

    public static class Post {
        public long id;
        public UUID author;
        public String caption;
        public long time;
        public transient byte[] image;
        public final Set<UUID> likes = new HashSet<>();
    }

    public final Map<UUID, String> names = new HashMap<>();
    public final Map<UUID, Set<UUID>> friends = new HashMap<>();
    /** target -> players who sent target a friend request */
    public final Map<UUID, Set<UUID>> requests = new HashMap<>();
    public final Map<String, List<Msg>> chats = new HashMap<>();
    public final List<Post> posts = new ArrayList<>();
    public long nextPostId = 1;

    private transient Path dir;
    private transient boolean dirty;

    private static PhoneData instance;
    private static MinecraftServer instanceServer;

    public static PhoneData get(MinecraftServer server) {
        if (instance == null || instanceServer != server) {
            instance = load(server.getSavePath(WorldSavePath.ROOT).resolve("pocketphone"));
            instanceServer = server;
        }
        return instance;
    }

    public static void unload() {
        if (instance != null) instance.saveIfDirty();
        instance = null;
        instanceServer = null;
    }

    public static String chatKey(UUID a, UUID b) {
        return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
    }

    public Set<UUID> friendsOf(UUID u) { return friends.computeIfAbsent(u, k -> new LinkedHashSet<>()); }
    public Set<UUID> requestsTo(UUID u) { return requests.computeIfAbsent(u, k -> new LinkedHashSet<>()); }
    public List<Msg> chat(UUID a, UUID b) { return chats.computeIfAbsent(chatKey(a, b), k -> new ArrayList<>()); }
    public String name(UUID u) { return names.getOrDefault(u, "Unknown"); }

    public void markDirty() { dirty = true; }

    public void savePhoto(Post p) {
        try {
            Files.createDirectories(dir.resolve("photos"));
            Files.write(dir.resolve("photos").resolve(p.id + ".png"), p.image);
        } catch (IOException e) {
            PocketPhone.LOG.warn("Couldn't save photo {}", p.id, e);
        }
    }

    public void deletePhoto(long id) {
        try { Files.deleteIfExists(dir.resolve("photos").resolve(id + ".png")); } catch (IOException ignored) {}
    }

    public void saveIfDirty() {
        if (!dirty) return;
        dirty = false;
        JsonObject root = new JsonObject();
        JsonObject n = new JsonObject();
        names.forEach((u, s) -> n.addProperty(u.toString(), s));
        root.add("names", n);
        root.add("friends", setMap(friends));
        root.add("requests", setMap(requests));
        JsonObject c = new JsonObject();
        chats.forEach((k, list) -> {
            JsonArray a = new JsonArray();
            for (Msg m : list) {
                JsonObject o = new JsonObject();
                o.addProperty("from", m.from().toString());
                o.addProperty("text", m.text());
                o.addProperty("time", m.time());
                a.add(o);
            }
            c.add(k, a);
        });
        root.add("chats", c);
        JsonArray ps = new JsonArray();
        for (Post p : posts) {
            JsonObject o = new JsonObject();
            o.addProperty("id", p.id);
            o.addProperty("author", p.author.toString());
            o.addProperty("caption", p.caption);
            o.addProperty("time", p.time);
            JsonArray likes = new JsonArray();
            p.likes.forEach(u -> likes.add(u.toString()));
            o.add("likes", likes);
            ps.add(o);
        }
        root.add("posts", ps);
        root.addProperty("nextPostId", nextPostId);
        try {
            Files.createDirectories(dir);
            Path tmp = dir.resolve("data.json.tmp");
            Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
            Files.move(tmp, dir.resolve("data.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            PocketPhone.LOG.warn("Couldn't save phone data", e);
        }
    }

    private static PhoneData load(Path dir) {
        PhoneData d = new PhoneData();
        d.dir = dir;
        Path file = dir.resolve("data.json");
        if (!Files.exists(file)) return d;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            root.getAsJsonObject("names").entrySet().forEach(e -> d.names.put(UUID.fromString(e.getKey()), e.getValue().getAsString()));
            readSetMap(root.getAsJsonObject("friends"), d.friends);
            readSetMap(root.getAsJsonObject("requests"), d.requests);
            root.getAsJsonObject("chats").entrySet().forEach(e -> {
                List<Msg> list = new ArrayList<>();
                for (JsonElement el : e.getValue().getAsJsonArray()) {
                    JsonObject o = el.getAsJsonObject();
                    list.add(new Msg(UUID.fromString(o.get("from").getAsString()), o.get("text").getAsString(), o.get("time").getAsLong()));
                }
                d.chats.put(e.getKey(), list);
            });
            for (JsonElement el : root.getAsJsonArray("posts")) {
                JsonObject o = el.getAsJsonObject();
                Post p = new Post();
                p.id = o.get("id").getAsLong();
                p.author = UUID.fromString(o.get("author").getAsString());
                p.caption = o.get("caption").getAsString();
                p.time = o.get("time").getAsLong();
                for (JsonElement l : o.getAsJsonArray("likes")) p.likes.add(UUID.fromString(l.getAsString()));
                Path img = dir.resolve("photos").resolve(p.id + ".png");
                if (!Files.exists(img)) continue;
                p.image = Files.readAllBytes(img);
                d.posts.add(p);
            }
            d.nextPostId = Math.max(1, root.get("nextPostId").getAsLong());
        } catch (Exception e) {
            PocketPhone.LOG.error("Couldn't read {}, starting fresh", file, e);
        }
        return d;
    }

    private static JsonObject setMap(Map<UUID, Set<UUID>> map) {
        JsonObject o = new JsonObject();
        map.forEach((u, set) -> {
            if (set.isEmpty()) return;
            JsonArray a = new JsonArray();
            set.forEach(v -> a.add(v.toString()));
            o.add(u.toString(), a);
        });
        return o;
    }

    private static void readSetMap(JsonObject o, Map<UUID, Set<UUID>> out) {
        if (o == null) return;
        o.entrySet().forEach(e -> {
            Set<UUID> set = new LinkedHashSet<>();
            for (JsonElement v : e.getValue().getAsJsonArray()) set.add(UUID.fromString(v.getAsString()));
            out.put(UUID.fromString(e.getKey()), set);
        });
    }
}
