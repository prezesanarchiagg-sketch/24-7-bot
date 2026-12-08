package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Remembers the sounds you hear while clips are recorded, and plays them back with the clip. */
public final class ClipSounds {
    private record Heard(long time, String id, float volume, float pitch) {}

    private static final ArrayDeque<Heard> heard = new ArrayDeque<>();
    private static boolean replaying;

    /** Called for every sound the game plays (from a mixin). */
    public static void heard(SoundInstance s) {
        if (replaying || !ReplayBuffer.recording() || !Settings.get().clipSounds) return;
        try {
            SoundCategory cat = s.getCategory();
            if (cat == SoundCategory.MUSIC || cat == SoundCategory.RECORDS || cat == SoundCategory.MASTER && s.isRelative()) return;
            float vol = s.getVolume();
            MinecraftClient mc = MinecraftClient.getInstance();
            if (!s.isRelative() && s.getAttenuationType() != SoundInstance.AttenuationType.NONE && mc.player != null) {
                double d = Math.sqrt(mc.player.squaredDistanceTo(s.getX(), s.getY(), s.getZ()));
                vol *= (float) Math.max(0, 1 - d / Math.max(16, 16 * s.getVolume()));
            }
            if (vol < 0.05f) return;
            Identifier id = s.getId();
            heard.addLast(new Heard(System.currentTimeMillis(), id.toString(), Math.min(1f, vol), s.getPitch()));
            while (heard.size() > 3000) heard.removeFirst();
        } catch (Exception ignored) {
            // a sound that couldn't load: skip it
        }
    }

    /** Drops sounds older than the oldest frame still in the buffer. */
    static void forget(Long oldest) {
        if (oldest == null) { heard.clear(); return; }
        while (!heard.isEmpty() && heard.peekFirst().time() < oldest - 200) heard.removeFirst();
    }

    /** Matches the remembered sounds to frames (by when each frame was taken). */
    static List<ClipCodec.Snd> forFrames(List<Long> times) {
        List<ClipCodec.Snd> out = new ArrayList<>();
        if (times.isEmpty()) return out;
        long first = times.get(0), last = times.get(times.size() - 1);
        int f = 0;
        for (Heard h : heard) {
            if (h.time() < first - 100 || h.time() > last + 100) continue;
            while (f + 1 < times.size() && times.get(f + 1) <= h.time()) f++;
            out.add(new ClipCodec.Snd(f, h.id(), h.volume(), h.pitch()));
        }
        return out;
    }

    /** Plays the sounds between two frames of a playing clip. */
    static void play(ClipCodec.Clip clip, int from, int to) {
        if (clip.sounds().isEmpty()) return;
        boolean wrapped = to < from;
        replaying = true;
        try {
            for (ClipCodec.Snd s : clip.sounds()) {
                boolean hit = wrapped ? (s.frame() > from || s.frame() <= to) : (s.frame() > from && s.frame() <= to);
                if (!hit) continue;
                Identifier id = Identifier.tryParse(s.id());
                if (id == null) continue;
                Compat.sound(SoundEvent.of(id), s.pitch(), s.volume() * Settings.get().volume);
            }
        } finally {
            replaying = false;
        }
    }

    private ClipSounds() {}
}
