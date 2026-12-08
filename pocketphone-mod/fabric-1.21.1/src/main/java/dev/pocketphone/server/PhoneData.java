package dev.pocketphone.server;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

import java.util.*;

/** Everything the phone remembers, saved with the world (data/pocketphone.dat). */
public class PhoneData extends PersistentState {
    public static final int MAX_MESSAGES_PER_CHAT = 100;
    public static final int MAX_POSTS = 30;

    public record Msg(UUID from, String text, long time) {}

    public static class Post {
        public long id;
        public UUID author;
        public String caption;
        public long time;
        public byte[] image;
        public final Set<UUID> likes = new HashSet<>();
    }

    public final Map<UUID, String> names = new HashMap<>();
    public final Map<UUID, Set<UUID>> friends = new HashMap<>();
    /** target -> players who sent target a friend request */
    public final Map<UUID, Set<UUID>> requests = new HashMap<>();
    public final Map<String, List<Msg>> chats = new HashMap<>();
    public final List<Post> posts = new ArrayList<>();
    public long nextPostId = 1;

    private static final Type<PhoneData> TYPE = new Type<>(PhoneData::new, PhoneData::fromNbt, null);

    public static PhoneData get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "pocketphone");
    }

    public static String chatKey(UUID a, UUID b) {
        return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
    }

    public Set<UUID> friendsOf(UUID u) { return friends.computeIfAbsent(u, k -> new LinkedHashSet<>()); }
    public Set<UUID> requestsTo(UUID u) { return requests.computeIfAbsent(u, k -> new LinkedHashSet<>()); }
    public List<Msg> chat(UUID a, UUID b) { return chats.computeIfAbsent(chatKey(a, b), k -> new ArrayList<>()); }
    public String name(UUID u) { return names.getOrDefault(u, "Unknown"); }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        NbtList n = new NbtList();
        names.forEach((u, s) -> { NbtCompound c = new NbtCompound(); c.putUuid("u", u); c.putString("n", s); n.add(c); });
        nbt.put("names", n);
        nbt.put("friends", writeSetMap(friends));
        nbt.put("requests", writeSetMap(requests));
        NbtList cl = new NbtList();
        chats.forEach((k, list) -> {
            NbtCompound c = new NbtCompound();
            c.putString("k", k);
            NbtList ml = new NbtList();
            for (Msg m : list) {
                NbtCompound mc = new NbtCompound();
                mc.putUuid("f", m.from()); mc.putString("t", m.text()); mc.putLong("at", m.time());
                ml.add(mc);
            }
            c.put("m", ml);
            cl.add(c);
        });
        nbt.put("chats", cl);
        NbtList pl = new NbtList();
        for (Post p : posts) {
            NbtCompound c = new NbtCompound();
            c.putLong("id", p.id); c.putUuid("a", p.author); c.putString("c", p.caption);
            c.putLong("at", p.time); c.putByteArray("img", p.image);
            NbtList likes = new NbtList();
            for (UUID u : p.likes) likes.add(NbtHelper.fromUuid(u));
            c.put("likes", likes);
            pl.add(c);
        }
        nbt.put("posts", pl);
        nbt.putLong("nextPost", nextPostId);
        return nbt;
    }

    public static PhoneData fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        PhoneData d = new PhoneData();
        for (NbtElement e : nbt.getList("names", NbtElement.COMPOUND_TYPE)) {
            NbtCompound c = (NbtCompound) e;
            d.names.put(c.getUuid("u"), c.getString("n"));
        }
        readSetMap(nbt.getList("friends", NbtElement.COMPOUND_TYPE), d.friends);
        readSetMap(nbt.getList("requests", NbtElement.COMPOUND_TYPE), d.requests);
        for (NbtElement e : nbt.getList("chats", NbtElement.COMPOUND_TYPE)) {
            NbtCompound c = (NbtCompound) e;
            List<Msg> list = new ArrayList<>();
            for (NbtElement me : c.getList("m", NbtElement.COMPOUND_TYPE)) {
                NbtCompound mc = (NbtCompound) me;
                list.add(new Msg(mc.getUuid("f"), mc.getString("t"), mc.getLong("at")));
            }
            d.chats.put(c.getString("k"), list);
        }
        for (NbtElement e : nbt.getList("posts", NbtElement.COMPOUND_TYPE)) {
            NbtCompound c = (NbtCompound) e;
            Post p = new Post();
            p.id = c.getLong("id"); p.author = c.getUuid("a"); p.caption = c.getString("c");
            p.time = c.getLong("at"); p.image = c.getByteArray("img");
            for (NbtElement le : c.getList("likes", NbtElement.INT_ARRAY_TYPE)) p.likes.add(NbtHelper.toUuid(le));
            d.posts.add(p);
        }
        d.nextPostId = Math.max(1, nbt.getLong("nextPost"));
        return d;
    }

    private static NbtList writeSetMap(Map<UUID, Set<UUID>> map) {
        NbtList list = new NbtList();
        map.forEach((u, set) -> {
            if (set.isEmpty()) return;
            NbtCompound c = new NbtCompound();
            c.putUuid("u", u);
            NbtList s = new NbtList();
            for (UUID v : set) s.add(NbtHelper.fromUuid(v));
            c.put("s", s);
            list.add(c);
        });
        return list;
    }

    private static void readSetMap(NbtList list, Map<UUID, Set<UUID>> out) {
        for (NbtElement e : list) {
            NbtCompound c = (NbtCompound) e;
            Set<UUID> set = new LinkedHashSet<>();
            for (NbtElement v : c.getList("s", NbtElement.INT_ARRAY_TYPE)) set.add(NbtHelper.toUuid(v));
            out.put(c.getUuid("u"), set);
        }
    }
}
