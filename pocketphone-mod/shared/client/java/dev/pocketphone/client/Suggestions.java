package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * "People you may know": players on this server you might want to add, because they're friends with your
 * friends, they have Pocket Phone too, they're near you right now, or you've spent time around them.
 */
public final class Suggestions {
    private Suggestions() {}

    public record Suggestion(UUID id, String name, String reason, double score) {}

    private static final Set<UUID> hasPhone = new HashSet<>();
    private static final Map<UUID, Long> nearMs = new HashMap<>();
    private static final Map<UUID, Set<String>> mutual = new HashMap<>();
    private static final Set<UUID> dismissed = new HashSet<>();
    private static long lastAsk;
    private static int ticks;

    public static void reset() {
        hasPhone.clear();
        nearMs.clear();
        mutual.clear();
        dismissed.clear();
        lastAsk = 0;
    }

    /** Someone sent us a phone message, so they have Pocket Phone. */
    public static void sawPhone(UUID id) {
        hasPhone.add(id);
    }

    public static void dismiss(UUID id) {
        dismissed.add(id);
    }

    public static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null || ++ticks % 20 != 0) return;
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p == mc.player) continue;
            if (Compat.phoneOut(p)) hasPhone.add(p.getUuid());
            if (p.squaredDistanceTo(mc.player) < 24 * 24) nearMs.merge(p.getUuid(), 1000L, Long::sum);
        }
    }

    /** Asks online friends who their friends are (when the Friends app is open, once a minute). */
    public static void askFriends() {
        long now = System.currentTimeMillis();
        if (!ClientPhone.synced || now - lastAsk < 60_000) return;
        lastAsk = now;
        for (ClientPhone.Friend f : ClientPhone.friends)
            if (f.online) ClientPhone.whisperTo(f.name, "[Phone*fof?] is looking for people they may know");
    }

    /** A friend asked: tell them which of our friends are online here (if we allow it). */
    public static void onAsk(UUID from, String name) {
        if (ClientPhone.friend(from) == null || !Settings.get().shareFriendList) return;
        StringBuilder sb = new StringBuilder();
        for (ClientPhone.Friend f : ClientPhone.friends) {
            if (!f.online || f.uuid.equals(from)) continue;
            if (sb.length() + f.name.length() + 1 > 190) break;
            if (sb.length() > 0) sb.append(',');
            sb.append(f.name);
        }
        if (sb.length() > 0) ClientPhone.whisperTo(name, "[Phone*fof] " + sb);
    }

    /** A friend told us their online friends. */
    public static void onList(UUID from, String fromName, String text) {
        if (ClientPhone.friend(from) == null) return;
        ClientPlayNetworkHandler nh = MinecraftClient.getInstance().getNetworkHandler();
        if (nh == null) return;
        for (String n : text.split(",")) {
            n = n.trim();
            if (n.isEmpty()) continue;
            for (PlayerListEntry e : nh.getPlayerList()) {
                if (ClientPhone.profileName(e).equalsIgnoreCase(n)) {
                    mutual.computeIfAbsent(ClientPhone.profileId(e), k -> new TreeSet<>()).add(fromName);
                    break;
                }
            }
        }
    }

    public static List<Suggestion> list() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayNetworkHandler nh = mc.getNetworkHandler();
        List<Suggestion> out = new ArrayList<>();
        if (nh == null || mc.player == null) return out;
        for (PlayerListEntry e : nh.getPlayerList()) {
            UUID id = ClientPhone.profileId(e);
            String name = ClientPhone.profileName(e);
            if (id == null || name == null || Cosmetics.isMe(id) || dismissed.contains(id)) continue;
            if (ClientPhone.friend(id) != null || ClientPhone.isRequested(id)) continue;
            double score = 0;
            List<String> why = new ArrayList<>();
            Set<String> m = mutual.get(id);
            if (m != null && !m.isEmpty()) {
                score += 10 + m.size() * 3;
                String first = m.iterator().next();
                why.add(m.size() == 1 ? "Friends with " + first : m.size() + " mutual friends");
            }
            PlayerEntity p = mc.world == null ? null : mc.world.getPlayerByUuid(id);
            if (p != null && p.squaredDistanceTo(mc.player) < 32 * 32) {
                score += 4;
                why.add("Near you · " + (int) Math.sqrt(p.squaredDistanceTo(mc.player)) + "m");
            }
            long near = nearMs.getOrDefault(id, 0L);
            if (near >= 60_000) {
                score += Math.min(6, near / 60_000.0);
                if (p == null || p.squaredDistanceTo(mc.player) >= 32 * 32) why.add("Played near you " + (near / 60_000) + " min");
            }
            if (hasPhone.contains(id)) {
                score += 5;
                why.add("Has Pocket Phone");
            }
            if (score <= 0) continue;
            out.add(new Suggestion(id, name, String.join(" · ", why), score));
        }
        out.sort(Comparator.comparingDouble((Suggestion s) -> -s.score()).thenComparing(s -> s.name().toLowerCase(Locale.ROOT)));
        return out.size() > 6 ? out.subList(0, 6) : out;
    }
}
