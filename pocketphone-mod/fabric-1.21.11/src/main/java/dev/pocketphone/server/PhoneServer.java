package dev.pocketphone.server;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.net.Payloads;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.*;

/** Server side of the phone: friends, messages, calls and the photo feed. */
public final class PhoneServer {
    private PhoneServer() {}

    private static final long RING_TIMEOUT_MS = 30_000;

    private enum CallState { OUTGOING, INCOMING, ACTIVE }

    private record Call(UUID peer, CallState state, long since) {}

    private static final class Upload {
        final byte[][] parts;
        int received;
        Upload(int total) { parts = new byte[total][]; }
    }

    private static final Map<UUID, Call> calls = new HashMap<>();
    private static final Map<UUID, Map<Integer, Upload>> uploads = new HashMap<>();
    private static final Map<UUID, Long> lastPost = new HashMap<>();

    private static MinecraftServer srv(ServerPlayerEntity p) {
        return p.getEntityWorld().getServer();
    }

    public static void init() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            PhoneData.unload();
            calls.clear();
            uploads.clear();
        });
        ServerPlayNetworking.registerGlobalReceiver(Payloads.Action.ID, (payload, ctx) -> {
            try {
                handle(ctx.player(), payload);
            } catch (Exception e) {
                PocketPhone.LOG.warn("Bad phone action {} from {}", payload.type(), ctx.player().getName().getString(), e);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(Payloads.PhotoChunk.ID, (payload, ctx) -> onChunk(ctx.player(), payload));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity p = handler.getPlayer();
            PhoneData d = PhoneData.get(server);
            d.names.put(p.getUuid(), p.getName().getString());
            d.markDirty();
            sync(p);
            syncFriendsOf(server, p.getUuid());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID me = handler.getPlayer().getUuid();
            endCall(server, me, "went offline");
            uploads.remove(me);
            // Others see this player go offline once the player list updates.
            server.execute(() -> syncFriendsOf(server, me));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % 20 != 0) return;
            if (server.getTicks() % 100 == 0) PhoneData.get(server).saveIfDirty();
            long now = System.currentTimeMillis();
            for (Map.Entry<UUID, Call> e : new ArrayList<>(calls.entrySet())) {
                Call c = e.getValue();
                if (c.state() == CallState.OUTGOING && now - c.since() > RING_TIMEOUT_MS) {
                    endCall(server, e.getKey(), "didn't answer");
                }
            }
        });
    }

    // ------------------------------------------------------------------ actions

    private static void handle(ServerPlayerEntity p, Payloads.Action a) {
        MinecraftServer server = srv(p);
        if (server == null) return;
        PhoneData d = PhoneData.get(server);
        UUID me = p.getUuid();
        switch (a.type()) {
            case "friend_add" -> addFriend(server, p, a.a().trim());
            case "friend_accept" -> {
                UUID other = UUID.fromString(a.a());
                if (d.requestsTo(me).remove(other)) makeFriends(server, me, other);
            }
            case "friend_deny" -> {
                d.requestsTo(me).remove(UUID.fromString(a.a()));
                d.markDirty();
                sync(p);
            }
            case "friend_remove" -> {
                UUID other = UUID.fromString(a.a());
                d.friendsOf(me).remove(other);
                d.friendsOf(other).remove(me);
                d.markDirty();
                sync(p);
                syncIfOnline(server, other);
            }
            case "msg" -> {
                UUID other = UUID.fromString(a.a());
                String text = a.b().strip();
                if (text.isEmpty()) return;
                if (text.length() > 256) text = text.substring(0, 256);
                if (!d.friendsOf(me).contains(other)) { notice(p, "error", "Messages", "You can only text friends."); return; }
                List<PhoneData.Msg> chat = d.chat(me, other);
                chat.add(new PhoneData.Msg(me, text, System.currentTimeMillis()));
                while (chat.size() > PhoneData.MAX_MESSAGES_PER_CHAT) chat.remove(0);
                d.markDirty();
                sync(p);
                ServerPlayerEntity target = server.getPlayerManager().getPlayer(other);
                if (target != null) {
                    sync(target);
                    notice(target, "msg", p.getName().getString(), text);
                }
            }
            case "call" -> startCall(server, p, UUID.fromString(a.a()));
            case "call_accept" -> {
                Call c = calls.get(me);
                if (c == null || c.state() != CallState.INCOMING) return;
                long now = System.currentTimeMillis();
                calls.put(me, new Call(c.peer(), CallState.ACTIVE, now));
                calls.put(c.peer(), new Call(me, CallState.ACTIVE, now));
                sync(p);
                syncIfOnline(server, c.peer());
            }
            case "call_decline" -> endCall(server, me, "declined");
            case "call_end" -> endCall(server, me, "hung up");
            case "photo_req" -> {
                long id = Long.parseLong(a.a());
                for (PhoneData.Post post : d.posts) {
                    if (post.id == id) { ServerPlayNetworking.send(p, new Payloads.Photo(id, post.image)); break; }
                }
            }
            case "like" -> {
                long id = Long.parseLong(a.a());
                for (PhoneData.Post post : d.posts) {
                    if (post.id == id) {
                        if (!post.likes.remove(me)) post.likes.add(me);
                        d.markDirty();
                        syncAll(server);
                        break;
                    }
                }
            }
            case "post_delete" -> {
                long id = Long.parseLong(a.a());
                boolean op = server.getPlayerManager().isOperator(new net.minecraft.server.PlayerConfigEntry(p.getGameProfile()));
                if (d.posts.removeIf(post -> post.id == id && (post.author.equals(me) || op))) {
                    d.deletePhoto(id);
                    d.markDirty();
                    syncAll(server);
                }
            }
            case "sync" -> sync(p);
            default -> {}
        }
    }

    private static void addFriend(MinecraftServer server, ServerPlayerEntity p, String name) {
        PhoneData d = PhoneData.get(server);
        UUID me = p.getUuid();
        UUID target = null;
        ServerPlayerEntity online = server.getPlayerManager().getPlayer(name);
        if (online != null) target = online.getUuid();
        else for (Map.Entry<UUID, String> e : d.names.entrySet()) if (e.getValue().equalsIgnoreCase(name)) target = e.getKey();
        if (target == null) { notice(p, "error", "Friends", "No player called '" + name + "' has joined this server."); return; }
        if (target.equals(me)) { notice(p, "error", "Friends", "You can't add yourself."); return; }
        if (d.friendsOf(me).contains(target)) { notice(p, "info", "Friends", d.name(target) + " is already your friend."); return; }
        if (d.requestsTo(me).remove(target)) { makeFriends(server, me, target); return; }
        d.requestsTo(target).add(me);
        d.markDirty();
        notice(p, "info", "Friends", "Friend request sent to " + d.name(target) + ".");
        sync(p);
        ServerPlayerEntity t = server.getPlayerManager().getPlayer(target);
        if (t != null) {
            sync(t);
            notice(t, "friend", "Friend request", p.getName().getString() + " wants to be friends.");
        }
    }

    private static void makeFriends(MinecraftServer server, UUID a, UUID b) {
        PhoneData d = PhoneData.get(server);
        d.friendsOf(a).add(b);
        d.friendsOf(b).add(a);
        d.requestsTo(a).remove(b);
        d.requestsTo(b).remove(a);
        d.markDirty();
        for (UUID[] pair : new UUID[][]{{a, b}, {b, a}}) {
            ServerPlayerEntity pl = server.getPlayerManager().getPlayer(pair[0]);
            if (pl != null) {
                sync(pl);
                notice(pl, "friend", "Friends", "You and " + d.name(pair[1]) + " are now friends!");
            }
        }
    }

    private static void startCall(MinecraftServer server, ServerPlayerEntity p, UUID other) {
        PhoneData d = PhoneData.get(server);
        UUID me = p.getUuid();
        if (!d.friendsOf(me).contains(other)) { notice(p, "error", "Phone", "You can only call friends."); return; }
        ServerPlayerEntity t = server.getPlayerManager().getPlayer(other);
        if (t == null) { notice(p, "error", "Phone", d.name(other) + " is offline."); return; }
        if (calls.containsKey(me)) { notice(p, "error", "Phone", "You're already in a call."); return; }
        if (calls.containsKey(other)) { notice(p, "error", "Phone", d.name(other) + " is busy."); return; }
        long now = System.currentTimeMillis();
        calls.put(me, new Call(other, CallState.OUTGOING, now));
        calls.put(other, new Call(me, CallState.INCOMING, now));
        sync(p);
        sync(t);
        notice(t, "call", "Incoming call", p.getName().getString() + " is calling you");
    }

    private static void endCall(MinecraftServer server, UUID me, String why) {
        Call c = calls.remove(me);
        if (c == null) return;
        calls.remove(c.peer());
        PhoneData d = PhoneData.get(server);
        ServerPlayerEntity a = server.getPlayerManager().getPlayer(me);
        ServerPlayerEntity b = server.getPlayerManager().getPlayer(c.peer());
        if (a != null) sync(a);
        if (b != null) {
            sync(b);
            notice(b, "call_end", "Call ended", d.name(me) + " " + why + ".");
        }
    }

    // ------------------------------------------------------------------ photos

    private static void onChunk(ServerPlayerEntity p, Payloads.PhotoChunk c) {
        if (c.total() < 1 || c.total() > Payloads.PhotoChunk.MAX_CHUNKS || c.index() < 0 || c.index() >= c.total()) return;
        Map<Integer, Upload> mine = uploads.computeIfAbsent(p.getUuid(), k -> new HashMap<>());
        if (mine.size() > 3 && !mine.containsKey(c.uploadId())) mine.clear();
        Upload up = mine.computeIfAbsent(c.uploadId(), k -> new Upload(c.total()));
        if (up.parts.length != c.total() || up.parts[c.index()] != null) return;
        up.parts[c.index()] = c.data();
        if (++up.received < c.total()) return;
        mine.remove(c.uploadId());

        MinecraftServer server = srv(p);
        if (server == null) return;
        long now = System.currentTimeMillis();
        Long last = lastPost.get(p.getUuid());
        if (last != null && now - last < 10_000) { notice(p, "error", "Photos", "Wait a few seconds before posting again."); return; }

        int size = 0;
        for (byte[] part : up.parts) size += part.length;
        byte[] img = new byte[size];
        int off = 0;
        for (byte[] part : up.parts) { System.arraycopy(part, 0, img, off, part.length); off += part.length; }
        if (size < 8 || (img[0] & 0xFF) != 0x89 || img[1] != 'P' || img[2] != 'N' || img[3] != 'G') return;

        PhoneData d = PhoneData.get(server);
        PhoneData.Post post = new PhoneData.Post();
        post.id = d.nextPostId++;
        post.author = p.getUuid();
        post.caption = c.caption().strip();
        post.time = now;
        post.image = img;
        d.posts.add(post);
        d.savePhoto(post);
        while (d.posts.size() > PhoneData.MAX_POSTS) d.deletePhoto(d.posts.remove(0).id);
        d.markDirty();
        lastPost.put(p.getUuid(), now);
        syncAll(server);
        notice(p, "info", "Photos", "Your photo was posted!");
        for (UUID f : d.friendsOf(p.getUuid())) {
            ServerPlayerEntity fp = server.getPlayerManager().getPlayer(f);
            if (fp != null) notice(fp, "post", p.getName().getString(), "posted a new photo");
        }
    }

    // ------------------------------------------------------------------ sync

    private static void notice(ServerPlayerEntity p, String kind, String title, String body) {
        ServerPlayNetworking.send(p, new Payloads.Notice(kind, title, body));
    }

    private static void syncIfOnline(MinecraftServer server, UUID u) {
        ServerPlayerEntity p = server.getPlayerManager().getPlayer(u);
        if (p != null) sync(p);
    }

    private static void syncFriendsOf(MinecraftServer server, UUID u) {
        for (UUID f : PhoneData.get(server).friendsOf(u)) syncIfOnline(server, f);
    }

    private static void syncAll(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) sync(p);
    }

    /** Sends the player everything their phone needs to show. */
    public static void sync(ServerPlayerEntity p) {
        MinecraftServer server = srv(p);
        if (server == null) return;
        PhoneData d = PhoneData.get(server);
        UUID me = p.getUuid();
        JsonObject n = new JsonObject();
        n.addProperty("me", me.toString());

        JsonArray friends = new JsonArray();
        for (UUID f : d.friendsOf(me)) {
            JsonObject c = new JsonObject();
            c.addProperty("u", f.toString());
            c.addProperty("n", d.name(f));
            c.addProperty("on", server.getPlayerManager().getPlayer(f) != null);
            JsonArray msgs = new JsonArray();
            List<PhoneData.Msg> chat = d.chats.getOrDefault(PhoneData.chatKey(me, f), List.of());
            for (int i = Math.max(0, chat.size() - 60); i < chat.size(); i++) {
                PhoneData.Msg m = chat.get(i);
                JsonObject mc = new JsonObject();
                mc.addProperty("mine", m.from().equals(me));
                mc.addProperty("t", m.text());
                mc.addProperty("at", m.time());
                msgs.add(mc);
            }
            c.add("msgs", msgs);
            friends.add(c);
        }
        n.add("friends", friends);

        JsonArray incoming = new JsonArray();
        for (UUID r : d.requestsTo(me)) incoming.add(person(r, d.name(r)));
        n.add("requests", incoming);

        JsonArray outgoing = new JsonArray();
        d.requests.forEach((target, from) -> {
            if (from.contains(me)) outgoing.add(person(target, d.name(target)));
        });
        n.add("outgoing", outgoing);

        JsonArray posts = new JsonArray();
        for (int i = d.posts.size() - 1; i >= 0; i--) {
            PhoneData.Post post = d.posts.get(i);
            JsonObject c = new JsonObject();
            c.addProperty("id", post.id);
            c.addProperty("a", post.author.toString());
            c.addProperty("n", d.name(post.author));
            c.addProperty("c", post.caption);
            c.addProperty("at", post.time);
            c.addProperty("likes", post.likes.size());
            c.addProperty("liked", post.likes.contains(me));
            c.addProperty("mine", post.author.equals(me));
            posts.add(c);
        }
        n.add("posts", posts);

        Call call = calls.get(me);
        if (call != null) {
            JsonObject c = new JsonObject();
            c.addProperty("state", call.state().name());
            c.addProperty("peer", call.peer().toString());
            c.addProperty("n", d.name(call.peer()));
            c.addProperty("elapsed", System.currentTimeMillis() - call.since());
            n.add("call", c);
        }
        ServerPlayNetworking.send(p, new Payloads.State(n.toString()));
    }

    private static JsonObject person(UUID u, String name) {
        JsonObject c = new JsonObject();
        c.addProperty("u", u.toString());
        c.addProperty("n", name);
        return c;
    }
}
