package dev.pocketphone.client;

import dev.pocketphone.compat.Compat;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayDeque;
import java.util.ArrayList;

/** Keeps the last few seconds of gameplay (small frames) so F8 can save them as a Tikitakis clip. */
public final class ReplayBuffer {
    private ReplayBuffer() {}

    private static final ArrayDeque<short[]> frames = new ArrayDeque<>();
    private static final ArrayDeque<Long> times = new ArrayDeque<>();
    private static int w, h, fps;
    private static long nextCapture;
    private static boolean busy;

    public static boolean recording() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return Settings.get().recordClips && mc.world != null && mc.player != null;
    }

    public static void tick(MinecraftClient mc) {
        Settings st = Settings.get();
        if (!recording()) { clear(); return; }
        int[] q = Settings.QUALITY[st.clipQuality];
        if (q[0] != w || q[1] != h || st.clipFps != fps) { clear(); w = q[0]; h = q[1]; fps = st.clipFps; }
        long now = System.currentTimeMillis();
        if (busy || now < nextCapture || mc.isPaused()) return;
        nextCapture = now + 1000 / fps;
        busy = true;
        int tw = w, th = h, max = st.clipSeconds * fps;
        Compat.captureSmall(tw * 2, th * 2, img -> {
            try (img) {
                int sw = img.getWidth(), sh = img.getHeight();
                short[] f = new short[tw * th];
                for (int y = 0; y < th; y++) {
                    int sy = y * sh / th;
                    for (int x = 0; x < tw; x++) f[y * tw + x] = ClipCodec.rgb565(Compat.getArgb(img, x * sw / tw, sy));
                }
                mc.execute(() -> {
                    busy = false;
                    if (tw != w || th != h) return;
                    frames.addLast(f);
                    times.addLast(System.currentTimeMillis());
                    while (frames.size() > max) { frames.removeFirst(); times.removeFirst(); }
                    ClipSounds.forget(times.peekFirst());
                });
            } catch (Exception e) {
                mc.execute(() -> busy = false);
            }
        });
    }

    public static void clear() {
        frames.clear();
        times.clear();
        busy = false;
    }

    /** Developer test only: the newest frame and its size. */
    static short[] lastFrame() { return frames.peekLast(); }
    static int frameW() { return w; }
    static int frameH() { return h; }

    public static float seconds() {
        return fps == 0 ? 0 : frames.size() / (float) fps;
    }

    /** A copy of what's in the buffer right now, or null if it's nearly empty. */
    public static ClipCodec.Clip snapshot() {
        if (frames.size() < Math.max(2, fps)) return null;
        return new ClipCodec.Clip(w, h, fps, new ArrayList<>(frames), ClipSounds.forFrames(new ArrayList<>(times)));
    }
}
