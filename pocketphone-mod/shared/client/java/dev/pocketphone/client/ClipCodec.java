package dev.pocketphone.client;

import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Tikitakis clip format: "PPC1", width, height, fps, frame count, then every frame as 16-bit colour
 * (RGB565), each XORed with the previous frame (so still parts become zeros) and deflate-compressed.
 */
public final class ClipCodec {
    private ClipCodec() {}

    /** A sound heard while recording: plays when the clip reaches that frame. */
    public record Snd(int frame, String id, float volume, float pitch) {}

    public record Clip(int w, int h, int fps, List<short[]> frames, List<Snd> sounds) {
        public Clip(int w, int h, int fps, List<short[]> frames) { this(w, h, fps, frames, List.of()); }
        public float seconds() { return frames.size() / (float) fps; }
    }

    public static byte[] encode(Clip c) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream head = new DataOutputStream(bytes);
        head.writeBytes("PPC1");
        head.writeShort(c.w());
        head.writeShort(c.h());
        head.writeByte(c.fps());
        head.writeShort(c.frames().size());
        head.flush();
        DeflaterOutputStream z = new DeflaterOutputStream(bytes, new Deflater(6), 1 << 16);
        short[] prev = new short[c.w() * c.h()];
        byte[] buf = new byte[prev.length * 2];
        for (short[] f : c.frames()) {
            for (int i = 0; i < f.length; i++) {
                int d = f[i] ^ prev[i];
                buf[i * 2] = (byte) d;
                buf[i * 2 + 1] = (byte) (d >> 8);
            }
            z.write(buf);
            prev = f;
        }
        // sounds come after the frames, so older phones simply ignore them
        DataOutputStream zs = new DataOutputStream(z);
        zs.writeBytes("SND1");
        int n = Math.min(c.sounds().size(), 2000);
        zs.writeShort(n);
        for (int i = 0; i < n; i++) {
            Snd sd = c.sounds().get(i);
            zs.writeShort(sd.frame());
            zs.writeUTF(sd.id());
            zs.writeByte(Math.round(Math.max(0, Math.min(1, sd.volume())) * 255));
            zs.writeByte(Math.round(Math.max(0.5f, Math.min(2f, sd.pitch())) * 100) - 50);
        }
        zs.flush();
        z.finish();
        return bytes.toByteArray();
    }

    public static Clip decode(byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        byte[] magic = new byte[4];
        in.readFully(magic);
        if (magic[0] != 'P' || magic[1] != 'P' || magic[2] != 'C' || magic[3] != '1') throw new IOException("Not a clip");
        int w = in.readUnsignedShort(), h = in.readUnsignedShort(), fps = in.readUnsignedByte(), n = in.readUnsignedShort();
        if (w <= 0 || h <= 0 || w > 640 || h > 360 || fps <= 0 || n > 1200) throw new IOException("Bad clip header");
        DataInputStream z = new DataInputStream(new BufferedInputStream(new InflaterInputStream(in), 1 << 16));
        List<short[]> frames = new ArrayList<>(n);
        short[] prev = new short[w * h];
        byte[] buf = new byte[w * h * 2];
        for (int k = 0; k < n; k++) {
            z.readFully(buf);
            short[] f = new short[w * h];
            for (int i = 0; i < f.length; i++) f[i] = (short) (prev[i] ^ ((buf[i * 2] & 0xFF) | (buf[i * 2 + 1] & 0xFF) << 8));
            frames.add(f);
            prev = f;
        }
        List<Snd> sounds = new ArrayList<>();
        try {
            byte[] m = new byte[4];
            z.readFully(m);
            if (m[0] == 'S' && m[1] == 'N' && m[2] == 'D' && m[3] == '1') {
                int count = z.readUnsignedShort();
                for (int i = 0; i < count && i < 2000; i++) {
                    int fr = z.readUnsignedShort();
                    String id = z.readUTF();
                    float vol = z.readUnsignedByte() / 255f, pitch = (z.readUnsignedByte() + 50) / 100f;
                    sounds.add(new Snd(fr, id, vol, pitch));
                }
            }
        } catch (IOException ignored) {
            // an older clip without sounds
        }
        return new Clip(w, h, fps, frames, sounds);
    }

    public static short rgb565(int argb) {
        return (short) (((argb >> 8) & 0xF800) | ((argb >> 5) & 0x07E0) | ((argb >> 3) & 0x001F));
    }

    public static int argb(short c) {
        int r = (c >> 11) & 0x1F, g = (c >> 5) & 0x3F, b = c & 0x1F;
        return 0xFF000000 | (r << 3 | r >> 2) << 16 | (g << 2 | g >> 4) << 8 | (b << 3 | b >> 2);
    }
}
