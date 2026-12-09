package dev.pocketphone.client;

import dev.pocketphone.PocketPhone;
import dev.pocketphone.compat.Compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Screen sharing in calls: a small picture of your game (160×90) about twice a second, squeezed and sent in
 * pieces over the same encrypted link as the voice. Only works with Pocket Phone's own voice (not Simple Voice Chat).
 */
public final class ScreenShare {
    private ScreenShare() {}

    public static final int W = 160, H = 90;
    private static final int CHUNK = 1100;
    private static final long EVERY_MS = 600, STALE_MS = 4000;

    public static volatile boolean sharing;
    private static boolean busy;
    private static long next;
    private static int frameId;

    /** Pieces of the picture each friend is sending us. */
    private static final class Incoming {
        int frame = -1, count;
        byte[][] parts;
        int got;
        volatile short[] ready;
        long readyAt;
        short[] shown;
        NativeImageBackedTexture tex;
        Identifier id;
    }

    private static final Map<UUID, Incoming> incoming = new ConcurrentHashMap<>();

    public static void toggle() {
        sharing = !sharing;
        ClientPhone.toast("call", "Screen sharing", sharing ? "Everyone in the call can see your screen." : "Stopped sharing your screen.");
    }

    public static void tick(MinecraftClient mc) {
        ClientPhone.Call call = ClientPhone.call;
        if (call == null || !"ACTIVE".equals(call.state)) {
            sharing = false;
            if (!incoming.isEmpty()) clear();
            return;
        }
        for (UUID id : incoming.keySet()) if (!call.has(id)) drop(id);
        long now = System.currentTimeMillis();
        if (!sharing || busy || now < next || mc.world == null) return;
        next = now + EVERY_MS;
        busy = true;
        Compat.captureSmall(W * 2, H * 2, img -> {
            try (img) {
                int sw = img.getWidth(), sh = img.getHeight();
                byte[] raw = new byte[W * H * 2];
                for (int y = 0; y < H; y++) {
                    int sy = y * sh / H;
                    for (int x = 0; x < W; x++) {
                        short c = ClipCodec.rgb565(Compat.getArgb(img, x * sw / W, sy));
                        raw[2 * (y * W + x)] = (byte) c;
                        raw[2 * (y * W + x) + 1] = (byte) (c >> 8);
                    }
                }
                Thread t = new Thread(() -> send(raw), "Pocket Phone screen share");
                t.setDaemon(true);
                t.start();
            } catch (Exception e) {
                PocketPhone.LOG.debug("Pocket Phone: screen capture failed", e);
            } finally {
                mc.execute(() -> busy = false);
            }
        });
    }

    private static void send(byte[] raw) {
        Deflater d = new Deflater(6);
        d.setInput(raw);
        d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        while (!d.finished()) out.write(buf, 0, d.deflate(buf));
        d.end();
        byte[] z = out.toByteArray();
        int count = (z.length + CHUNK - 1) / CHUNK;
        if (count > 255) return;
        int id = ++frameId;
        for (int i = 0; i < count; i++) {
            int len = Math.min(CHUNK, z.length - i * CHUNK);
            byte[] chunk = ByteBuffer.allocate(6 + len).putInt(id).put((byte) i).put((byte) count).put(z, i * CHUNK, len).array();
            for (BuiltinVoice.Session s : BuiltinVoice.all())
                if (s.link != null && s.accepted && s.link.connected()) s.link.sendVideo(chunk);
        }
    }

    /** Called on the network thread with one piece of a friend's screen. */
    static void onChunk(UUID from, byte[] chunk) {
        if (chunk.length < 7) return;
        ByteBuffer b = ByteBuffer.wrap(chunk);
        int frame = b.getInt();
        int idx = b.get() & 0xFF, count = b.get() & 0xFF;
        if (count == 0 || idx >= count) return;
        Incoming in = incoming.computeIfAbsent(from, k -> new Incoming());
        synchronized (in) {
            if (frame != in.frame) {
                if (frame < in.frame && in.frame - frame < 1000) return; // late piece of an old picture
                in.frame = frame;
                in.count = count;
                in.parts = new byte[count][];
                in.got = 0;
            }
            if (count != in.count || in.parts[idx] != null) return;
            byte[] p = new byte[b.remaining()];
            b.get(p);
            in.parts[idx] = p;
            if (++in.got < count) return;
            try {
                Inflater inf = new Inflater();
                inf.setInput(concat(in.parts));
                byte[] raw = new byte[W * H * 2];
                int n = 0;
                while (n < raw.length && !inf.finished()) {
                    int r = inf.inflate(raw, n, raw.length - n);
                    if (r == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                    n += r;
                }
                inf.end();
                if (n < raw.length) return;
                short[] px = new short[W * H];
                for (int i = 0; i < px.length; i++) px[i] = (short) ((raw[2 * i] & 0xFF) | (raw[2 * i + 1] << 8));
                in.ready = px;
                in.readyAt = System.currentTimeMillis();
            } catch (Exception ignored) {
            }
        }
    }

    private static byte[] concat(byte[][] parts) {
        int n = 0;
        for (byte[] p : parts) n += p.length;
        byte[] all = new byte[n];
        int o = 0;
        for (byte[] p : parts) { System.arraycopy(p, 0, all, o, p.length); o += p.length; }
        return all;
    }

    /** True if this person is sharing their screen with us right now. */
    public static boolean showing(UUID who) {
        Incoming in = incoming.get(who);
        return in != null && in.ready != null && System.currentTimeMillis() - in.readyAt < STALE_MS;
    }

    /** First call member who is sharing, or null. */
    public static UUID anyShowing() {
        for (UUID id : incoming.keySet()) if (showing(id)) return id;
        return null;
    }

    /** Draws the latest picture from this person into the box (keeps its shape). */
    public static void draw(DrawContext ctx, UUID who, int x, int y, int w, int h) {
        Incoming in = incoming.get(who);
        if (in == null || in.ready == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (in.tex == null) {
            in.tex = Compat.texture(W, H);
            in.id = PocketPhone.id("share/" + who.toString().substring(0, 8));
            mc.getTextureManager().registerTexture(in.id, in.tex);
        }
        short[] px = in.ready;
        if (px != in.shown) {
            in.shown = px;
            NativeImage img = in.tex.getImage();
            if (img != null) {
                for (int yy = 0; yy < H; yy++) for (int xx = 0; xx < W; xx++) Compat.setArgb(img, xx, yy, ClipCodec.argb(px[yy * W + xx]));
                in.tex.upload();
            }
        }
        float s = Math.min(w / (float) W, h / (float) H);
        int dw = Math.round(W * s), dh = Math.round(H * s);
        ctx.fill(x, y, x + w, y + h, 0xFF000000);
        Compat.texture(ctx, in.id, x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, W, H);
    }

    private static void drop(UUID id) {
        Incoming in = incoming.remove(id);
        if (in != null && in.id != null) MinecraftClient.getInstance().getTextureManager().destroyTexture(in.id);
    }

    public static void clear() {
        for (UUID id : incoming.keySet()) drop(id);
    }
}
