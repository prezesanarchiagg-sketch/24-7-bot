package dev.pocketphone.client;

import com.google.gson.*;
import dev.pocketphone.PocketPhone;
import dev.pocketphone.compat.Compat;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;

/**
 * The whole phone, client side only. Friends, texts and call signals travel between players as
 * ordinary /msg whispers tagged "[Phone]", so the server needs nothing installed. Players with the
 * mod see them on the phone (and the whisper is hidden from chat); players without it see a normal
 * whisper. Chats are saved per server in config/pocketphone/, photos in config/pocketphone/photos/.
 */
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
        /** What they share about themselves (asked for when you open their profile). */
        public Map<String, String> profile = new HashMap<>();
        public long profileTime;
        /** Texts written while they were offline; sent when they come online. */
        public final List<String> queued = new ArrayList<>();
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
        /** Extra people in a group call (up to 3 others in total), in the order they joined. */
        public final Map<UUID, String> others = new LinkedHashMap<>();
        /** People we invited into this call who haven't answered yet. */
        public final Map<UUID, Long> inviting = new HashMap<>();

        public boolean has(UUID u) {
            return u != null && (u.equals(peer) || others.containsKey(u));
        }

        public int size() { return 1 + others.size(); }

        /** Everyone else in the call: the first person, then the rest. */
        public Map<UUID, String> members() {
            Map<UUID, String> m = new LinkedHashMap<>();
            m.put(peer, name);
            m.putAll(others);
            return m;
        }

        public String title() {
            if (others.isEmpty()) return name;
            return name + " + " + others.size() + (others.size() == 1 ? " other" : " others");
        }
    }

    public static final int MAX_CALL = 4;
    private static final boolean DEBUG_GROUP = Boolean.getBoolean("pocketphone.debugGroup");

    private static final String TAG = "[Phone";
    private static final Pattern BODY = Pattern.compile("\\[Phone(?:\\*([a-z]+\\??))?]\\s?(.*)", Pattern.DOTALL);
    private static final int MAX_MESSAGES = 200;
    private static final long RING_TIMEOUT_MS = 30_000;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static boolean synced;
    public static UUID me;
    public static List<Friend> friends = new ArrayList<>();
    public static List<Person> requests = new ArrayList<>();
    public static List<Person> outgoing = new ArrayList<>();
    /** Friend requests to players who were offline; sent as soon as they join. */
    public static List<String> waitingAdds = new ArrayList<>();
    private static int offlineCheck;
    public static List<Post> posts = new ArrayList<>();
    public static Call call;
    public static final List<Toast> toasts = new ArrayList<>();
    /** Last time something happened on the phone; the side phone hides itself after a quiet while. */
    public static long lastActivity = System.currentTimeMillis();
    public static long joinTime = System.currentTimeMillis();

    /** A friend's shared location, shown as a marker on your screen. */
    public static final class Waypoint {
        public UUID uuid;
        public String name;
        public double x, y, z;
        public String dim = "";
        public long updated, started, lastAsk;
        /** Set when this marker came from a friend's alert: fixed spot, no live updates. */
        public boolean alert;
    }
    public static final Map<UUID, Waypoint> waypoints = new LinkedHashMap<>();

    private static final Map<Long, PhotoTex> photos = new HashMap<>();
    private static final Properties lastRead = new Properties();
    private static boolean readLoaded;
    static String serverKey;
    private static boolean dirty;
    /** Bodies we whispered in the last few seconds, so the server's echo of them can be hidden. */
    private static final Map<String, Long> recentlySent = new HashMap<>();

    // ------------------------------------------------------------------ lifecycle

    public static void onJoin(MinecraftClient mc) {
        reset();
        if (mc.player == null) return;
        me = mc.player.getUuid();
        joinTime = System.currentTimeMillis();
        serverKey = serverKey(mc);
        loadServer();
        loadGallery();
        synced = true;
    }

    public static void reset() {
        saveIfDirty();
        synced = false;
        friends = new ArrayList<>();
        requests = new ArrayList<>();
        outgoing = new ArrayList<>();
        waitingAdds = new ArrayList<>();
        posts = new ArrayList<>();
        call = null;
        toasts.clear();
        recentlySent.clear();
        waypoints.clear();
        MinecraftClient mc = MinecraftClient.getInstance();
        for (PhotoTex t : photos.values()) mc.getTextureManager().destroyTexture(t.id());
        photos.clear();
        serverKey = null;
    }

    /** Runs every client tick. */
    private static long lastCam;

    public static void tick(MinecraftClient mc) {
        if (!synced) return;
        ClientPlayNetworkHandler nh = mc.getNetworkHandler();
        // In a video call, tell the friend where our camera is so they can see the land behind us.
        if (call != null && "ACTIVE".equals(call.state) && mc.player != null && Settings.get().shareLocation
                && !call.peer.equals(me) && System.currentTimeMillis() - lastCam > 3000) {
            lastCam = System.currentTimeMillis();
            whisperRaw(call.name, String.format(Locale.ROOT, "[Phone*cam] %.1f %.1f %.1f %.0f %s", mc.player.getX(), mc.player.getY(),
                    mc.player.getZ(), net.minecraft.util.math.MathHelper.wrapDegrees(mc.player.getYaw()), dimension()));
        }
        for (Friend f : friends) {
            boolean on = nh != null && nh.getPlayerListEntry(f.uuid) != null;
            if (on) {
                PlayerListEntry e = nh.getPlayerListEntry(f.uuid);
                String n = profileName(e);
                if (n != null && !n.equals(f.name)) { f.name = n; dirty = true; }
            }
            if (on && !f.online && !f.queued.isEmpty()) {
                // they just came online: deliver what you wrote while they were away
                for (String q : f.queued) whisperRaw(f.name, "[Phone] " + q);
                toast("info", "Delivered", f.queued.size() + (f.queued.size() == 1 ? " text" : " texts") + " sent to " + f.name + ".");
                f.queued.clear();
                dirty = true;
            }
            f.online = on;
        }
        if (++offlineCheck % 40 == 0 && !waitingAdds.isEmpty()) {
            for (String w : new ArrayList<>(waitingAdds)) {
                if (findOnline(w) != null) { waitingAdds.remove(w); dirty = true; addFriend(w); }
            }
        }
        long now = System.currentTimeMillis();
        if (call != null) {
            for (UUID u : new ArrayList<>(call.others.keySet()))
                if ((nh == null || nh.getPlayerListEntry(u) == null) && !DEBUG_GROUP) memberLeft(u, "went offline");
            call.inviting.values().removeIf(t -> now - t > RING_TIMEOUT_MS);
        }
        if (call != null) {
            boolean peerOnline = nh != null && nh.getPlayerListEntry(call.peer) != null;
            if (!peerOnline && "ACTIVE".equals(call.state) && !call.others.isEmpty()) memberLeft(call.peer, "went offline");
            else if (!peerOnline) endCall("went offline", false);
            else if ("OUTGOING".equals(call.state) && now - call.startedLocal > RING_TIMEOUT_MS) {
                whisper(call.name, "end", "ended the call");
                endCall("didn't answer", false);
            } else if ("INCOMING".equals(call.state) && now - call.startedLocal > RING_TIMEOUT_MS + 5000) {
                endCall("missed call", false);
            }
        }
        recentlySent.values().removeIf(t -> now - t > 15_000);
        for (Waypoint w : new ArrayList<>(waypoints.values())) {
            if (now - w.started > 10 * 60_000 || (!w.alert && !isOnline(w.uuid))) { waypoints.remove(w.uuid); continue; }
            if (!w.alert && now - w.lastAsk > 10_000) { w.lastAsk = now; whisper(w.name, "loc?", "asked where you are"); }
        }
        if (mc.world != null && mc.world.getTime() % 40 == 0) saveIfDirty();
    }

    // ------------------------------------------------------------------ actions from the phone UI

    public static void send(String type, String a, String b) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!synced || mc.getNetworkHandler() == null) {
            toast("error", "No signal", "Join a world or server first.");
            return;
        }
        switch (type) {
            case "friend_add" -> addFriend(a.trim());
            case "friend_accept" -> {
                Person p = remove(requests, UUID.fromString(a));
                if (p != null) {
                    becomeFriends(p.uuid(), p.name());
                    whisper(p.name(), "friendok", "accepted your friend request");
                }
            }
            case "friend_deny" -> {
                Person p = remove(requests, UUID.fromString(a));
                if (p != null && isOnline(p.uuid())) whisper(p.name(), "friendno", "declined your friend request");
            }
            case "friend_remove" -> {
                Friend f = friend(UUID.fromString(a));
                if (f != null) {
                    friends.remove(f);
                    if (f.online) whisper(f.name, "unfriend", "removed you from their friends");
                    dirty = true;
                }
            }
            case "msg" -> {
                Friend f = friend(UUID.fromString(a));
                String text = clean(b);
                if (f == null || text.isEmpty()) return;
                if (!f.online) {
                    f.queued.add(text);
                    addMsg(f, new Msg(true, text, System.currentTimeMillis()));
                    dirty = true;
                    toast("info", "Waiting", f.name + " is offline. Your text is sent when they join.");
                    return;
                }
                int max = 256 - ("msg " + f.name + " [Phone] ").length();
                for (int i = 0; i < text.length(); i += max) {
                    String part = text.substring(i, Math.min(text.length(), i + max));
                    whisperRaw(f.name, "[Phone] " + part);
                    addMsg(f, new Msg(true, part, System.currentTimeMillis()));
                }
            }
            case "call" -> {
                Friend f = friend(UUID.fromString(a));
                if (f == null) return;
                if (!f.online) { toast("error", "Phone", f.name + " is offline."); return; }
                if (call != null) { toast("error", "Phone", "You're already in a call."); return; }
                call = newCall("OUTGOING", f.uuid, f.name);
                whisper(f.name, "call", "is calling you on Pocket Phone");
            }
            case "call_accept" -> {
                if (call == null || !"INCOMING".equals(call.state)) return;
                whisper(call.name, "accept", "answered the call");
                for (String n : call.others.values()) whisper(n, "gjoin", "joined the group call");
                call.state = "ACTIVE";
                call.startedLocal = System.currentTimeMillis();
                ding(1.6f);
            }
            case "call_decline" -> {
                if (call == null) return;
                whisper(call.name, "decline", "declined the call");
                call = null;
            }
            case "call_end" -> {
                if (call == null) return;
                for (String n : call.members().values()) whisper(n, "end", "left the call");
                call = null;
            }
            case "call_add" -> {
                Friend f = friend(UUID.fromString(a));
                if (call == null || !"ACTIVE".equals(call.state) || f == null) return;
                if (!f.online) { toast("error", "Phone", f.name + " is offline."); return; }
                if (call.has(f.uuid)) return;
                if (call.size() + call.inviting.size() + 1 >= MAX_CALL) { toast("error", "Phone", "Group calls fit " + MAX_CALL + " people."); return; }
                StringBuilder list = new StringBuilder();
                for (Map.Entry<UUID, String> m : call.members().entrySet()) {
                    if (list.length() > 0) list.append(',');
                    list.append(m.getKey()).append(':').append(m.getValue());
                }
                call.inviting.put(f.uuid, System.currentTimeMillis());
                whisperRaw(f.name, TAG + "*gcall] " + list);
                toast("call", "Group call", "Calling " + f.name + "…");
            }
            case "profile" -> {
                Friend f = friend(UUID.fromString(a));
                if (f != null && f.online) whisper(f.name, "prof?", "looked at your phone profile");
            }
            case "locate" -> {
                Friend f = friend(UUID.fromString(a));
                if (f == null) return;
                if (!f.online) { toast("error", "Location", f.name + " is offline."); return; }
                Waypoint w = waypoints.computeIfAbsent(f.uuid, k -> new Waypoint());
                w.uuid = f.uuid;
                w.name = f.name;
                w.started = System.currentTimeMillis();
                w.lastAsk = w.started;
                whisper(f.name, "loc?", "asked where you are");
                toast("location", "Location", "Asked " + f.name + " to share their location.");
            }
            case "unlocate" -> waypoints.remove(UUID.fromString(a));
            case "like" -> {
                long id = Long.parseLong(a);
                for (Post p : posts) if (p.id == id) { p.liked = !p.liked; p.likes = p.liked ? 1 : 0; }
                saveGallery();
            }
            case "post_delete" -> {
                long id = Long.parseLong(a);
                posts.removeIf(p -> p.id == id);
                try { Files.deleteIfExists(photoDir().resolve(id + ".png")); } catch (IOException ignored) {}
                PhotoTex t = photos.remove(id);
                if (t != null) mc.getTextureManager().destroyTexture(t.id());
                saveGallery();
            }
            default -> {}
        }
    }

    public static void send(String type, String a) { send(type, a, ""); }

    /** We already sent them a request, or they sent us one. */
    public static boolean isRequested(UUID id) {
        return find(requests, id) != null || find(outgoing, id) != null;
    }

    public static boolean serverHasPhone() {
        return synced && MinecraftClient.getInstance().getNetworkHandler() != null;
    }

    /** Saves a photo into the phone's gallery. */
    public static boolean uploadPhoto(byte[] png, String caption) {
        try {
            Files.createDirectories(photoDir());
            long id = System.currentTimeMillis();
            Files.write(photoDir().resolve(id + ".png"), png);
            Post p = new Post();
            p.id = id;
            p.author = me;
            MinecraftClient mc = MinecraftClient.getInstance();
            p.name = mc.player != null ? mc.player.getName().getString() : "Me";
            p.caption = clean(caption);
            p.time = id;
            p.mine = true;
            posts.add(0, p);
            saveGallery();
            toast("info", "Photos", "Saved to your gallery.");
            return true;
        } catch (IOException e) {
            PocketPhone.LOG.warn("Couldn't save photo", e);
            return false;
        }
    }

    private static void addFriend(String name) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (name.isEmpty()) return;
        PlayerListEntry e = findOnline(name);
        if (e == null) {
            if (!name.matches("[A-Za-z0-9_]{3,16}")) { toast("error", "Friends", "'" + name + "' isn't a Minecraft name."); return; }
            for (Friend f : friends) if (f.name.equalsIgnoreCase(name)) { toast("info", "Friends", f.name + " is already your friend."); return; }
            if (waitingAdds.stream().noneMatch(w -> w.equalsIgnoreCase(name))) waitingAdds.add(name);
            dirty = true;
            toast("info", "Friends", name + " is offline. The request is sent as soon as they join.");
            return;
        }
        UUID u = e.getProfile() == null ? null : profileId(e);
        String n = profileName(e);
        if (u == null || n == null) return;
        if (u.equals(me)) { toast("error", "Friends", "You can't add yourself."); return; }
        if (friend(u) != null) { toast("info", "Friends", n + " is already your friend."); return; }
        if (remove(requests, u) != null) {
            becomeFriends(u, n);
            whisper(n, "friendok", "accepted your friend request");
            return;
        }
        if (find(outgoing, u) == null) outgoing.add(new Person(u, n));
        dirty = true;
        whisper(n, "friend", "wants to be your friend on Pocket Phone");
        toast("info", "Friends", "Friend request sent to " + n + ".");
    }

    // ------------------------------------------------------------------ incoming whispers

    /** Called for every chat and system message. Returns false to hide it from chat. */
    public static boolean onChatMessage(Text message) {
        // the Builder's /setblock replies would flood the chat
        if (Builder.busyWithCommands() && message.getContent() instanceof TranslatableTextContent bt && bt.getKey().startsWith("commands.setblock.")) return false;
        if (!synced) return true;
        String full = message.getString();
        int idx = full.indexOf(TAG);
        if (idx < 0) return true;

        String sender = null, body = null;
        if (message.getContent() instanceof TranslatableTextContent t) {
            Object[] args = t.getArgs();
            if (t.getKey().equals("commands.message.display.outgoing")) return false;
            if (t.getKey().equals("commands.message.display.incoming") && args.length >= 2) {
                sender = argString(args[0]);
                body = argString(args[1]);
            }
        }
        if (body == null) {
            body = full.substring(idx).trim();
            if (recentlySent.remove(body) != null) return false; // our own whisper echoed back (plugin format)
            sender = guessSender(full.substring(0, idx));
            if (sender == null) return true;
        }
        Matcher m = BODY.matcher(body.trim());
        if (!m.matches()) return true;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && sender.equalsIgnoreCase(mc.player.getName().getString())) return false;
        PlayerListEntry e = findOnline(sender);
        if (e == null || profileId(e) == null) return true;
        handle(profileId(e), profileName(e), m.group(1), m.group(2));
        return false;
    }

    private static void handle(UUID from, String name, String code, String text) {
        if (from.equals(me)) return;
        if (code == null) {
            Friend f = friend(from);
            if (f == null) {
                f = becomeFriends(from, name);
                remove(requests, from);
            }
            addMsg(f, new Msg(false, text, System.currentTimeMillis()));
            toast("msg", name, text);
            return;
        }
        Suggestions.sawPhone(from);
        switch (code) {
            case "friend" -> {
                if (friend(from) != null || remove(outgoing, from) != null) {
                    becomeFriends(from, name);
                    whisper(name, "friendok", "accepted your friend request");
                } else if (find(requests, from) == null) {
                    requests.add(new Person(from, name));
                    dirty = true;
                    toast("friend", "Friend request", name + " wants to be friends.");
                }
            }
            case "friendok" -> {
                boolean wasFriend = friend(from) != null;
                remove(outgoing, from);
                becomeFriends(from, name);
                if (!wasFriend) toast("friend", "Friends", "You and " + name + " are now friends!");
            }
            case "friendno" -> {
                if (remove(outgoing, from) != null) toast("info", "Friends", name + " declined your request.");
            }
            case "unfriend" -> {
                Friend f = friend(from);
                if (f != null) { friends.remove(f); dirty = true; }
            }
            case "call" -> {
                if (call != null && !call.peer.equals(from)) { whisper(name, "busy", "is busy on another call"); return; }
                if (friend(from) == null) becomeFriends(from, name);
                call = newCall("INCOMING", from, name);
                lastActivity = System.currentTimeMillis();
                toast("call", "Incoming call", name + " is calling you");
            }
            case "gcall" -> {
                if (call != null) { whisper(name, "busy", "is busy on another call"); return; }
                if (friend(from) == null) becomeFriends(from, name);
                call = newCall("INCOMING", from, name);
                for (String part : text.trim().split(",")) {
                    int c = part.indexOf(':');
                    if (c <= 0) continue;
                    try {
                        UUID u = UUID.fromString(part.substring(0, c));
                        if (!u.equals(me) && !u.equals(from) && call.others.size() < MAX_CALL - 2) call.others.put(u, part.substring(c + 1));
                    } catch (IllegalArgumentException ignored) {}
                }
                lastActivity = System.currentTimeMillis();
                toast("call", "Group call", name + " is adding you to a call" + (call.others.isEmpty() ? "" : " with " + String.join(", ", call.others.values())));
            }
            case "gjoin" -> {
                if (call == null || !"ACTIVE".equals(call.state) || call.has(from) || call.size() >= MAX_CALL) return;
                call.others.put(from, name);
                call.inviting.remove(from);
                toast("call", "Group call", name + " joined the call.");
                ding(1.6f);
            }
            case "accept" -> {
                if (call != null && "ACTIVE".equals(call.state) && call.inviting.remove(from) != null) {
                    if (!call.has(from)) call.others.put(from, name);
                    toast("call", "Group call", name + " joined the call.");
                    ding(1.6f);
                    VoiceCall.forward(name);
                    return;
                }
                if (call != null && call.peer.equals(from) && "OUTGOING".equals(call.state)) {
                    call.state = "ACTIVE";
                    call.startedLocal = System.currentTimeMillis();
                    ding(1.6f);
                    VoiceCall.host(from);
                }
            }
            case "voice" -> {
                if (call == null || !call.has(from) || !"ACTIVE".equals(call.state)) return;
                String[] p = text.trim().split("\\s+");
                if (p.length >= 2) VoiceCall.join(from, p[0], p[1]);
            }
            case "vc" -> BuiltinVoice.onOffer(from, name, text);
            case "cos", "cos?", "emote" -> Cosmetics.onWhisper(from, name, code, text);
            case "fof?" -> Suggestions.onAsk(from, name);
            case "fof" -> Suggestions.onList(from, name, text);
            case "home" -> { if (friend(from) != null) Places.onShared(name, text, "shared"); }
            case "died" -> { if (friend(from) != null) Places.onFriendDied(name, text); }
            case "ginv", "g", "gleave", "gplace" -> Groups.onWhisper(from, name, code, text);
            case "claim" -> MapExtras.onClaim(from, name, text);
            case "tikic" -> TikiSocial.onComment(from, name, text);
            case "story", "story?" -> Stories.onWhisper(from, name, code, text);
            case "trade", "tradeok", "tradedel" -> Trades.onWhisper(from, name, code, text);
            case "cam" -> {
                if (call == null || !call.peer.equals(from) || !"ACTIVE".equals(call.state)) return;
                String[] p = text.trim().split("\\s+");
                if (p.length < 5) return;
                try {
                    BehindView.setPeer(from, new BehindView.Cam(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]),
                            Float.parseFloat(p[3]), p[4], System.currentTimeMillis()));
                } catch (NumberFormatException ignored) {}
            }
            case "tiki" -> { if (friend(from) != null) WebClips.onAnnounce(from, name, text); }
            case "tiki?" -> { if (friend(from) != null) WebClips.onAsk(name); }
            case "tikidel" -> WebClips.onDelete(from, text);
            case "prof?" -> {
                if (friend(from) != null) whisperRaw(name, "[Phone*prof] " + profileString());
            }
            case "prof" -> {
                Friend f = friend(from);
                if (f == null) return;
                Map<String, String> map = new HashMap<>();
                for (String part : text.split(";")) {
                    int eq = part.indexOf('=');
                    if (eq > 0) map.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
                }
                f.profile = map;
                f.profileTime = System.currentTimeMillis();
            }
            case "loc?" -> {
                if (friend(from) == null) return;
                MinecraftClient mc = MinecraftClient.getInstance();
                if (!Settings.get().shareLocation || mc.player == null) { whisper(name, "locno", "isn't sharing their location"); return; }
                whisperRaw(name, String.format(Locale.ROOT, "[Phone*loc] %d %d %d %s", (int) Math.floor(mc.player.getX()),
                        (int) Math.floor(mc.player.getY()), (int) Math.floor(mc.player.getZ()), dimension()));
            }
            case "loc" -> {
                Waypoint w = waypoints.get(from);
                String[] p = text.trim().split("\\s+");
                if (w == null && p.length >= 3 && friend(from) != null) { MapExtras.onLocation(from, name, p); return; }
                if (w == null || p.length < 3) return;
                try {
                    boolean first = w.updated == 0;
                    w.x = Integer.parseInt(p[0]) + 0.5; w.y = Integer.parseInt(p[1]); w.z = Integer.parseInt(p[2]) + 0.5;
                    w.dim = p.length > 3 ? p[3] : "";
                    w.updated = System.currentTimeMillis();
                    if (first) toast("location", name, "is sharing their location. Look for the marker!");
                } catch (NumberFormatException ignored) {}
            }
            case "sos" -> {
                if (friend(from) == null) return;
                String[] p = text.trim().split("\\s+");
                if (p.length < 3) return;
                try {
                    Waypoint w = waypoints.computeIfAbsent(from, k -> new Waypoint());
                    w.uuid = from;
                    w.name = name;
                    w.x = Integer.parseInt(p[0]) + 0.5; w.y = Integer.parseInt(p[1]); w.z = Integer.parseInt(p[2]) + 0.5;
                    w.dim = p.length > 3 ? p[3] : "";
                    w.alert = true;
                    w.started = w.updated = w.lastAsk = System.currentTimeMillis();
                    String where = p[0] + " " + p[1] + " " + p[2] + (w.dim.isEmpty() || w.dim.equals(dimension()) ? "" : " (" + w.dim.replace('_', ' ') + ")");
                    toast("alert", "⚠ " + name + " needs help!", where);
                } catch (NumberFormatException ignored) {}
            }
            case "locno" -> {
                if (waypoints.remove(from) != null) toast("location", "Location", name + " isn't sharing their location.");
            }
            case "decline", "busy" -> {
                if (call != null && call.inviting.remove(from) != null) {
                    toast("call", "Group call", name + ("busy".equals(code) ? " is busy." : " declined."));
                    return;
                }
                if (call != null && call.peer.equals(from)) endCall("busy".equals(code) ? "is busy" : "declined", true);
            }
            case "end" -> {
                if (call == null || !call.has(from)) return;
                if ("ACTIVE".equals(call.state) && !call.others.isEmpty()) memberLeft(from, "left");
                else endCall("hung up", true);
            }
            default -> {}
        }
    }

    private static String guessSender(String prefix) {
        ClientPlayNetworkHandler nh = MinecraftClient.getInstance().getNetworkHandler();
        if (nh == null) return null;
        String best = null;
        int bestIdx = Integer.MAX_VALUE;
        String lower = prefix.toLowerCase(Locale.ROOT);
        String myName = MinecraftClient.getInstance().player == null ? "" : MinecraftClient.getInstance().player.getName().getString();
        for (PlayerListEntry e : nh.getPlayerList()) {
            String n = profileName(e);
            if (n == null || n.equalsIgnoreCase(myName)) continue;
            Matcher m = Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(n.toLowerCase(Locale.ROOT)) + "(?![A-Za-z0-9_])").matcher(lower);
            if (m.find() && (m.start() < bestIdx || (m.start() == bestIdx && n.length() > best.length()))) {
                best = n;
                bestIdx = m.start();
            }
        }
        if (best == null && lower.contains(myName.toLowerCase(Locale.ROOT))) return myName;
        return best;
    }

    private static String argString(Object o) {
        if (o instanceof Text t) return t.getString();
        return String.valueOf(o);
    }

    // ------------------------------------------------------------------ helpers

    private static void whisper(String name, String code, String human) {
        whisperRaw(name, "[Phone*" + code + "] " + human);
    }

    /** Sends a raw phone whisper (used by other parts of the phone). */
    static void whisperTo(String name, String body) {
        whisperRaw(name, body);
    }

    private static void whisperRaw(String name, String body) {
        ClientPlayNetworkHandler nh = MinecraftClient.getInstance().getNetworkHandler();
        if (nh == null) return;
        recentlySent.put(body.trim(), System.currentTimeMillis());
        nh.sendChatCommand("msg " + name + " " + body);
    }

    private static Call newCall(String state, UUID peer, String name) {
        Call c = new Call();
        c.state = state;
        c.peer = peer;
        c.name = name;
        c.startedLocal = System.currentTimeMillis();
        return c;
    }

    /** Someone left a group call; the call goes on with the rest. */
    private static void memberLeft(UUID who, String why) {
        if (call == null) return;
        String n;
        if (who.equals(call.peer)) {
            if (call.others.isEmpty()) { endCall(why, true); return; }
            n = call.name;
            Map.Entry<UUID, String> next = call.others.entrySet().iterator().next();
            call.others.remove(next.getKey());
            call.peer = next.getKey();
            call.name = next.getValue();
        } else {
            n = call.others.remove(who);
            if (n == null) return;
        }
        toast("call_end", "Group call", n + " " + why + ".");
    }

    private static void endCall(String why, boolean byPeer) {
        if (call == null) return;
        String n = call.name;
        call = null;
        toast("call_end", "Call ended", byPeer ? n + " " + why + "." : n + ": " + why + ".");
    }

    private static long lastAlert;

    /** Alert key: sends your coordinates to every online friend. */
    public static void sendAlert() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        long now = System.currentTimeMillis();
        if (now - lastAlert < 10_000) { toast("error", "Alert", "Wait a few seconds before sending another alert."); return; }
        List<Friend> online = new ArrayList<>();
        for (Friend f : friends) if (f.online) online.add(f);
        if (online.isEmpty()) { toast("error", "Alert", friends.isEmpty() ? "Add friends first to send alerts." : "None of your friends are online."); return; }
        lastAlert = now;
        String body = String.format(Locale.ROOT, "[Phone*sos] %d %d %d %s", (int) Math.floor(mc.player.getX()),
                (int) Math.floor(mc.player.getY()), (int) Math.floor(mc.player.getZ()), dimension());
        for (Friend f : online) whisperRaw(f.name, body);
        lastActivity = now;
        toasts.add(new Toast("alert", "Alert sent", "Sent your coords to " + online.size() + (online.size() == 1 ? " friend" : " friends") + ".", now));
        PhoneHud.bump();
        ding(1.8f);
    }

    /** Loud, urgent sound for incoming alerts (plays even in do not disturb). */
    static void alarm() {
        float v = Math.max(0.4f, Settings.get().volume);
        Compat.sound(net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), 2.0f, v);
        Compat.sound(net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 1.5f, v);
        Compat.sound(net.minecraft.sound.SoundEvents.BLOCK_ANVIL_LAND, 1.6f, v * 0.35f);
    }

    /** Tells the friend on the call which voice group to join. */
    static void sendVoiceInvite(Call c, String groupAndPassword) {
        whisperRaw(c.name, TAG + "*voice] " + groupAndPassword);
    }

    private static Friend becomeFriends(UUID u, String name) {
        Friend f = friend(u);
        if (f == null) {
            f = new Friend();
            f.uuid = u;
            f.name = name;
            f.online = isOnline(u);
            friends.add(f);
        }
        remove(outgoing, u);
        remove(requests, u);
        dirty = true;
        return f;
    }

    private static void addMsg(Friend f, Msg m) {
        f.msgs.add(m);
        while (f.msgs.size() > MAX_MESSAGES) f.msgs.remove(0);
        dirty = true;
    }

    private static Person find(List<Person> list, UUID u) {
        for (Person p : list) if (p.uuid().equals(u)) return p;
        return null;
    }

    private static Person remove(List<Person> list, UUID u) {
        Person p = find(list, u);
        if (p != null) { list.remove(p); dirty = true; }
        return p;
    }

    private static boolean isOnline(UUID u) {
        ClientPlayNetworkHandler nh = MinecraftClient.getInstance().getNetworkHandler();
        return nh != null && nh.getPlayerListEntry(u) != null;
    }

    private static PlayerListEntry findOnline(String name) {
        ClientPlayNetworkHandler nh = MinecraftClient.getInstance().getNetworkHandler();
        if (nh == null) return null;
        for (PlayerListEntry e : nh.getPlayerList()) {
            String n = profileName(e);
            if (n != null && n.equalsIgnoreCase(name)) return e;
        }
        return null;
    }

    static String profileName(PlayerListEntry e) {
        return Compat.name(e.getProfile());
    }

    static UUID profileId(PlayerListEntry e) {
        return Compat.id(e.getProfile());
    }

    private static String clean(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.strip().toCharArray()) if (c >= 32 && c != 127 && c != '§') b.append(c);
        return b.toString();
    }

    /** Your shared profile, as sent to a friend who asks. Respects the privacy switches in Settings. */
    static String profileString() {
        Settings st = Settings.get();
        MinecraftClient mc = MinecraftClient.getInstance();
        StringBuilder b = new StringBuilder();
        if (!st.status.isBlank()) b.append("status=").append(kv(st.status, 40)).append(';');
        if (st.shareServer) b.append("server=").append(kv(serverName(), 40)).append(';');
        if (st.sharePlaytime) b.append("online=").append((System.currentTimeMillis() - joinTime) / 1000).append(';');
        if (st.shareCoords && mc.player != null) {
            b.append("pos=").append((int) Math.floor(mc.player.getX())).append(' ').append((int) Math.floor(mc.player.getY()))
                    .append(' ').append((int) Math.floor(mc.player.getZ())).append(';');
            b.append("dim=").append(dimension()).append(';');
        }
        if (!st.handle.isBlank()) b.append("tiki=").append(kv(st.handle, 20)).append(';');
        if (!st.badges.isBlank()) b.append("bdg=").append(st.badges.replaceAll("[^A-Za-z]", "")).append(';');
        if (!st.bio.isBlank()) b.append("bio=").append(kv(st.bio, 60)).append(';');
        String out = b.toString();
        return out.length() > 200 ? out.substring(0, 200) : out;
    }

    private static String kv(String s, int max) {
        s = clean(s).replace(';', ',').replace('=', '-');
        return s.length() > max ? s.substring(0, max) : s;
    }

    public static String serverName() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ServerInfo info = mc.getCurrentServerEntry();
        if (info != null) return info.address;
        return mc.getServer() != null ? "Singleplayer" : "Unknown";
    }

    public static String dimension() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return "overworld";
        return mc.world.getRegistryKey().getValue().getPath();
    }

    public static String channelOf(String kind) {
        return switch (kind) {
            case "msg" -> "msg";
            case "friend" -> "friend";
            case "call", "call_end" -> "call";
            case "tiki" -> "tiki";
            case "location" -> "location";
            case "alert" -> "alert";
            default -> "system";
        };
    }

    public static void toast(String kind, String title, String body) {
        lastActivity = System.currentTimeMillis();
        Settings st = Settings.get();
        Settings.Channel ch = st.channel(channelOf(kind));
        boolean quiet = st.doNotDisturb && !"error".equals(kind) && !"alert".equals(kind);
        if (ch.popup && !quiet) {
            toasts.add(new Toast(kind, title, body, System.currentTimeMillis()));
            while (toasts.size() > 4) toasts.remove(0);
            PhoneHud.bump();
        }
        if (!ch.sound || quiet) return;
        switch (kind) {
            case "msg", "tiki", "location" -> notifySound(1.2f);
            case "friend" -> notifySound(1.5f);
            case "error" -> ding(0.6f);
            case "alert" -> alarm();
            default -> {}
        }
    }

    public static void notifySound(float pitch) {
        Settings st = Settings.get();
        Compat.sound(Settings.SOUNDS.get(st.notifySound).value(), pitch, st.volume);
    }

    public static PhotoTex photo(long id) {
        PhotoTex t = photos.get(id);
        if (t != null) return t;
        if (photos.containsKey(-id - 1)) return null; // failed before
        try {
            NativeImage img = NativeImage.read(new java.io.ByteArrayInputStream(Files.readAllBytes(photoDir().resolve(id + ".png"))));
            Identifier tid = PocketPhone.id("photo/" + id);
            int w = img.getWidth(), h = img.getHeight();
            MinecraftClient.getInstance().getTextureManager().registerTexture(tid, Compat.texture(img));
            t = new PhotoTex(tid, w, h);
            photos.put(id, t);
        } catch (IOException e) {
            photos.put(-id - 1, null);
        }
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
            Files.createDirectories(baseDir());
            try (Writer w = Files.newBufferedWriter(baseDir().resolve("read.properties"))) {
                lastRead.store(w, "Pocket Phone read markers");
            }
        } catch (IOException ignored) {}
    }

    private static void loadRead() {
        if (readLoaded) return;
        readLoaded = true;
        Path f = baseDir().resolve("read.properties");
        if (Files.exists(f)) try (Reader r = Files.newBufferedReader(f)) { lastRead.load(r); } catch (IOException ignored) {}
    }

    public static void ding(float pitch) {
        Compat.sound(Settings.SOUNDS.get(1).value(), pitch, Settings.get().volume);
    }

    public static void ring() {
        Settings st = Settings.get();
        if (st.doNotDisturb || !st.channel("call").sound) return;
        if (RingtoneApp.ringCustom()) return;
        Compat.sound(Settings.SOUNDS.get(st.ringtone).value(), 1.0f, st.volume);
    }

    // ------------------------------------------------------------------ storage

    static Path baseDir() {
        return MinecraftClient.getInstance().runDirectory.toPath().resolve("config").resolve("pocketphone");
    }

    private static Path photoDir() { return baseDir().resolve("photos"); }

    private static String serverKey(MinecraftClient mc) {
        ServerInfo info = mc.getCurrentServerEntry();
        String key;
        if (info != null) key = "server-" + info.address;
        else if (mc.getServer() != null) key = "world-" + mc.getServer().getSaveProperties().getLevelName();
        else key = "unknown";
        return key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
    }

    private static Path serverFile() {
        return baseDir().resolve("chats").resolve(serverKey + "-" + me + ".json");
    }

    private static void loadServer() {
        Path file = serverFile();
        if (!Files.exists(file)) return;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement e : root.getAsJsonArray("friends")) {
                JsonObject o = e.getAsJsonObject();
                Friend f = new Friend();
                f.uuid = UUID.fromString(o.get("uuid").getAsString());
                f.name = o.get("name").getAsString();
                for (JsonElement mm : o.getAsJsonArray("messages")) {
                    JsonObject m = mm.getAsJsonObject();
                    f.msgs.add(new Msg(m.get("mine").getAsBoolean(), m.get("text").getAsString(), m.get("time").getAsLong()));
                }
                if (o.has("queued")) for (JsonElement q : o.getAsJsonArray("queued")) f.queued.add(q.getAsString());
                friends.add(f);
            }
            if (root.has("waiting")) for (JsonElement w : root.getAsJsonArray("waiting")) waitingAdds.add(w.getAsString());
            requests.addAll(people(root.getAsJsonArray("requests")));
            outgoing.addAll(people(root.getAsJsonArray("outgoing")));
        } catch (Exception e) {
            PocketPhone.LOG.warn("Couldn't read {}", file, e);
        }
    }

    private static List<Person> people(JsonArray a) {
        List<Person> out = new ArrayList<>();
        if (a != null) for (JsonElement e : a) {
            JsonObject o = e.getAsJsonObject();
            out.add(new Person(UUID.fromString(o.get("uuid").getAsString()), o.get("name").getAsString()));
        }
        return out;
    }

    private static void saveIfDirty() {
        if (!dirty || serverKey == null || me == null) return;
        dirty = false;
        JsonObject root = new JsonObject();
        JsonArray fs = new JsonArray();
        for (Friend f : friends) {
            JsonObject o = new JsonObject();
            o.addProperty("uuid", f.uuid.toString());
            o.addProperty("name", f.name);
            JsonArray ms = new JsonArray();
            for (Msg m : f.msgs) {
                JsonObject mo = new JsonObject();
                mo.addProperty("mine", m.mine());
                mo.addProperty("text", m.text());
                mo.addProperty("time", m.time());
                ms.add(mo);
            }
            o.add("messages", ms);
            JsonArray qs = new JsonArray();
            for (String q : f.queued) qs.add(q);
            o.add("queued", qs);
            fs.add(o);
        }
        root.add("friends", fs);
        root.add("requests", peopleJson(requests));
        root.add("outgoing", peopleJson(outgoing));
        JsonArray wa = new JsonArray();
        for (String w : waitingAdds) wa.add(w);
        root.add("waiting", wa);
        try {
            Files.createDirectories(serverFile().getParent());
            Files.writeString(serverFile(), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            PocketPhone.LOG.warn("Couldn't save phone chats", e);
        }
    }

    private static JsonArray peopleJson(List<Person> list) {
        JsonArray a = new JsonArray();
        for (Person p : list) {
            JsonObject o = new JsonObject();
            o.addProperty("uuid", p.uuid().toString());
            o.addProperty("name", p.name());
            a.add(o);
        }
        return a;
    }

    private static void loadGallery() {
        posts = new ArrayList<>();
        Map<Long, JsonObject> meta = new HashMap<>();
        Path metaFile = baseDir().resolve("gallery.json");
        try {
            if (Files.exists(metaFile)) {
                for (JsonElement e : JsonParser.parseString(Files.readString(metaFile)).getAsJsonArray()) {
                    JsonObject o = e.getAsJsonObject();
                    meta.put(o.get("id").getAsLong(), o);
                }
            }
            if (!Files.isDirectory(photoDir())) return;
            List<Long> ids = new ArrayList<>();
            try (var files = Files.list(photoDir())) {
                files.forEach(p -> {
                    String n = p.getFileName().toString();
                    if (n.endsWith(".png")) try { ids.add(Long.parseLong(n.substring(0, n.length() - 4))); } catch (NumberFormatException ignored) {}
                });
            }
            ids.sort(Comparator.reverseOrder());
            MinecraftClient mc = MinecraftClient.getInstance();
            for (long id : ids) {
                JsonObject o = meta.get(id);
                Post p = new Post();
                p.id = id;
                p.author = me;
                p.name = mc.player != null ? mc.player.getName().getString() : "Me";
                p.caption = o != null && o.has("caption") ? o.get("caption").getAsString() : "";
                p.liked = o != null && o.has("favorite") && o.get("favorite").getAsBoolean();
                p.likes = p.liked ? 1 : 0;
                p.time = id;
                p.mine = true;
                posts.add(p);
            }
        } catch (Exception e) {
            PocketPhone.LOG.warn("Couldn't read gallery", e);
        }
    }

    private static void saveGallery() {
        JsonArray a = new JsonArray();
        for (Post p : posts) {
            JsonObject o = new JsonObject();
            o.addProperty("id", p.id);
            o.addProperty("caption", p.caption);
            o.addProperty("favorite", p.liked);
            a.add(o);
        }
        try {
            Files.createDirectories(baseDir());
            Files.writeString(baseDir().resolve("gallery.json"), GSON.toJson(a));
        } catch (IOException ignored) {}
    }
}
