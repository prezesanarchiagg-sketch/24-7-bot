package dev.pocketphone.map;

import java.io.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Explored terrain, one tile per chunk: the top block's map colour and height for each of its 256 columns.
 * Shared by the client (recording, drawing, map files) and the server (merging everyone's map).
 */
public final class MapTiles {
    private MapTiles() {}

    public static final int MAGIC = 0x50504D31; // "PPM1"

    public static final class Tile {
        public final int cx, cz;
        public long time;
        public final byte[] color = new byte[256];
        public final short[] height = new short[256];

        public Tile(int cx, int cz) { this.cx = cx; this.cz = cz; }

        public long key() { return MapTiles.key(cx, cz); }

        public boolean sameAs(Tile o) {
            return java.util.Arrays.equals(color, o.color) && java.util.Arrays.equals(height, o.height);
        }
    }

    public static long key(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    public static byte[] encode(Collection<Tile> tiles) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes, new Deflater(Deflater.BEST_COMPRESSION)))) {
            out.writeInt(MAGIC);
            out.writeInt(tiles.size());
            for (Tile t : tiles) {
                out.writeInt(t.cx);
                out.writeInt(t.cz);
                out.writeLong(t.time);
                out.write(t.color);
                short prev = 0;
                for (short h : t.height) { out.writeShort(h - prev); prev = h; } // small numbers compress better
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /** Reads tiles, refusing anything that isn't a sane map (so a bad file or packet can't do harm). */
    public static List<Tile> decode(byte[] data, int maxTiles) throws IOException {
        try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(data)))) {
            if (in.readInt() != MAGIC) throw new IOException("not a Pocket Phone map");
            int n = in.readInt();
            if (n < 0 || n > maxTiles) throw new IOException("too many map tiles: " + n);
            List<Tile> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                Tile t = new Tile(in.readInt(), in.readInt());
                t.time = in.readLong();
                in.readFully(t.color);
                short prev = 0;
                for (int j = 0; j < 256; j++) { prev = (short) (prev + in.readShort()); t.height[j] = prev; }
                for (int j = 0; j < 256; j++) {
                    if ((t.color[j] & 0xFF) > 63) t.color[j] = 0;
                    if (t.height[j] < -2048 || t.height[j] > 4096) t.height[j] = 64;
                }
                list.add(t);
            }
            return list;
        }
    }
}
