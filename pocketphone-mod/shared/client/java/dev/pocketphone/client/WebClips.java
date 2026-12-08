package dev.pocketphone.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.pocketphone.PocketPhone;
import net.minecraft.client.MinecraftClient;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Tikitakis without a server mod. The clip file is uploaded to Litterbox (litterbox.catbox.moe, free,
 * no account, deleted automatically after 3 days), and the link goes to your friends in a phone whisper.
 * Their phones download it from there. Friends who were offline can ask for your recent clips later.
 */
public final class WebClips {
    private WebClips() {}

    static final long LIFETIME_MS = 72L * 3600_000;
    private static final int MAX_DOWNLOAD = 8_000_000;
    private static final Set<String> HOSTS = Set.of("litter.catbox.moe", "files.catbox.moe", "tmpfiles.org");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build();

    /** A clip someone (maybe you) posted through the web. */
    public static final class Post {
        public long id;
        public UUID author;
        public String name, handle, title, text, url;
        public float seconds;
        public long time;
        public boolean liked, mine;
    }

    static List<Post> posts = new ArrayList<>();
    private static boolean loaded;
    static boolean uploading;
    private static long lastAsk;

    // ------------------------------------------------------------------ posting

    public static void upload(ClipClient.Draft d, byte[] data) {
        if (uploading) { ClientPhone.toast("error", "Tikitakis", "Wait for the current upload to finish."); return; }
        if (data.length > MAX_DOWNLOAD) { ClientPhone.toast("error", "Tikitakis", "Clip is too big. Try a shorter length or lower quality in Settings."); return; }
        uploading = true;
        ClientPhone.toast("tiki", "Tikitakis", "Uploading your clip…");
        MinecraftClient mc = MinecraftClient.getInstance();
        String handle = Settings.get().handle.isBlank() ? mc.getSession().getUsername() : Settings.get().handle;
        CompletableFuture.supplyAsync(() -> {
            try {
                return uploadLitterbox(data);
            } catch (Exception e) {
                PocketPhone.LOG.warn("Litterbox upload failed, trying tmpfiles.org", e);
                try {
                    return uploadTmpfiles(data);
                } catch (Exception e2) {
                    PocketPhone.LOG.warn("Clip upload failed", e2);
                    return null;
                }
            }
        }).thenAccept(url -> mc.execute(() -> {
            uploading = false;
            if (url == null || !allowed(url)) { ClientPhone.toast("error", "Tikitakis", "Upload failed. Check your internet and try again."); return; }
            load();
            Post p = new Post();
            p.id = d.id;
            p.author = ClientPhone.me;
            p.name = mc.player != null ? mc.player.getName().getString() : handle;
            p.handle = handle;
            p.title = d.title;
            p.text = d.text;
            p.url = url;
            p.seconds = d.seconds;
            p.time = System.currentTimeMillis();
            p.mine = true;
            posts.removeIf(o -> o.mine && o.id == p.id);
            posts.add(0, p);
            save();
            d.posted = true;
            ClipClient.saveDrafts();
            int sent = 0;
            for (ClientPhone.Friend f : ClientPhone.friends) if (f.online) { ClientPhone.whisperTo(f.name, announce(p, f.name)); sent++; }
            ClientPhone.toast("tiki", "Posted!", sent == 0 ? "Friends will see it when they open Tikitakis." : "Sent to " + sent + (sent == 1 ? " friend." : " friends."));
        }));
    }

    private static String uploadLitterbox(byte[] data) throws Exception { return uploadLitterbox(data, "72h"); }

    static String uploadLitterbox(byte[] data, String time) throws Exception {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("reqtype", "fileupload");
        fields.put("time", time);
        String body = post("https://litterbox.catbox.moe/resources/internals/api.php", fields, "fileToUpload", data);
        body = body.trim();
        if (!body.startsWith("https://")) throw new IllegalStateException("Litterbox said: " + body);
        return body;
    }

    private static String uploadTmpfiles(byte[] data) throws Exception {
        String body = post("https://tmpfiles.org/api/v1/upload", Map.of(), "file", data);
        // {"status":"success","data":{"url":"https://tmpfiles.org/123/clip.bin"}} -> direct link is /dl/123/clip.bin
        String url = com.google.gson.JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("data").get("url").getAsString();
        url = url.replace("http://", "https://").replace("tmpfiles.org/", "tmpfiles.org/dl/");
        return url;
    }

    private static String post(String url, Map<String, String> fields, String fileField, byte[] data) throws Exception {
        String boundary = "----PocketPhone" + Long.toHexString(new Random().nextLong());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (var e : fields.entrySet()) {
            out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + e.getKey() + "\"\r\n\r\n" + e.getValue() + "\r\n").getBytes(StandardCharsets.UTF_8));
        }
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + fileField + "\"; filename=\"tikitakis.bin\"\r\n"
                + "Content-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(data);
        out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(90))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .header("User-Agent", "PocketPhone-Minecraft-Mod")
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()))
                .build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() / 100 != 2) throw new IllegalStateException("HTTP " + res.statusCode() + ": " + res.body());
        return res.body();
    }

    /** The whisper that tells a friend about a clip. Fits the 256-character chat limit. */
    private static String announce(Post p, String to) {
        int room = 250 - ("msg " + to + " ").length();
        String head = "[Phone*tiki] " + p.id + "|" + p.url + "|" + Math.round(p.seconds) + "|" + clean(p.handle) + "|";
        String title = clean(p.title), text = clean(p.text);
        int left = room - head.length() - 1;
        if (title.length() > left) title = title.substring(0, Math.max(0, left));
        left -= title.length();
        if (text.length() > left) text = text.substring(0, Math.max(0, left));
        return head + title + "|" + text;
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace('|', '/').replace('§', ' ').strip();
    }

    static boolean allowed(String url) {
        try {
            URI u = URI.create(url);
            return "https".equals(u.getScheme()) && HOSTS.contains(u.getHost());
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ receiving

    /** A friend posted (or re-sent) a clip. */
    static void onAnnounce(UUID from, String name, String body) {
        String[] p = body.split("\\|", 6);
        if (p.length < 6 || !allowed(p[1])) return;
        load();
        Post post = new Post();
        try {
            post.id = Long.parseLong(p[0].trim());
            post.seconds = Float.parseFloat(p[2]);
        } catch (NumberFormatException e) {
            return;
        }
        post.author = from;
        post.name = name;
        post.url = p[1].trim();
        post.handle = p[3].isBlank() ? name : p[3];
        post.title = p[4];
        post.text = p[5];
        post.time = Math.min(System.currentTimeMillis(), post.id);
        if (System.currentTimeMillis() - post.time > LIFETIME_MS) return;
        boolean isNew = posts.stream().noneMatch(o -> from.equals(o.author) && o.id == post.id);
        if (!isNew) return;
        posts.add(post);
        posts.sort((a, b) -> Long.compare(b.time, a.time));
        save();
        ClientPhone.toast("tiki", "@" + post.handle + " posted", post.title.isBlank() ? "a new clip" : post.title);
    }

    static void onDelete(UUID from, String body) {
        load();
        try {
            long id = Long.parseLong(body.trim());
            if (posts.removeIf(o -> from.equals(o.author) && o.id == id)) save();
        } catch (NumberFormatException ignored) {}
    }

    /** A friend opened Tikitakis and asked for clips they missed. Send our last few. */
    static void onAsk(String name) {
        load();
        int n = 0;
        for (Post p : posts) {
            if (!p.mine || System.currentTimeMillis() - p.time > LIFETIME_MS) continue;
            ClientPhone.whisperTo(name, announce(p, name));
            if (++n >= 3) break;
        }
    }

    /** Opening the feed: ask online friends for clips we may have missed (at most once a minute). */
    public static void askFriends() {
        long now = System.currentTimeMillis();
        if (now - lastAsk < 60_000) return;
        lastAsk = now;
        for (ClientPhone.Friend f : ClientPhone.friends) if (f.online) ClientPhone.whisperTo(f.name, "[Phone*tiki?] asked for your latest clips");
    }

    public static void delete(long id) {
        load();
        Post mine = null;
        for (Post p : posts) if (p.mine && p.id == id) mine = p;
        if (mine == null) return;
        posts.remove(mine);
        save();
        for (ClientPhone.Friend f : ClientPhone.friends) if (f.online) ClientPhone.whisperTo(f.name, "[Phone*tikidel] " + id);
        ClientPhone.toast("tiki", "Tikitakis", "Removed. The file itself expires within 3 days.");
    }

    /** Shares a friend's clip with your own friends. */
    public static int repost(long id) {
        load();
        for (Post p : posts) if (p.id == id) {
            MinecraftClient mc = MinecraftClient.getInstance();
            Post r = new Post();
            r.id = p.id; r.url = p.url; r.seconds = p.seconds; r.handle = p.handle; r.text = p.text;
            r.title = "↻ " + (mc.player == null ? "" : mc.player.getName().getString()) + ": " + (p.title == null ? "" : p.title);
            int sent = 0;
            for (ClientPhone.Friend f : ClientPhone.friends) if (f.online && !f.uuid.equals(p.author)) { ClientPhone.whisperTo(f.name, announce(r, f.name)); sent++; }
            return sent;
        }
        return 0;
    }

    public static void like(long id) {
        for (Post p : posts) if (p.id == id) { p.liked = !p.liked; save(); return; }
    }

    /** Downloads a clip from its link (only from the known clip hosts). */
    static CompletableFuture<byte[]> download(String url) {
        return CompletableFuture.supplyAsync(() -> {
            if (!allowed(url)) return null;
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60))
                        .header("User-Agent", "PocketPhone-Minecraft-Mod").GET().build();
                HttpResponse<InputStream> res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
                if (res.statusCode() / 100 != 2) return null;
                try (InputStream in = res.body()) {
                    byte[] data = in.readNBytes(MAX_DOWNLOAD + 1);
                    return data.length > MAX_DOWNLOAD ? null : data;
                }
            } catch (Exception e) {
                PocketPhone.LOG.warn("Couldn't download clip " + url, e);
                return null;
            }
        });
    }

    // ------------------------------------------------------------------ storage

    private static Path file() {
        return ClientPhone.baseDir().resolve("clips").resolve("web-feed.json");
    }

    static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (Files.exists(file())) {
                Post[] list = GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8), Post[].class);
                if (list != null) posts = new ArrayList<>(Arrays.asList(list));
            }
        } catch (Exception e) {
            PocketPhone.LOG.warn("Couldn't read Tikitakis feed", e);
        }
        long now = System.currentTimeMillis();
        posts.removeIf(p -> p == null || p.url == null || now - p.time > LIFETIME_MS);
    }

    static void save() {
        long now = System.currentTimeMillis();
        posts.removeIf(p -> now - p.time > LIFETIME_MS);
        while (posts.size() > 150) posts.remove(posts.size() - 1);
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(posts), StandardCharsets.UTF_8);
        } catch (Exception e) {
            PocketPhone.LOG.warn("Couldn't save Tikitakis feed", e);
        }
    }
}
