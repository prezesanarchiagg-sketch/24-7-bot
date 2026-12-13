package dev.smpkits;

import dev.smpkits.compat.Compat;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Spear swap mode (/spearswap): when a player who turned it on jabs with a spear, their hotbar switches to
 * their best follow-up weapon (a mace while falling, otherwise the best sword or axe), so the next click hits
 * with it. A moment later it switches back to the spear. The server does the switching, so everyone on the
 * server can use the same mode.
 */
public final class SpearSwap {
    private SpearSwap() {}

    private static final Set<UUID> on = new HashSet<>();
    /** Player -> {spear slot, weapon slot, ticks left before switching back}. */
    private static final Map<UUID, int[]> pending = new HashMap<>();
    private static boolean loaded;

    private static final List<String> SWORDS = List.of("netherite_sword", "diamond_sword", "iron_sword", "stone_sword", "golden_sword", "wooden_sword");
    private static final List<String> AXES = List.of("netherite_axe", "diamond_axe", "iron_axe", "stone_axe", "golden_axe", "wooden_axe");

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("smpkits").resolve("spearswap.txt"); }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (Files.exists(file())) for (String l : Files.readAllLines(file())) if (!l.isBlank()) on.add(UUID.fromString(l.trim()));
        } catch (Exception e) { SmpKits.LOG.warn("Could not read spearswap.txt", e); }
    }

    private static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.write(file(), on.stream().map(UUID::toString).toList());
        } catch (Exception e) { SmpKits.LOG.warn("Could not save spearswap.txt", e); }
    }

    public static boolean isOn(ServerPlayerEntity p) { load(); return on.contains(p.getUuid()); }

    public static void set(ServerPlayerEntity p, boolean value) {
        load();
        if (value) on.add(p.getUuid()); else { on.remove(p.getUuid()); pending.remove(p.getUuid()); }
        save();
    }

    static String id(ItemStack st) { return st.isEmpty() ? "" : Registries.ITEM.getId(st.getItem()).getPath(); }

    static boolean isSpear(ItemStack st) { return id(st).endsWith("_spear"); }

    /** The hotbar slot to swap to after a jab, or -1. */
    static int weaponSlot(ServerPlayerEntity p) {
        var inv = p.getInventory();
        String pref = Kits.settings().spearSwapWeapon == null ? "auto" : Kits.settings().spearSwapWeapon.toLowerCase();
        boolean falling = p.fallDistance > 1.5 || p.getVelocity().y < -0.5;
        int mace = -1, best = -1, bestRank = 99, axe = -1, axeRank = 99;
        for (int i = 0; i < 9; i++) {
            String id = id(inv.getStack(i));
            if (id.equals("mace") && mace < 0) mace = i;
            int r = SWORDS.indexOf(id);
            if (r >= 0 && r < bestRank) { bestRank = r; best = i; }
            int a = AXES.indexOf(id);
            if (a >= 0 && a < axeRank) { axeRank = a; axe = i; }
        }
        return switch (pref) {
            case "mace" -> mace >= 0 ? mace : best >= 0 ? best : axe;
            case "sword" -> best >= 0 ? best : axe >= 0 ? axe : mace;
            case "axe" -> axe >= 0 ? axe : best >= 0 ? best : mace;
            default -> falling && mace >= 0 ? mace : best >= 0 ? best : axe >= 0 ? axe : mace;
        };
    }

    /** Called after the server handles a spear jab. */
    public static void onStab(ServerPlayerEntity p) {
        if (System.getProperty("smpkits.striketest") != null) SmpKits.LOG.info("SPEARSTAB from {} on={} slot={}", p.getName().getString(), isOn(p), Compat.selectedSlot(p));
        if (!Kits.settings().spearSwapAllowed || !isOn(p)) return;
        int spear = Compat.selectedSlot(p);
        if (spear < 0 || spear > 8 || !isSpear(p.getInventory().getStack(spear))) return;
        int w = weaponSlot(p);
        if (w < 0 || w == spear) return;
        Compat.selectSlot(p, w);
        pending.put(p.getUuid(), new int[]{spear, w, Math.max(1, Kits.settings().spearSwapBackTicks)});
    }

    public static void tick(MinecraftServer server) {
        for (Iterator<Map.Entry<UUID, int[]>> i = pending.entrySet().iterator(); i.hasNext(); ) {
            var e = i.next();
            int[] s = e.getValue();
            if (--s[2] > 0) continue;
            i.remove();
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(e.getKey());
            // Only switch back if the player is still on the weapon and the spear is still where it was.
            if (p != null && Compat.selectedSlot(p) == s[1] && isSpear(p.getInventory().getStack(s[0]))) Compat.selectSlot(p, s[0]);
        }
    }
}
