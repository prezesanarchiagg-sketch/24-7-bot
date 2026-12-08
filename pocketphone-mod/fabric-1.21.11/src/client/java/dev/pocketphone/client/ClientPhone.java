package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.net.Payloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** What the client knows about its phone: synced from the server, plus local read markers and photo textures. */
public final class ClientPhone {
    private ClientPhone() {}

    public record Msg(boolean mine, String text, long time) {}
    public record Person(UUID uuid, String name) {}
    public record PhotoTex(Identifier id, int w, int h) {}
    public record Toast(String kind, String title, String body, long shownAt) {}

    public static final class Friend {
        public UUID uuid;
        public String name;
        public boolean online;
        public final List<Msg> msgs = new ArrayList<>();
        public long lastTime() { return msgs.isEmpty() ? 0 : msgs.get(msgs.size() - 1).time(); }
    }

    public static final class Post {
        public long id;
        public UUID author;
        public String name, caption;
        public long time;
        public int likes;
        public boolean liked, mine;
    }

    public static final class Call {
        public String state; // OUTGOING, INCOMING, ACTIVE
        public UUID peer;
        public String name;
        public long startedLocal;
    }

    public static boolean synced;
    public static UUID me;
    public static List<Friend> friends = new ArrayList<>();
    public static List<Person> requests = new ArrayList<>();
    public static List<Person> outgoing = new ArrayList<>();
    public static List<Post> posts = new ArrayList<>();
    public static Call call;
    public static final List<Toast> toasts = new ArrayList<>();

    private static final Map<Long, PhotoTex> photos = new HashMap<>();
    private static final Set<Long> requested = new HashSet<>();
    private static final Properties lastRead = new Properties();
    private static boolean readLoaded;

    // ------------------------------------------------------------------ incoming

    public static void apply(String json) {
        JsonObject n = JsonParser.parseString(json).getAsJsonObject();
        synced = true;
        me = UUID.fromString(n.get("me").getAsString());
        List<Friend> fs = new ArrayList<>();
        for (JsonElement e : n.getAsJsonArray("friends")) {
            JsonObject c = e.getAsJsonObject();
            Friend f = new Friend();
            f.uuid = UUID.fromString(c.get("u").getAsString());
            f.name = c.get("n").getAsString();
            f.online = c.get("on").getAsBoolean();
            for (JsonElement x : c.getAsJsonArray("msgs")) {
                JsonObject m = x.getAsJsonObject();
                f.msgs.add(new Msg(m.get("mine").getAsBoolean(), m.get("t").getAsString(), m.get("at").getAsLong()));
            }
            fs.add(f);
        }
        friends = fs;
        requests = people(n, "requests");
        outgoing = people(n, "outgoing");
        List<Post> ps = new ArrayList<>();
        for (JsonElement e : n.getAsJsonArray("posts")) {
            JsonObject c = e.getAsJsonObject();
            Post p = new Post();
            p.id = c.get("id").getAsLong(); p.author = UUID.fromString(c.get("a").getAsString()); p.name = c.get("n").getAsString();
            p.caption = c.get("c").getAsString(); p.time = c.get("at").getAsLong(); p.likes = c.get("likes").getAsInt();
            p.liked = c.get("liked").getAsBoolean(); p.mine = c.get("mine").getAsBoolean();
            ps.add(p);
        }
        posts = ps;
        if (n.has("call")) {
            JsonObject c = n.getAsJsonObject("call");
            Call k = new Call();
            k.state = c.get("state").getAsString();
            k.peer = UUID.fromString(c.get("peer").getAsString());
            k.name = c.get("n").getAsString();
            k.startedLocal = System.currentTimeMillis() - c.get("elapsed").getAsLong();
            boolean becameActive = "ACTIVE".equals(k.state) && (call == null || !"ACTIVE".equals(call.state));
            call = k;
            if (becameActive) ding(1.6f);
        } else {
            call = null;
        }
    }

    private static List<Person> people(JsonObject n, String key) {
        List<Person> out = new ArrayList<>();
        for (JsonElement e : n.getAsJsonArray(key)) {
            JsonObject c = e.getAsJsonObject();
            out.add(new Person(UUID.fromString(c.get("u").getAsString()), c.get("n").getAsString()));
        }
        return out;
    }

    public static void onNotice(Payloads.Notice n) {
        toasts.add(new Toast(n.kind(), n.title(), n.body(), System.currentTimeMillis()));
        while (toasts.size() > 4) toasts.remove(0);
        switch (n.kind()) {
            case "msg", "post" -> ding(1.2f);
            case "friend" -> ding(1.5f);
            case "error" -> ding(0.6f);
            default -> {}
        }
    }

    public static void onPhoto(Payloads.Photo p) {
        try {
            NativeImage img = NativeImage.read(new ByteArrayInputStream(p.data()));
            int w = img.getWidth(), h = img.getHeight();
            Identifier id = PocketPhone.id("photo/" + p.id());
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "pocketphone photo", img));
            PhotoTex old = photos.put(p.id(), new PhotoTex(id, w, h));
            if (old != null && !old.id().equals(id)) MinecraftClient.getInstance().getTextureManager().destroyTexture(old.id());
        } catch (IOException e) {
            PocketPhone.LOG.warn("Couldn't read photo {}", p.id(), e);
        }
    }

    public static void reset() {
        synced = false;
        friends = new ArrayList<>();
        requests = new ArrayList<>();
        outgoing = new ArrayList<>();
        posts = new ArrayList<>();
        call = null;
        toasts.clear();
        requested.clear();
        MinecraftClient mc = MinecraftClient.getInstance();
        for (PhotoTex t : photos.values()) mc.getTextureManager().destroyTexture(t.id());
        photos.clear();
    }

    // ------------------------------------------------------------------ outgoing

    public static boolean serverHasPhone() {
        return ClientPlayNetworking.canSend(Payloads.Action.ID);
    }

    public static void send(String type, String a, String b) {
        if (!serverHasPhone()) {
            onNotice(new Payloads.Notice("error", "No signal", "This server doesn't have Pocket Phone installed."));
            return;
        }
        ClientPlayNetworking.send(new Payloads.Action(type, a == null ? "" : a, b == null ? "" : b));
    }

    public static void send(String type, String a) { send(type, a, ""); }

    public static boolean uploadPhoto(byte[] png, String caption) {
        if (!serverHasPhone()) { send("noop", ""); return false; }
        int size = Payloads.PhotoChunk.CHUNK_SIZE;
        int total = (png.length + size - 1) / size;
        if (total > Payloads.PhotoChunk.MAX_CHUNKS) return false;
        int uploadId = new Random().nextInt(Integer.MAX_VALUE);
        for (int i = 0; i < total; i++) {
            byte[] part = Arrays.copyOfRange(png, i * size, Math.min(png.length, (i + 1) * size));
            ClientPlayNetworking.send(new Payloads.PhotoChunk(uploadId, i, total, caption, part));
        }
        return true;
    }

    // ------------------------------------------------------------------ helpers

    public static PhotoTex photo(long id) {
        PhotoTex t = photos.get(id);
        if (t == null && requested.add(id)) send("photo_req", Long.toString(id));
        return t;
    }

    public static Friend friend(UUID u) {
        for (Friend f : friends) if (f.uuid.equals(u)) return f;
        return null;
    }

    public static int unread(Friend f) {
        loadRead();
        long seen = Long.parseLong(lastRead.getProperty(me + ":" + f.uuid, "0"));
        int n = 0;
        for (Msg m : f.msgs) if (!m.mine() && m.time() > seen) n++;
        return n;
    }

    public static int totalUnread() {
        int n = 0;
        for (Friend f : friends) n += unread(f);
        return n;
    }

    public static void markRead(Friend f) {
        if (unread(f) == 0) return;
        lastRead.setProperty(me + ":" + f.uuid, Long.toString(f.lastTime()));
        try {
            Files.createDirectories(readFile().getParent());
        } catch (IOException ignored) {}
        try (Writer w = Files.newBufferedWriter(readFile())) {
            lastRead.store(w, "Pocket Phone read markers");
        } catch (IOException ignored) {}
    }

    private static void loadRead() {
        if (readLoaded) return;
        readLoaded = true;
        Path f = readFile();
        if (Files.exists(f)) try (Reader r = Files.newBufferedReader(f)) { lastRead.load(r); } catch (IOException ignored) {}
    }

    private static Path readFile() {
        return MinecraftClient.getInstance().runDirectory.toPath().resolve("config").resolve("pocketphone-read.properties");
    }

    public static void ding(float pitch) {
        MinecraftClient.getInstance().getSoundManager().play(
                PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), pitch, 0.8f));
    }

    public static void ring() {
        MinecraftClient.getInstance().getSoundManager().play(
                PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), 1.0f, 0.9f));
    }
}
