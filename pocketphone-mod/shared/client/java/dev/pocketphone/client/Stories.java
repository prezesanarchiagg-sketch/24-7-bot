package dev.pocketphone.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.pocketphone.PocketPhone;
import dev.pocketphone.compat.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 24-hour stories: a screenshot with a caption that your friends can see for a day.
 * The picture is uploaded to Litterbox (deleted by them after 24 h), friends get the link by whisper:
 * {@code [Phone*story] id|url|caption}
 */
public final class Stories {
    public static final long LIFETIME = 24L * 3600_000;

    public static final class Story {
        public long id;
        public UUID author;
        public String name = "", url = "", caption = "";
        public long time;
        public boolean seen;
    }

    public static final List<Story> stories = new ArrayList<>();
    private static boolean loaded;
    static volatile String status;
    private static int captureIn = -1;
    private static String pendingCaption = "";
    private static final Map<Long, ClientPhone.PhotoTex> textures = new HashMap<>();
    private static final Map<Long, Boolean> loading = new HashMap<>();
    private static long lastAsk;

    private static Path file() { return ClientPhone.baseDir().resolve("stories.json"); }

    static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (Files.exists(file())) {
                List<Story> l = new Gson().fromJson(Files.readString(file(), StandardCharsets.UTF_8), new TypeToken<List<Story>>() {}.getType());
                if (l != null) for (Story s : l) if (s != null && s.url != null) stories.add(s);
            }
        } catch (Exception e) {
            PocketPhone.LOG.warn("Pocket Phone: couldn't read stories", e);
        }
        prune();
    }

    static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new Gson().toJson(stories), StandardCharsets.UTF_8);
        } catch (Exception e) {
            PocketPhone.LOG.warn("Pocket Phone: couldn't save stories", e);
        }
    }

    static void prune() {
        long now = System.currentTimeMillis();
        stories.removeIf(s -> now - s.time > LIFETIME);
    }

    /** Stories grouped per person, newest person first; yours first. */
    public static List<List<Story>> byPerson() {
        load();
        prune();
        Map<UUID, List<Story>> m = new java.util.LinkedHashMap<>();
        List<Story> sorted = new ArrayList<>(stories);
        sorted.sort((a, b) -> Long.compare(b.time, a.time));
        UUID me = ClientPhone.me;
        if (me != null) for (Story s : sorted) if (me.equals(s.author)) m.computeIfAbsent(s.author, k -> new ArrayList<>()).add(0, s);
        for (Story s : sorted) if (!s.author.equals(me)) m.computeIfAbsent(s.author, k -> new ArrayList<>()).add(0, s);
        return new ArrayList<>(m.values());
    }

    public static int unseen() {
        load();
        int n = 0;
        for (Story s : stories) if (!s.seen && !s.author.equals(ClientPhone.me) && System.currentTimeMillis() - s.time < LIFETIME) n++;
        return n;
    }

    /** Closes the phone, takes a screenshot a moment later and posts it. */
    public static void post(String caption) {
        pendingCaption = caption == null ? "" : caption.replace('|', '/').replace('§', ' ').strip();
        if (pendingCaption.length() > 60) pendingCaption = pendingCaption.substring(0, 60);
        MinecraftClient.getInstance().setScreen(null);
        captureIn = 4;
        status = "Smile…";
    }

    public static void tick(MinecraftClient mc) {
        if (captureIn > 0 && --captureIn == 0) {
            captureIn = -1;
            Compat.capture(full -> {
                byte[] png;
                try { png = PhotoUtil.encodeForUpload(full); } catch (Exception e) { status = "Couldn't take the picture"; return; }
                finally { full.close(); }
                status = "Uploading…";
                String caption = pendingCaption;
                java.util.concurrent.CompletableFuture.runAsync(() -> {
                    try {
                        String url = WebClips.uploadLitterbox(png, "24h");
                        mc.execute(() -> published(url, caption, png));
                    } catch (Exception e) {
                        PocketPhone.LOG.warn("Story upload failed", e);
                        status = "Upload failed. Try again later.";
                        mc.execute(() -> ClientPhone.toast("error", "Story", "Upload failed"));
                    }
                });
            });
        }
        if (mc.world != null && mc.world.getTime() % 1200 == 0) prune();
    }

    private static void published(String url, String caption, byte[] png) {
        load();
        Story s = new Story();
        s.id = System.currentTimeMillis();
        s.author = ClientPhone.me;
        MinecraftClient mc = MinecraftClient.getInstance();
        s.name = mc.player != null ? mc.player.getName().getString() : "Me";
        s.url = url;
        s.caption = caption;
        s.time = System.currentTimeMillis();
        s.seen = true;
        stories.add(s);
        save();
        register(s.id, png);
        status = null;
        for (ClientPhone.Friend f : ClientPhone.friends) if (f.online) ClientPhone.whisperTo(f.name, announce(s));
        ClientPhone.toast("tiki", "Story posted", "Your friends can see it for 24 hours");
    }

    static String announce(Story s) {
        return "[Phone*story] " + s.id + "|" + s.url + "|" + s.caption;
    }

    /** A friend came online / asked: send them our live stories. */
    public static void sendMine(String to) {
        load();
        for (Story s : stories) if (s.author.equals(ClientPhone.me) && System.currentTimeMillis() - s.time < LIFETIME) ClientPhone.whisperTo(to, announce(s));
    }

    public static void askFriends() {
        if (System.currentTimeMillis() - lastAsk < 60_000) return;
        lastAsk = System.currentTimeMillis();
        for (ClientPhone.Friend f : ClientPhone.friends) if (f.online) ClientPhone.whisperTo(f.name, "[Phone*story?] ");
    }

    public static void onWhisper(UUID from, String name, String code, String text) {
        if (ClientPhone.friend(from) == null) return;
        if (code.equals("story?")) { sendMine(name); return; }
        String[] p = text.split("\\|", 3);
        if (p.length < 2) return;
        load();
        long id;
        try { id = Long.parseLong(p[0].trim()); } catch (NumberFormatException e) { return; }
        if (System.currentTimeMillis() - id > LIFETIME || !WebClips.allowed(p[1].trim())) return;
        for (Story s : stories) if (s.id == id && from.equals(s.author)) return;
        Story s = new Story();
        s.id = id;
        s.author = from;
        s.name = name;
        s.url = p[1].trim();
        s.caption = p.length > 2 ? p[2] : "";
        s.time = id;
        stories.add(s);
        save();
        ClientPhone.toast("tiki", name + " posted a story", s.caption.isEmpty() ? "Open Stories to see it" : s.caption);
    }

    public static void delete(Story s) {
        stories.remove(s);
        save();
    }

    /** The picture, downloading it the first time. Null while loading. */
    public static ClientPhone.PhotoTex texture(Story s) {
        ClientPhone.PhotoTex t = textures.get(s.id);
        if (t != null || loading.containsKey(s.id)) return t;
        loading.put(s.id, true);
        WebClips.download(s.url).thenAccept(data -> MinecraftClient.getInstance().execute(() -> {
            if (data != null) register(s.id, data);
        }));
        return null;
    }

    public static boolean failed(Story s) { return loading.containsKey(s.id) && !textures.containsKey(s.id) && Boolean.FALSE.equals(loading.get(s.id)); }

    private static void register(long id, byte[] png) {
        try {
            NativeImage img = NativeImage.read(new java.io.ByteArrayInputStream(png));
            Identifier tid = PocketPhone.id("story/" + id);
            int w = img.getWidth(), h = img.getHeight();
            MinecraftClient.getInstance().getTextureManager().registerTexture(tid, Compat.texture(img));
            textures.put(id, new ClientPhone.PhotoTex(tid, w, h));
        } catch (Exception e) {
            loading.put(id, false);
        }
    }

    public static void reset() {
        MinecraftClient mc = MinecraftClient.getInstance();
        for (ClientPhone.PhotoTex t : textures.values()) mc.getTextureManager().destroyTexture(t.id());
        textures.clear();
        loading.clear();
    }

    private Stories() {}
}
