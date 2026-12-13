package dev.spearswap;

import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** config/spearswap.properties. The keys themselves are saved by Minecraft in options.txt. */
public final class Config {
    private Config() {}

    /** After a spear jab, switch to the mace (falling) or sword/axe, then back to the spear. */
    public static boolean autoSwap = false;
    /** How long to hold the follow-up weapon before switching back (20 ticks = 1 second). */
    public static int backTicks = 10;
    /** Which weapon auto swap uses: auto, mace, sword or axe. */
    public static String autoWeapon = "auto";
    /** If the item isn't in the hotbar, take it from the inventory into the held slot. */
    public static boolean pullFromInventory = true;
    /** Pressing the key again while already holding that item goes back to the slot you had before. */
    public static boolean pressAgainToGoBack = true;

    /** The spear key switches to the spear and jabs at once (like a left click). */
    public static boolean spearKeyAttacks = true;
    /** The same for the mace, sword and axe keys. */
    public static boolean maceKeyAttacks = false, swordKeyAttacks = false, axeKeyAttacks = false;

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("spearswap.properties"); }

    public static void load() {
        Properties p = new Properties();
        if (Files.exists(file())) {
            try (Reader r = Files.newBufferedReader(file())) { p.load(r); } catch (Exception e) { SpearSwapClient.LOG.warn("Could not read spearswap.properties", e); }
        }
        autoSwap = Boolean.parseBoolean(p.getProperty("autoSwap", String.valueOf(autoSwap)));
        try { backTicks = Math.max(1, Integer.parseInt(p.getProperty("backTicks", String.valueOf(backTicks)).trim())); } catch (NumberFormatException ignored) {}
        autoWeapon = p.getProperty("autoWeapon", autoWeapon).trim().toLowerCase();
        pullFromInventory = Boolean.parseBoolean(p.getProperty("pullFromInventory", String.valueOf(pullFromInventory)));
        pressAgainToGoBack = Boolean.parseBoolean(p.getProperty("pressAgainToGoBack", String.valueOf(pressAgainToGoBack)));
        spearKeyAttacks = bool(p, "spearKeyAttacks", spearKeyAttacks);
        maceKeyAttacks = bool(p, "maceKeyAttacks", maceKeyAttacks);
        swordKeyAttacks = bool(p, "swordKeyAttacks", swordKeyAttacks);
        axeKeyAttacks = bool(p, "axeKeyAttacks", axeKeyAttacks);
        save();
    }

    private static boolean bool(Properties p, String k, boolean def) { return Boolean.parseBoolean(p.getProperty(k, String.valueOf(def)).trim()); }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("autoSwap", String.valueOf(autoSwap));
        p.setProperty("backTicks", String.valueOf(backTicks));
        p.setProperty("autoWeapon", autoWeapon);
        p.setProperty("pullFromInventory", String.valueOf(pullFromInventory));
        p.setProperty("pressAgainToGoBack", String.valueOf(pressAgainToGoBack));
        p.setProperty("spearKeyAttacks", String.valueOf(spearKeyAttacks));
        p.setProperty("maceKeyAttacks", String.valueOf(maceKeyAttacks));
        p.setProperty("swordKeyAttacks", String.valueOf(swordKeyAttacks));
        p.setProperty("axeKeyAttacks", String.valueOf(axeKeyAttacks));
        try (Writer w = Files.newBufferedWriter(file())) {
            p.store(w, "Spear Swap. autoWeapon: auto, mace, sword or axe. backTicks: 20 = 1 second. Change the keys in game with J or /spearswap.");
        } catch (Exception e) { SpearSwapClient.LOG.warn("Could not save spearswap.properties", e); }
    }
}
