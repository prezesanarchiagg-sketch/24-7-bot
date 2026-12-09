package dev.pocketphone.client;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * A tiny NBT reader (the file format of schematics), so loading them doesn't depend on Minecraft's NBT classes,
 * which change between versions. Compounds become Maps, lists become Lists, arrays stay arrays.
 */
final class Nbt {
    private Nbt() {}

    /** Reads a (gzipped or plain) NBT file and returns its root compound. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> read(Path file) throws IOException {
        try (InputStream raw = new BufferedInputStream(Files.newInputStream(file))) {
            raw.mark(2);
            int a = raw.read(), b = raw.read();
            raw.reset();
            InputStream in = a == 0x1F && b == 0x8B ? new GZIPInputStream(raw) : raw;
            DataInputStream d = new DataInputStream(new BufferedInputStream(in));
            int type = d.readByte();
            if (type != 10) throw new IOException("not an NBT compound");
            d.readUTF();
            return (Map<String, Object>) tag(d, 10, 0);
        }
    }

    private static Object tag(DataInputStream d, int type, int depth) throws IOException {
        if (depth > 64) throw new IOException("NBT too deep");
        switch (type) {
            case 1: return d.readByte();
            case 2: return d.readShort();
            case 3: return d.readInt();
            case 4: return d.readLong();
            case 5: return d.readFloat();
            case 6: return d.readDouble();
            case 7: { byte[] v = new byte[len(d)]; d.readFully(v); return v; }
            case 8: return d.readUTF();
            case 9: {
                int t = d.readByte(), n = len(d);
                List<Object> l = new ArrayList<>(Math.min(n, 4096));
                for (int i = 0; i < n; i++) l.add(tag(d, t, depth + 1));
                return l;
            }
            case 10: {
                Map<String, Object> m = new HashMap<>();
                while (true) {
                    int t = d.readByte();
                    if (t == 0) return m;
                    String name = d.readUTF();
                    m.put(name, tag(d, t, depth + 1));
                }
            }
            case 11: { int n = len(d); int[] v = new int[n]; for (int i = 0; i < n; i++) v[i] = d.readInt(); return v; }
            case 12: { int n = len(d); long[] v = new long[n]; for (int i = 0; i < n; i++) v[i] = d.readLong(); return v; }
            default: throw new IOException("bad NBT tag " + type);
        }
    }

    private static int len(DataInputStream d) throws IOException {
        int n = d.readInt();
        if (n < 0 || n > 64_000_000) throw new IOException("bad NBT length");
        return n;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> map(Object o) { return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of(); }

    @SuppressWarnings("unchecked")
    static List<Object> list(Object o) { return o instanceof List<?> l ? (List<Object>) l : List.of(); }

    static int num(Object o, int def) { return o instanceof Number n ? n.intValue() : def; }

    static String str(Object o) { return o instanceof String s ? s : ""; }
}
