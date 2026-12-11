package dev.smpkits;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The kits file: config/smpkits/kits.json (written with the built-in kits the first time). */
public final class Kits {
    private Kits() {}

    public static final class Settings {
        /** Anyone can use /kit (otherwise only operators). */
        public boolean everyoneCanUse = true;
        /** Seconds between kits for one player (operators skip it). */
        public int cooldownSeconds = 0;
        /** Empty the inventory and armour before giving a kit. */
        public boolean clearInventory = false;
    }

    public static final class Shield {
        /** Shield colour, e.g. "white", "black", "red". */
        public String base;
        /** Banner layers from bottom to top: ["pattern", "colour"], e.g. ["skull", "black"]. */
        public List<List<String>> patterns = new ArrayList<>();
    }

    public static final class Item {
        /** Item id, e.g. "netherite_chestplate" or "minecraft:mace". */
        public String item;
        public int count = 1;
        /** Optional name shown on the item. */
        public String name;
        /** "pattern/material", e.g. "silence/quartz" or "flow/netherite". */
        public String trim;
        /** Enchantments with levels, e.g. {"protection": 4, "unbreaking": 3}. */
        public Map<String, Integer> enchants;
        public Shield shield;
        /** Leather armour colour as hex, e.g. "#FF0000". */
        public String dye;
        public boolean unbreakable;
        /** head, chest, legs, feet, offhand, or empty for the inventory. */
        public String slot;
    }

    public static final class Kit {
        public String id;
        public String name;
        /** Army or group, used to sort the list; empty for single characters. */
        public String army;
        /** Where the look comes from, or what still needs checking. */
        public String note;
        public List<Item> items = new ArrayList<>();
    }

    static final class FileData {
        Settings settings = new Settings();
        List<Kit> kits = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static FileData data = new FileData();

    public static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("smpkits").resolve("kits.json"); }

    public static void load() {
        try {
            Path f = file();
            if (!Files.exists(f)) {
                Files.createDirectories(f.getParent());
                try (InputStream in = Kits.class.getResourceAsStream("/smpkits/default-kits.json")) {
                    if (in != null) Files.copy(in, f);
                }
            }
            FileData d = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), FileData.class);
            if (d == null) d = new FileData();
            if (d.settings == null) d.settings = new Settings();
            if (d.kits == null) d.kits = new ArrayList<>();
            d.kits.removeIf(k -> k == null || k.id == null || k.items == null);
            for (Kit k : d.kits) { k.id = k.id.toLowerCase(); if (k.name == null) k.name = k.id; }
            data = d;
            SmpKits.LOG.info("Loaded {} kits from {}", d.kits.size(), f);
        } catch (Exception e) {
            SmpKits.LOG.error("Could not read the kits file; using the built-in kits", e);
            try (InputStream in = Kits.class.getResourceAsStream("/smpkits/default-kits.json")) {
                if (in != null) data = GSON.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), FileData.class);
            } catch (Exception ignored) {}
        }
    }

    public static List<Kit> all() { return data.kits; }

    public static Settings settings() { return data.settings; }

    public static Kit get(String id) {
        for (Kit k : data.kits) if (k.id.equalsIgnoreCase(id)) return k;
        return null;
    }
}
