package dev.pocketphone.client;

import dev.pocketphone.net.CosmeticPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.entity.player.PlayerEntity;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Emotes from the emote wheel. Other Pocket Phone players see you do them: through the server mod when it's there,
 * otherwise friends and nearby phone users get {@code [Phone*emote] n}.
 */
public final class Emotes {
    public record Emote(String id, String name, String glyph, float seconds) {}

    public static final List<Emote> ALL = List.of(
            new Emote("wave", "Wave", "✋", 2.5f),
            new Emote("cheer", "Cheer", "★", 2.5f),
            new Emote("dance", "Dance", "♫", 5f),
            new Emote("clap", "Clap", "✦", 2.5f),
            new Emote("bow", "Bow", "♛", 2.5f),
            new Emote("point", "Point", "➜", 2.5f),
            new Emote("facepalm", "Facepalm", "☹", 2.5f),
            new Emote("shrug", "Shrug", "?", 2f));

    private record Active(int emote, long start) {}

    private static final Map<UUID, Active> active = new ConcurrentHashMap<>();
    private static long lastSent;

    public static void start(int i) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || i < 0 || i >= ALL.size()) return;
        active.put(mc.player.getUuid(), new Active(i, System.currentTimeMillis()));
        if (System.currentTimeMillis() - lastSent < 1200) return;
        lastSent = System.currentTimeMillis();
        if (Cosmetics.serverMode()) ClientPlayNetworking.send(new CosmeticPayloads.Set("E" + i));
        else if (ClientPhone.synced) {
            int sent = 0;
            for (PlayerEntity p : mc.world.getPlayers()) {
                if (p == mc.player || p.squaredDistanceTo(mc.player) > 48 * 48) continue;
                if (ClientPhone.friend(p.getUuid()) == null && !Cosmetics.knows(p.getUuid())) continue;
                ClientPhone.whisperTo(p.getName().getString(), "[Phone*emote] " + i);
                if (++sent >= 6) break;
            }
        }
    }

    public static void onRemote(UUID from, String text) {
        try {
            int i = Integer.parseInt(text.trim());
            if (i >= 0 && i < ALL.size()) active.put(from, new Active(i, System.currentTimeMillis()));
        } catch (NumberFormatException ignored) {}
    }

    public static boolean playing(UUID id) {
        Active a = active.get(id);
        return a != null && (System.currentTimeMillis() - a.start()) / 1000f < ALL.get(a.emote()).seconds();
    }

    /** Moves the model's limbs for an emote. Returns false if the player isn't doing one. */
    public static boolean apply(UUID id, ModelPart head, ModelPart rArm, ModelPart lArm, ModelPart rLeg, ModelPart lLeg) {
        Active a = id == null ? null : active.get(id);
        if (a == null) return false;
        float t = (System.currentTimeMillis() - a.start()) / 1000f;
        Emote e = ALL.get(a.emote());
        if (t > e.seconds()) { active.remove(id); return false; }
        // ease in and out
        float k = Math.min(1f, Math.min(t, e.seconds() - t) * 5f);
        float s = (float) Math.sin(t * 10);
        switch (e.id()) {
            case "wave" -> set(rArm, -2.7f, 0, 0.25f + s * 0.35f, k);
            case "cheer" -> {
                float b = (float) Math.abs(Math.sin(t * 7)) * 0.3f;
                set(rArm, -2.9f + b, 0, 0.3f, k);
                set(lArm, -2.9f + b, 0, -0.3f, k);
            }
            case "dance" -> {
                float d = (float) Math.sin(t * 8);
                set(rArm, -1.2f + d * 0.9f, 0, 0.4f, k);
                set(lArm, -1.2f - d * 0.9f, 0, -0.4f, k);
                set(rLeg, d * 0.5f, 0, 0.1f, k);
                set(lLeg, -d * 0.5f, 0, -0.1f, k);
                head.yaw += d * 0.4f * k;
            }
            case "clap" -> {
                float c = 0.35f + (float) Math.abs(Math.sin(t * 12)) * 0.25f;
                set(rArm, -1.3f, -c, 0, k);
                set(lArm, -1.3f, c, 0, k);
            }
            case "bow" -> {
                head.pitch += 0.8f * k;
                set(rArm, 0.4f, 0, 0.1f, k);
                set(lArm, -0.6f, 0.3f, 0, k);
            }
            case "point" -> {
                set(rArm, -1.55f + head.pitch, head.yaw - 0.05f, 0, k);
            }
            case "facepalm" -> {
                set(rArm, -2.2f, 0.55f, 0, k);
                head.pitch += 0.35f * k;
            }
            case "shrug" -> {
                set(rArm, -0.5f, 0, 0.9f, k);
                set(lArm, -0.5f, 0, -0.9f, k);
                head.roll += 0.2f * k;
            }
            default -> {}
        }
        return true;
    }

    private static void set(ModelPart p, float pitch, float yaw, float roll, float k) {
        p.pitch += (pitch - p.pitch) * k;
        p.yaw += (yaw - p.yaw) * k;
        p.roll += (roll - p.roll) * k;
    }

    public static void reset() { active.clear(); }

    private Emotes() {}
}
