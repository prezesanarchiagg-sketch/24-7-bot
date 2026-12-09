package dev.pocketphone.client;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** A loaded schematic: .schem (WorldEdit/Sponge v2 and v3), .litematic (Litematica) or .nbt (structure blocks). */
final class Schem {
    record B(int x, int y, int z, BlockState state) {}

    final String name;
    final int w, h, l;
    final List<B> blocks;

    private Schem(String name, int w, int h, int l, List<B> blocks) {
        this.name = name;
        this.w = w;
        this.h = h;
        this.l = l;
        this.blocks = blocks;
    }

    /** The folder Litematica and WorldEdit users already have. */
    static Path folder() {
        Path p = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("schematics");
        try { Files.createDirectories(p); } catch (IOException ignored) {}
        return p;
    }

    static boolean isSchematic(Path p) {
        String n = p.getFileName().toString().toLowerCase();
        return n.endsWith(".schem") || n.endsWith(".schematic") || n.endsWith(".litematic") || n.endsWith(".nbt");
    }

    static List<Path> list() {
        try (Stream<Path> s = Files.walk(folder(), 2)) {
            return s.filter(Files::isRegularFile).filter(Schem::isSchematic).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** How many of each block it needs, most first. */
    Map<Block, Integer> materials() {
        Map<Block, Integer> m = new HashMap<>();
        for (B b : blocks) m.merge(b.state().getBlock(), 1, Integer::sum);
        Map<Block, Integer> out = new LinkedHashMap<>();
        m.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).forEach(e -> out.put(e.getKey(), e.getValue()));
        return out;
    }

    // ------------------------------------------------------------------ loading

    static Schem load(Path file) throws IOException {
        Map<String, Object> root = Nbt.read(file);
        String name = file.getFileName().toString().replaceFirst("\\.[^.]+$", "");
        if (root.containsKey("Regions")) return litematic(name, root);
        if (root.containsKey("Schematic")) return spongeV3(name, Nbt.map(root.get("Schematic")));
        if (root.containsKey("BlockData") || root.containsKey("Palette")) return spongeV2(name, root);
        if (root.containsKey("palette") || root.containsKey("palettes")) return structure(name, root);
        if (root.containsKey("Blocks") && root.containsKey("Width")) throw new IOException("Old MCEdit .schematic files aren't supported; save it as .schem");
        throw new IOException("Unknown schematic format");
    }

    private static Schem spongeV2(String name, Map<String, Object> r) throws IOException {
        return sponge(name, r, Nbt.map(r.get("Palette")), (byte[]) r.get("BlockData"));
    }

    private static Schem spongeV3(String name, Map<String, Object> r) throws IOException {
        Map<String, Object> blocks = Nbt.map(r.get("Blocks"));
        return sponge(name, r, Nbt.map(blocks.get("Palette")), (byte[]) blocks.get("Data"));
    }

    private static Schem sponge(String name, Map<String, Object> r, Map<String, Object> palette, byte[] data) throws IOException {
        int w = Nbt.num(r.get("Width"), 0), h = Nbt.num(r.get("Height"), 0), l = Nbt.num(r.get("Length"), 0);
        if (data == null || w <= 0 || h <= 0 || l <= 0) throw new IOException("Empty schematic");
        Map<Integer, BlockState> pal = new HashMap<>();
        for (var e : palette.entrySet()) pal.put(Nbt.num(e.getValue(), -1), parse(e.getKey()));
        List<B> out = new ArrayList<>();
        int i = 0, index = 0;
        while (i < data.length) {
            int value = 0, shift = 0, b;
            do {
                b = data[i++];
                value |= (b & 0x7F) << shift;
                shift += 7;
            } while ((b & 0x80) != 0 && i < data.length);
            BlockState s = pal.get(value);
            int x = index % w, z = (index / w) % l, y = index / (w * l);
            if (s != null && !skip(s)) out.add(new B(x, y, z, s));
            index++;
        }
        return new Schem(name, w, h, l, out);
    }

    private static Schem litematic(String name, Map<String, Object> root) throws IOException {
        List<B> all = new ArrayList<>();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        List<int[]> origins = new ArrayList<>();
        List<List<B>> regions = new ArrayList<>();
        for (Object o : Nbt.map(root.get("Regions")).values()) {
            Map<String, Object> reg = Nbt.map(o);
            Map<String, Object> pos = Nbt.map(reg.get("Position")), size = Nbt.map(reg.get("Size"));
            int sx = Nbt.num(size.get("x"), 0), sy = Nbt.num(size.get("y"), 0), sz = Nbt.num(size.get("z"), 0);
            int ax = Math.abs(sx), ay = Math.abs(sy), az = Math.abs(sz);
            int ox = Nbt.num(pos.get("x"), 0) + (sx < 0 ? sx + 1 : 0), oy = Nbt.num(pos.get("y"), 0) + (sy < 0 ? sy + 1 : 0), oz = Nbt.num(pos.get("z"), 0) + (sz < 0 ? sz + 1 : 0);
            List<Object> palList = Nbt.list(reg.get("BlockStatePalette"));
            BlockState[] pal = new BlockState[palList.size()];
            for (int i = 0; i < pal.length; i++) {
                Map<String, Object> e = Nbt.map(palList.get(i));
                StringBuilder sb = new StringBuilder(Nbt.str(e.get("Name")));
                Map<String, Object> props = Nbt.map(e.get("Properties"));
                if (!props.isEmpty()) {
                    sb.append('[');
                    props.forEach((k, v) -> sb.append(k).append('=').append(Nbt.str(v)).append(','));
                    sb.setLength(sb.length() - 1);
                    sb.append(']');
                }
                pal[i] = parse(sb.toString());
            }
            long[] arr = (long[]) reg.get("BlockStates");
            if (arr == null || pal.length == 0) continue;
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(pal.length - 1));
            long mask = (1L << bits) - 1;
            long total = (long) ax * ay * az;
            List<B> list = new ArrayList<>();
            for (long i = 0; i < total; i++) {
                long start = i * bits;
                int a = (int) (start >> 6), b = (int) (((i + 1) * bits - 1) >> 6), off = (int) (start & 63);
                if (b >= arr.length) break;
                long v = a == b ? (arr[a] >>> off) & mask : ((arr[a] >>> off) | (arr[b] << (64 - off))) & mask;
                if (v >= pal.length) continue;
                BlockState s = pal[(int) v];
                if (skip(s)) continue;
                int x = (int) (i % ax), z = (int) ((i / ax) % az), y = (int) (i / ((long) ax * az));
                list.add(new B(x, y, z, s));
            }
            regions.add(list);
            origins.add(new int[]{ox, oy, oz});
            minX = Math.min(minX, ox); minY = Math.min(minY, oy); minZ = Math.min(minZ, oz);
        }
        if (regions.isEmpty()) throw new IOException("Empty schematic");
        int maxX = 0, maxY = 0, maxZ = 0;
        for (int r = 0; r < regions.size(); r++) {
            int[] o = origins.get(r);
            for (B b : regions.get(r)) {
                B n = new B(b.x() + o[0] - minX, b.y() + o[1] - minY, b.z() + o[2] - minZ, b.state());
                all.add(n);
                maxX = Math.max(maxX, n.x()); maxY = Math.max(maxY, n.y()); maxZ = Math.max(maxZ, n.z());
            }
        }
        return new Schem(name, maxX + 1, maxY + 1, maxZ + 1, all);
    }

    private static Schem structure(String name, Map<String, Object> r) throws IOException {
        List<Object> size = Nbt.list(r.get("size"));
        List<Object> palList = r.containsKey("palette") ? Nbt.list(r.get("palette")) : Nbt.list(Nbt.list(r.get("palettes")).isEmpty() ? null : Nbt.list(r.get("palettes")).get(0));
        BlockState[] pal = new BlockState[palList.size()];
        for (int i = 0; i < pal.length; i++) {
            Map<String, Object> e = Nbt.map(palList.get(i));
            StringBuilder sb = new StringBuilder(Nbt.str(e.get("Name")));
            Map<String, Object> props = Nbt.map(e.get("Properties"));
            if (!props.isEmpty()) {
                sb.append('[');
                props.forEach((k, v) -> sb.append(k).append('=').append(Nbt.str(v)).append(','));
                sb.setLength(sb.length() - 1);
                sb.append(']');
            }
            pal[i] = parse(sb.toString());
        }
        List<B> out = new ArrayList<>();
        for (Object o : Nbt.list(r.get("blocks"))) {
            Map<String, Object> b = Nbt.map(o);
            List<Object> pos = Nbt.list(b.get("pos"));
            int st = Nbt.num(b.get("state"), -1);
            if (pos.size() < 3 || st < 0 || st >= pal.length || skip(pal[st])) continue;
            out.add(new B(Nbt.num(pos.get(0), 0), Nbt.num(pos.get(1), 0), Nbt.num(pos.get(2), 0), pal[st]));
        }
        if (size.size() < 3) throw new IOException("Empty structure");
        return new Schem(name, Nbt.num(size.get(0), 1), Nbt.num(size.get(1), 1), Nbt.num(size.get(2), 1), out);
    }

    private static boolean skip(BlockState s) {
        return s.isAir() || s.getBlock() == Blocks.STRUCTURE_VOID;
    }

    /** "minecraft:oak_stairs[facing=north,half=bottom]" → a block state (unknown blocks become air). */
    static BlockState parse(String text) {
        String id = text, props = "";
        int br = text.indexOf('[');
        if (br >= 0) { id = text.substring(0, br); props = text.substring(br + 1, text.endsWith("]") ? text.length() - 1 : text.length()); }
        Identifier ident = Identifier.tryParse(id.trim());
        if (ident == null || !Registries.BLOCK.containsId(ident)) return Blocks.AIR.getDefaultState();
        Block block = Registries.BLOCK.get(ident);
        BlockState s = block.getDefaultState();
        if (!props.isEmpty()) for (String kv : props.split(",")) {
            int eq = kv.indexOf('=');
            if (eq < 0) continue;
            Property<?> p = block.getStateManager().getProperty(kv.substring(0, eq).trim());
            if (p != null) s = with(s, p, kv.substring(eq + 1).trim());
        }
        return s;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState s, Property<T> p, String value) {
        return p.parse(value).map(v -> s.with(p, v)).orElse(s);
    }
}
