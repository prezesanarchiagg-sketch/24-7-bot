package dev.pocketphone.client;

import com.google.gson.*;
import dev.pocketphone.PocketPhone;
import dev.pocketphone.compat.Compat;
import dev.pocketphone.net.ClipPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Tikitakis on your side: saved clips (drafts), the server's feed, uploads, downloads and playback. */
public final class ClipClient {
    private ClipClient() {}

    public static final class Draft {
        public long id;
        public String title = "", text = "";
        public float seconds;
        public boolean posted;
    }

    public static final class FeedClip {
        public long id;
        public UUID author;
        public String name, handle, title, text;
        public long time;
        public int views, likes;
        public boolean liked;
        /** Set for clips shared through the web (no server mod): where to download it. */
        public String url;
        public long postId;
    }

    /** A decoded clip ready to play, with its own texture. */
    public static final class Video {
        final ClipCodec.Clip clip;
        Identifier texId;
        NativeImageBackedTexture tex;
        int shownFrame = -1;
        final long start = System.currentTimeMillis();

        Video(ClipCodec.Clip clip) { this.clip = clip; }

        public float seconds() { return clip.seconds(); }

        /** Draws the current frame scaled into the box, keeping its shape (black bars around it). */
        public void draw(DrawContext ctx, int x, int y, int w, int h, boolean playing) {
            MinecraftClient mc = MinecraftClient.getInstance();
            int cw = clip.w(), ch = clip.h();
            if (tex == null) {
                tex = Compat.texture(cw, ch);
                texId = PocketPhone.id("clip/" + Integer.toHexString(System.identityHashCode(this)));
                mc.getTextureManager().registerTexture(texId, tex);
            }
            int n = clip.frames().size();
            int frame = playing ? (int) ((System.currentTimeMillis() - start) * clip.fps() / 1000 % n) : 0;
            if (frame != shownFrame) {
                if (playing && Settings.get().clipSounds) ClipSounds.play(clip, shownFrame, frame);
                shownFrame = frame;
                NativeImage img = tex.getImage();
                short[] f = clip.frames().get(frame);
                if (img != null) {
                    for (int yy = 0; yy < ch; yy++) for (int xx = 0; xx < cw; xx++) Compat.setArgb(img, xx, yy, ClipCodec.argb(f[yy * cw + xx]));
                    tex.upload();
                }
            }
            float s = Math.min(w / (float) cw, h / (float) ch);
            int dw = Math.round(cw * s), dh = Math.round(ch * s);
            Compat.texture(ctx, texId, x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, cw, ch);
        }

        public float progress() {
            int n = clip.frames().size();
            return (float) ((System.currentTimeMillis() - start) * clip.fps() / 1000 % n) / n;
        }

        void close() {
            if (texId != null) MinecraftClient.getInstance().getTextureManager().destroyTexture(texId);
            tex = null;
        }
    }

    public static final List<Draft> drafts = new ArrayList<>();
    public static List<FeedClip> feed = new ArrayList<>();
    public static boolean feedLoaded;

    private static final Map<String, Video> videos = new LinkedHashMap<>();
    private static final Set<String> loading = new HashSet<>();
    private static final Map<Long, byte[][]> downloads = new HashMap<>();
    private static final ArrayDeque<ClipPayloads.Upload> outbox = new ArrayDeque<>();
    private static int outboxTotal;
    private static boolean draftsLoaded;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Clips can always be shared: through the server if it has Pocket Phone, otherwise through the web. */
    public static boolean canShare() {
        return MinecraftClient.getInstance().getNetworkHandler() != null;
    }

    /** True when the server has Pocket Phone, so clips go through the server instead of the web. */
    public static boolean serverMode() {
        return MinecraftClient.getInstance().getNetworkHandler() != null && ClientPlayNetworking.canSend(ClipPayloads.Upload.ID);
    }

    private static int webSeen = -1;

    /** Builds the feed from clips friends sent through the web. */
    private static void refreshWebFeed() {
        WebClips.load();
        List<FeedClip> list = new ArrayList<>();
        for (WebClips.Post p : WebClips.posts) {
            FeedClip c = new FeedClip();
            c.postId = p.id;
            c.id = p.id ^ ((long) (p.author == null ? 0 : p.author.hashCode()) << 20);
            c.author = p.author == null ? new UUID(0, 0) : p.author;
            c.name = p.name;
            c.handle = p.handle;
            c.title = p.title == null ? "" : p.title;
            c.text = p.text == null ? "" : p.text;
            c.time = p.time;
            c.liked = p.liked;
            c.likes = p.liked ? 1 : 0;
            c.url = p.url;
            list.add(c);
        }
        feed = list;
        feedLoaded = true;
    }

    private static FeedClip find(long id) {
        for (FeedClip c : feed) if (c.id == id) return c;
        return null;
    }

    public static void onJoin() {
        loadDrafts();
        feed = new ArrayList<>();
        feedLoaded = false;
        webSeen = -1;
        if (serverMode()) action("list", 0);
        else refreshWebFeed();
    }

    public static void reset() {
        for (Video v : videos.values()) v.close();
        videos.clear();
        loading.clear();
        downloads.clear();
        outbox.clear();
        feed = new ArrayList<>();
        feedLoaded = false;
    }

    public static void tick() {
        if (!serverMode() && MinecraftClient.getInstance().getNetworkHandler() != null && webSeen != WebClips.posts.hashCode()) {
            webSeen = WebClips.posts.hashCode();
            refreshWebFeed();
        }
        // Send a few upload pieces per tick so the connection isn't flooded.
        for (int i = 0; i < 4 && !outbox.isEmpty(); i++) ClientPlayNetworking.send(outbox.poll());
    }

    public static float uploadProgress() {
        if (WebClips.uploading) return 0.5f;
        return outboxTotal == 0 || outbox.isEmpty() ? -1 : 1f - outbox.size() / (float) outboxTotal;
    }

    public static void action(String type, long id) {
        if (serverMode()) { ClientPlayNetworking.send(new ClipPayloads.Action(type, id)); return; }
        FeedClip c = find(id);
        switch (type) {
            case "list" -> { WebClips.askFriends(); refreshWebFeed(); }
            case "like" -> { if (c != null) { WebClips.like(c.postId); refreshWebFeed(); } }
            case "delete" -> { if (c != null) { WebClips.delete(c.postId); refreshWebFeed(); } }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ saving clips (F8)

    public static void saveLastSeconds() {
        ClipCodec.Clip clip = ReplayBuffer.snapshot();
        if (clip == null) {
            ClientPhone.toast("error", "Tikitakis", Settings.get().recordClips
                    ? "Nothing recorded yet. Play a few seconds, then press it again."
                    : "Clip recording is off. Turn it on in Settings › Tikitakis.");
            return;
        }
        loadDrafts();
        long id = System.currentTimeMillis();
        CompletableFuture.supplyAsync(() -> {
            try {
                byte[] data = ClipCodec.encode(clip);
                Files.createDirectories(dir());
                Files.write(dir().resolve(id + ".ppc"), data);
                return data.length;
            } catch (Exception e) {
                PocketPhone.LOG.warn("Couldn't save clip", e);
                return -1;
            }
        }).thenAccept(size -> MinecraftClient.getInstance().execute(() -> {
            if (size < 0) { ClientPhone.toast("error", "Tikitakis", "Couldn't save the clip."); return; }
            Draft d = new Draft();
            d.id = id;
            d.seconds = clip.seconds();
            drafts.add(0, d);
            saveDrafts();
            ClientPhone.toast("tiki", "Clip saved", String.format(Locale.ROOT, "%.0f seconds. Open Tikitakis to add a title and post it.", d.seconds));
        }));
    }

    public static void upload(Draft d) {
        if (!canShare()) { ClientPhone.toast("error", "Tikitakis", "Join a world or server to post clips."); return; }
        if (!serverMode()) {
            try {
                WebClips.upload(d, Files.readAllBytes(dir().resolve(d.id + ".ppc")));
            } catch (Exception e) {
                ClientPhone.toast("error", "Tikitakis", "Couldn't read that clip.");
            }
            return;
        }
        if (!outbox.isEmpty()) { ClientPhone.toast("error", "Tikitakis", "Wait for the current upload to finish."); return; }
        try {
            byte[] data = Files.readAllBytes(dir().resolve(d.id + ".ppc"));
            if (data.length > ClipPayloads.MAX_CLIP_BYTES) { ClientPhone.toast("error", "Tikitakis", "Clip is too big. Try a shorter length or lower quality in Settings."); return; }
            JsonObject meta = new JsonObject();
            meta.addProperty("title", d.title);
            meta.addProperty("text", d.text);
            String handle = Settings.get().handle;
            meta.addProperty("handle", handle.isBlank() ? MinecraftClient.getInstance().getSession().getUsername() : handle);
            String m = meta.toString();
            int total = (data.length + ClipPayloads.UP_CHUNK - 1) / ClipPayloads.UP_CHUNK;
            int uploadId = new Random().nextInt(Integer.MAX_VALUE);
            for (int i = 0; i < total; i++) {
                byte[] part = Arrays.copyOfRange(data, i * ClipPayloads.UP_CHUNK, Math.min(data.length, (i + 1) * ClipPayloads.UP_CHUNK));
                outbox.add(new ClipPayloads.Upload(uploadId, i, total, m, part));
            }
            outboxTotal = total;
            d.posted = true;
            saveDrafts();
            ClientPhone.toast("tiki", "Tikitakis", "Uploading your clip…");
        } catch (Exception e) {
            ClientPhone.toast("error", "Tikitakis", "Couldn't read that clip.");
        }
    }

    public static void deleteDraft(Draft d) {
        drafts.remove(d);
        try { Files.deleteIfExists(dir().resolve(d.id + ".ppc")); } catch (Exception ignored) {}
        Video v = videos.remove("d" + d.id);
        if (v != null) v.close();
        saveDrafts();
    }

    // ------------------------------------------------------------------ network in

    public static void onFeed(String json) {
        List<FeedClip> list = new ArrayList<>();
        try {
            for (JsonElement e : JsonParser.parseString(json).getAsJsonArray()) {
                JsonObject o = e.getAsJsonObject();
                FeedClip c = new FeedClip();
                c.id = o.get("id").getAsLong();
                c.author = UUID.fromString(o.get("author").getAsString());
                c.name = o.get("name").getAsString();
                c.handle = o.get("handle").getAsString();
                c.title = o.get("title").getAsString();
                c.text = o.get("text").getAsString();
                c.time = o.get("time").getAsLong();
                c.views = o.get("views").getAsInt();
                c.likes = o.get("likes").getAsInt();
                c.liked = o.get("liked").getAsBoolean();
                list.add(c);
            }
        } catch (Exception e) {
            PocketPhone.LOG.warn("Bad Tikitakis feed", e);
        }
        feed = list;
        feedLoaded = true;
    }

    public static void onData(ClipPayloads.Data d) {
        byte[][] parts = downloads.computeIfAbsent(d.id(), k -> new byte[d.total()][]);
        if (parts.length != d.total() || d.index() >= parts.length) return;
        parts[d.index()] = d.data();
        for (byte[] p : parts) if (p == null) return;
        downloads.remove(d.id());
        int size = 0;
        for (byte[] p : parts) size += p.length;
        byte[] all = new byte[size];
        int off = 0;
        for (byte[] p : parts) { System.arraycopy(p, 0, all, off, p.length); off += p.length; }
        decodeInto("s" + d.id(), all);
    }

    public static void onNotice(ClipPayloads.Notice n) {
        ClientPhone.toast("error".equals(n.kind()) ? "error" : "tiki", "Tikitakis", n.text());
    }

    // ------------------------------------------------------------------ playback cache

    /** The server clip's video, starting a download if needed. Null while loading. */
    public static Video feedVideo(long id) {
        String key = "s" + id;
        Video v = videos.get(key);
        if (v == null && loading.add(key)) {
            FeedClip c = find(id);
            if (c != null && c.url != null) {
                WebClips.download(c.url).thenAccept(data -> {
                    if (data != null) decodeInto(key, data);
                    else MinecraftClient.getInstance().execute(() -> loading.remove(key));
                });
            } else if (serverMode()) action("get", id);
            else loading.remove(key);
        }
        return v;
    }

    public static Video draftVideo(Draft d) {
        String key = "d" + d.id;
        Video v = videos.get(key);
        if (v == null && loading.add(key)) {
            CompletableFuture.runAsync(() -> {
                try { decodeInto(key, Files.readAllBytes(dir().resolve(d.id + ".ppc"))); }
                catch (Exception e) { PocketPhone.LOG.warn("Couldn't read clip", e); }
            });
        }
        return v;
    }

    private static void decodeInto(String key, byte[] data) {
        CompletableFuture.supplyAsync(() -> {
            try { return ClipCodec.decode(data); } catch (Exception e) { return null; }
        }).thenAccept(clip -> MinecraftClient.getInstance().execute(() -> {
            loading.remove(key);
            if (clip == null) return;
            videos.put(key, new Video(clip));
            while (videos.size() > 4) {
                String first = videos.keySet().iterator().next();
                videos.remove(first).close();
            }
        }));
    }

    // ------------------------------------------------------------------ storage

    private static Path dir() {
        return ClientPhone.baseDir().resolve("clips");
    }

    private static void loadDrafts() {
        if (draftsLoaded) return;
        draftsLoaded = true;
        drafts.clear();
        try {
            Path meta = dir().resolve("drafts.json");
            if (Files.exists(meta)) {
                Draft[] list = GSON.fromJson(Files.readString(meta, StandardCharsets.UTF_8), Draft[].class);
                if (list != null) for (Draft d : list) if (Files.exists(dir().resolve(d.id + ".ppc"))) drafts.add(d);
            }
        } catch (Exception e) {
            PocketPhone.LOG.warn("Couldn't read clip list", e);
        }
    }

    public static void saveDrafts() {
        try {
            Files.createDirectories(dir());
            Files.writeString(dir().resolve("drafts.json"), GSON.toJson(drafts), StandardCharsets.UTF_8);
        } catch (Exception e) {
            PocketPhone.LOG.warn("Couldn't save clip list", e);
        }
    }
}
