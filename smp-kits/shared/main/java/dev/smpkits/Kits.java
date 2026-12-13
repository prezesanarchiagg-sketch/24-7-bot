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
        /** Players may turn on spear swap mode with /spearswap (Minecraft 1.21.11+, which has spears). */
        public boolean spearSwapAllowed = true;
        /** Ticks on the follow-up weapon before switching back to the spear (20 ticks = 1 second). */
        public int spearSwapBackTicks = 10;
        /** Follow-up weapon: auto (mace while falling, else sword, else axe), mace, sword or axe. */
        public String spearSwapWeapon = "auto";
        /** Orbital strike items work (right-click). */
        public boolean strikesEnabled = true;
        /** Non-operators may take kits that contain orbital strike items. */
        public boolean everyoneCanGetStrikes = false;
        /** A strike item is used up when fired (not in creative). */
        public boolean strikeItemsUsedUp = true;
        /** How far away you can aim, in blocks (only loaded chunks can be hit). */
        public int strikeRange = 512;
        public int nukeRings = 10;
        public int nukeRingGap = 5;
        public int nukeHeight = 80;
        public int dogCount = 30;
        public int witherSkulls = 600;
        /** Explosion power of orbital TNT (normal TNT is 4). */
        public float tntPower = 6;
        /** TNT on every spot of the Stab column. */
        public int stabTntPerSpot = 10;
        /** Blast of each wither skull cannon skull where it lands (a normal skull is 1). */
        public float witherSkullPower = 3;
        public float meteorPower = 24;
        public int chunkEaterLayersPerTick = 8;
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
        /** Item to give instead when this game version doesn't have the first one (e.g. "trident" for a spear). */
        public String alt;
        public int count = 1;
        /** Optional name shown on the item. */
        public String name;
        /** "pattern/material", e.g. "silence/quartz" or "flow/netherite". */
        public String trim;
        /** Enchantments with levels, e.g. {"protection": 4, "unbreaking": 3}. */
        public Map<String, Integer> enchants;
        public Shield shield;
        /** Potion for potion items, e.g. "long_invisibility" or "strong_healing". */
        public String potion;
        /** Orbital strike item: stab, nuke, dog, chunk_eater or wither. */
        public String strike;
        /** With strike: a shulker box full of 27 of those rods instead of one rod. */
        public boolean shulker;
        /** Leather armour colour as hex, e.g. "#FF0000". */
        public String dye;
        public boolean unbreakable;
        /** head, chest, legs, feet, offhand, or empty for the inventory. */
        public String slot;
    }

    public static final class Kit {
        public String id;
        public String name;
        /** Season the kit belongs to, e.g. "Season 1". Used as the top heading in /kit list. */
        public String season;
        /** Army or group, used to sort the list; empty for single characters. */
        public String army;
        /** Where the look comes from, or what still needs checking. */
        public String note;
        public List<Item> items = new ArrayList<>();
    }

    static final class FileData {
        /** Version of the built-in kits this file was made from; older files get the new built-in kits merged in. */
        int defaultsVersion = 1;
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
            FileData def = builtIn();
            if (def != null && d.defaultsVersion < def.defaultsVersion) {
                // Older built-in kits are swapped for the new ones; kits the server added itself stay, and so do settings.
                List<Kit> mine = new ArrayList<>();
                if (d.kits != null) for (Kit k : d.kits) if (k != null && k.id != null && !OLD_DEFAULT_IDS.contains(k.id.toLowerCase()) && find(def.kits, k.id) == null) mine.add(k);
                d.kits = new ArrayList<>(def.kits);
                d.kits.addAll(mine);
                d.defaultsVersion = def.defaultsVersion;
                Files.writeString(f, GSON.toJson(d), StandardCharsets.UTF_8);
                SmpKits.LOG.info("Updated the kits file to the new built-in kits ({} of your own kept)", mine.size());
            }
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

    /** Kit ids that SMP Kits 1.0.0 shipped. */
    private static final java.util.Set<String> OLD_DEFAULT_IDS = java.util.Set.of("null", "rednull", "nullcommander", "council", "parrotx2");

    private static FileData builtIn() {
        try (InputStream in = Kits.class.getResourceAsStream("/smpkits/default-kits.json")) {
            return in == null ? null : GSON.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), FileData.class);
        } catch (Exception e) { return null; }
    }

    private static Kit find(List<Kit> list, String id) {
        for (Kit k : list) if (k != null && k.id != null && k.id.equalsIgnoreCase(id)) return k;
        return null;
    }

    public static List<Kit> all() { return data.kits; }

    public static Settings settings() { return data.settings; }

    public static String seasonOf(Kit k) { return k.season == null || k.season.isEmpty() ? "Other" : k.season; }

    public static String armyOf(Kit k) { return k.army == null || k.army.isEmpty() ? "Characters" : k.army; }

    public static Kit get(String id) {
        for (Kit k : data.kits) if (k.id.equalsIgnoreCase(id)) return k;
        return null;
    }
}
