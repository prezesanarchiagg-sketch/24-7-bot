package dev.pocketphone.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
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
 * Tikitakis comments, reposts and who you follow. Comments go to every online friend:
 * {@code [Phone*tikic] authorUuid|clipId|text}.
 */
public final class TikiSocial {
    public static final class Comment { public String name = "", text = ""; public long time; }

    private static Map<String, List<Comment>> comments;

    private static Path file() { return ClientPhone.baseDir().resolve("clips").resolve("comments.json"); }

    static String key(UUID author, long id) { return author + ":" + id; }

    static Map<String, List<Comment>> all() {
        if (comments == null) {
            comments = new HashMap<>();
            try {
                if (Files.exists(file())) {
                    Map<String, List<Comment>> m = new Gson().fromJson(Files.readString(file(), StandardCharsets.UTF_8), new TypeToken<Map<String, List<Comment>>>() {}.getType());
                    if (m != null) comments.putAll(m);
                }
            } catch (Exception e) {
                dev.pocketphone.PocketPhone.LOG.warn("Pocket Phone: couldn't read comments", e);
            }
        }
        return comments;
    }

    static void save() {
        try {
            Files.createDirectories(file().getParent());
            // keep it small: only the last 300 clips' comments
            if (comments.size() > 300) comments.keySet().removeIf(k -> comments.size() > 300 && Math.random() < 0.2);
            Files.writeString(file(), new Gson().toJson(comments), StandardCharsets.UTF_8);
        } catch (Exception e) {
            dev.pocketphone.PocketPhone.LOG.warn("Pocket Phone: couldn't save comments", e);
        }
    }

    public static List<Comment> of(UUID author, long id) {
        return all().getOrDefault(key(author, id), List.of());
    }

    public static void comment(UUID author, long id, String text) {
        text = text.replace('|', '/').replace('§', ' ').strip();
        if (text.isEmpty() || author == null) return;
        if (text.length() > 120) text = text.substring(0, 120);
        Comment c = new Comment();
        MinecraftClient mc = MinecraftClient.getInstance();
        c.name = mc.player == null ? "Me" : mc.player.getName().getString();
        c.text = text;
        c.time = System.currentTimeMillis();
        all().computeIfAbsent(key(author, id), k -> new ArrayList<>()).add(c);
        save();
        for (ClientPhone.Friend f : ClientPhone.friends)
            if (f.online) ClientPhone.whisperTo(f.name, "[Phone*tikic] " + author + "|" + id + "|" + text);
    }

    public static void onComment(UUID from, String name, String text) {
        if (ClientPhone.friend(from) == null) return;
        String[] p = text.split("\\|", 3);
        if (p.length < 3) return;
        try {
            UUID author = UUID.fromString(p[0].trim());
            long id = Long.parseLong(p[1].trim());
            Comment c = new Comment();
            c.name = name;
            c.text = p[2];
            c.time = System.currentTimeMillis();
            List<Comment> l = all().computeIfAbsent(key(author, id), k -> new ArrayList<>());
            if (l.stream().anyMatch(o -> o.name.equals(c.name) && o.text.equals(c.text))) return;
            l.add(c);
            save();
            if (author.equals(ClientPhone.me)) ClientPhone.toast("tiki", name + " commented", c.text);
        } catch (IllegalArgumentException ignored) {}
    }

    public static boolean follows(UUID u) {
        return u != null && Settings.get().tikiFollow.contains(u.toString());
    }

    public static void toggleFollow(UUID u) {
        Settings st = Settings.get();
        if (!st.tikiFollow.remove(u.toString())) st.tikiFollow.add(u.toString());
        st.save();
    }

    private TikiSocial() {}
}
