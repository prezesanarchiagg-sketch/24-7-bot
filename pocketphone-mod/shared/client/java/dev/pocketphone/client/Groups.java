package dev.pocketphone.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.MinecraftClient;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Group chats and clans. No server needed: every message is whispered to each member who is online.
 * <pre>
 *   [Phone*ginv] id|clan(0/1)|tag|color|name|member,member,...   (add / update a group)
 *   [Phone*g] id|text                                              (message)
 *   [Phone*gleave] id                                              (left the group)
 *   [Phone*gplace] id|name|x|y|z|dim                               (clan waypoint)
 * </pre>
 */
public final class Groups {
    public static final class GMsg { public String from = ""; public String text = ""; public long time; }

    public static final class Group {
        public String id = "", name = "", tag = "";
        public int color = 0xFF0A84FF;
        public boolean clan;
        public String owner = "";
        public List<String> members = new ArrayList<>(); // names (case kept), me included
        public List<GMsg> msgs = new ArrayList<>();
        public int unread;
    }

    public static final List<Group> groups = new ArrayList<>();
    private static String loadedFor;

    public static final int[] COLORS = {0xFF0A84FF, 0xFFFF3B30, 0xFF34C759, 0xFFFF9500, 0xFFAF52DE, 0xFFFFD60A, 0xFF64D2FF, 0xFFFF2D55};

    private static Path file() {
        return ClientPhone.baseDir().resolve("groups").resolve((ClientPhone.serverKey == null ? "unknown" : ClientPhone.serverKey) + ".json");
    }

    public static void ensure() {
        String key = ClientPhone.serverKey;
        if (key == null || key.equals(loadedFor)) return;
        loadedFor = key;
        groups.clear();
        try {
            if (Files.exists(file())) {
                List<Group> l = new Gson().fromJson(Files.readString(file(), StandardCharsets.UTF_8), new TypeToken<List<Group>>() {}.getType());
                if (l != null) for (Group g : l) {
                    if (g == null || g.id == null) continue;
                    if (g.members == null) g.members = new ArrayList<>();
                    if (g.msgs == null) g.msgs = new ArrayList<>();
                    groups.add(g);
                }
            }
        } catch (Exception e) {
            dev.pocketphone.PocketPhone.LOG.warn("Pocket Phone: couldn't read groups", e);
        }
    }

    public static void save() {
        if (loadedFor == null) return;
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new Gson().toJson(groups), StandardCharsets.UTF_8);
        } catch (Exception e) {
            dev.pocketphone.PocketPhone.LOG.warn("Pocket Phone: couldn't save groups", e);
        }
    }

    public static void reset() { loadedFor = null; groups.clear(); }

    static String myName() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player == null ? "" : mc.player.getName().getString();
    }

    public static List<Group> mineClans() {
        ensure();
        List<Group> l = new ArrayList<>();
        for (Group g : groups) if (g.clan) l.add(g);
        return l;
    }

    public static Group byId(String id) {
        ensure();
        for (Group g : groups) if (g.id.equals(id)) return g;
        return null;
    }

    public static int unread() {
        ensure();
        int n = 0;
        for (Group g : groups) n += g.unread;
        return n;
    }

    /** Your clan tag for your profile ("" if none). */
    public static String myClanTag() {
        for (Group g : mineClans()) return g.tag;
        return "";
    }

    private static String clean(String s, int max) {
        s = s.replace('|', '/').replace('§', ' ').replace(',', ' ').strip();
        return s.length() > max ? s.substring(0, max) : s;
    }

    public static Group create(String name, boolean clan, String tag, int color, List<String> members) {
        ensure();
        Group g = new Group();
        g.id = UUID.randomUUID().toString().substring(0, 8);
        g.name = clean(name.isBlank() ? (clan ? "My clan" : "Group") : name, 24);
        g.clan = clan;
        g.tag = clean(tag, 4).toUpperCase(Locale.ROOT);
        g.color = color;
        g.owner = myName();
        g.members.add(myName());
        for (String m : members) if (!m.equalsIgnoreCase(myName()) && !g.members.contains(m)) g.members.add(m);
        groups.add(0, g);
        save();
        announce(g);
        return g;
    }

    static String encode(Group g) {
        return g.id + "|" + (g.clan ? 1 : 0) + "|" + g.tag + "|" + Integer.toHexString(g.color) + "|" + clean(g.name, 24) + "|" + String.join(",", g.members);
    }

    /** Sends the member list to everyone (after creating, adding or removing someone). */
    public static void announce(Group g) {
        for (String m : g.members) if (!m.equalsIgnoreCase(myName()) && online(m)) ClientPhone.whisperTo(m, "[Phone*ginv] " + encode(g));
    }

    public static void addMember(Group g, String name) {
        if (g.members.stream().anyMatch(m -> m.equalsIgnoreCase(name))) return;
        g.members.add(name);
        save();
        announce(g);
    }

    public static void leave(Group g) {
        for (String m : g.members) if (!m.equalsIgnoreCase(myName()) && online(m)) ClientPhone.whisperTo(m, "[Phone*gleave] " + g.id);
        groups.remove(g);
        save();
    }

    public static void send(Group g, String text) {
        text = text.replace('§', ' ').strip();
        if (text.isEmpty()) return;
        if (text.length() > 180) text = text.substring(0, 180);
        GMsg m = new GMsg();
        m.from = myName();
        m.text = text;
        m.time = System.currentTimeMillis();
        g.msgs.add(m);
        trim(g);
        save();
        for (String n : g.members) if (!n.equalsIgnoreCase(myName()) && online(n)) ClientPhone.whisperTo(n, "[Phone*g] " + g.id + "|" + text);
    }

    public static int sharePlace(Group g, Places.Place p) {
        int sent = 0;
        for (String n : g.members) if (!n.equalsIgnoreCase(myName()) && online(n)) {
            ClientPhone.whisperTo(n, "[Phone*gplace] " + g.id + "|" + Places.encode(p));
            sent++;
        }
        return sent;
    }

    private static void trim(Group g) {
        while (g.msgs.size() > 300) g.msgs.remove(0);
    }

    static boolean online(String name) {
        for (ClientPhone.Friend f : ClientPhone.friends) if (f.name.equalsIgnoreCase(name)) return f.online;
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.getNetworkHandler() != null && mc.getNetworkHandler().getPlayerList().stream()
                .anyMatch(e -> name.equalsIgnoreCase(ClientPhone.profileName(e)));
    }

    // ------------------------------------------------------------------ incoming

    public static void onWhisper(UUID from, String name, String code, String text) {
        ensure();
        switch (code) {
            case "ginv" -> {
                if (ClientPhone.friend(from) == null) return; // only friends can add you
                String[] p = text.split("\\|", 6);
                if (p.length < 6) return;
                Group g = byId(p[0]);
                boolean isNew = g == null;
                if (isNew) { g = new Group(); g.id = p[0]; g.owner = name; groups.add(0, g); }
                g.clan = p[1].equals("1");
                g.tag = clean(p[2], 4);
                try { g.color = (int) Long.parseLong(p[3], 16); } catch (NumberFormatException ignored) {}
                g.name = clean(p[4], 24);
                g.members.clear();
                for (String m : p[5].split(",")) if (!m.isBlank()) g.members.add(m.strip());
                if (g.members.stream().noneMatch(m -> m.equalsIgnoreCase(myName()))) { groups.remove(g); save(); return; }
                save();
                if (isNew) ClientPhone.toast("msg", g.clan ? "Clan invite" : "New group", name + " added you to " + (g.clan ? "[" + g.tag + "] " : "") + g.name);
            }
            case "g" -> {
                int bar = text.indexOf('|');
                if (bar < 0) return;
                Group g = byId(text.substring(0, bar));
                if (g == null || g.members.stream().noneMatch(m -> m.equalsIgnoreCase(name))) return;
                GMsg m = new GMsg();
                m.from = name;
                m.text = text.substring(bar + 1);
                m.time = System.currentTimeMillis();
                g.msgs.add(m);
                g.unread++;
                trim(g);
                save();
                if (!GroupsApp.isOpen(g)) ClientPhone.toast("msg", (g.clan ? "[" + g.tag + "] " : "") + g.name, name + ": " + m.text);
            }
            case "gleave" -> {
                Group g = byId(text.trim());
                if (g == null) return;
                g.members.removeIf(m -> m.equalsIgnoreCase(name));
                GMsg m = new GMsg();
                m.from = "";
                m.text = name + " left";
                m.time = System.currentTimeMillis();
                g.msgs.add(m);
                save();
            }
            case "gplace" -> {
                int bar = text.indexOf('|');
                if (bar < 0) return;
                Group g = byId(text.substring(0, bar));
                if (g == null) return;
                Places.onShared(name, text.substring(bar + 1), g.clan ? "clan" : "shared");
            }
            default -> {}
        }
    }

    private Groups() {}
}
