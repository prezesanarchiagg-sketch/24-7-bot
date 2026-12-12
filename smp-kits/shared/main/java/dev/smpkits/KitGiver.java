package dev.smpkits;

import dev.smpkits.compat.Compat;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.DyeColor;

/** Builds a kit's items and hands them to a player: armour goes on, the rest into the inventory. */
public final class KitGiver {
    private KitGiver() {}

    public static boolean hasStrikes(Kits.Kit kit) {
        for (Kits.Item it : kit.items) if (it.strike != null) return true;
        return false;
    }

    public static int give(ServerPlayerEntity p, Kits.Kit kit) {
        if (Kits.settings().clearInventory) {
            p.getInventory().clear();
            for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND})
                p.equipStack(s, ItemStack.EMPTY);
        }
        int n = 0;
        for (Kits.Item it : kit.items) {
            ItemStack st;
            try {
                st = build(p, it);
            } catch (RuntimeException e) {
                SmpKits.LOG.warn("Kit {}: item {} skipped ({})", kit.id, it.item, e.getMessage());
                continue;
            }
            if (st.isEmpty()) { SmpKits.LOG.warn("Kit {}: unknown item {}", kit.id, it.item); continue; }
            EquipmentSlot slot = slot(it.slot);
            if (slot != null && p.getEquippedStack(slot).isEmpty()) { p.equipStack(slot, st); n++; continue; }
            // Counts above the item's stack size (16 pearls, 64 arrows...) go in as several stacks.
            int left = Math.max(1, it.count), max = Math.max(1, st.getMaxCount());
            while (left > 0) {
                ItemStack part = st.copyWithCount(Math.min(left, max));
                left -= part.getCount();
                if (!p.getInventory().insertStack(part) || !part.isEmpty()) p.dropItem(part, false);
            }
            n++;
        }
        p.playerScreenHandler.sendContentUpdates();
        return n;
    }

    static ItemStack build(ServerPlayerEntity p, Kits.Item it) {
        var reg = Compat.registries(p);
        if (it.strike != null) {
            Strikes.Type t = Strikes.Type.of(it.strike);
            if (t == null) throw new IllegalArgumentException("unknown strike " + it.strike);
            return it.shulker ? Strikes.shulker(t) : Strikes.stack(t, Math.max(1, it.count));
        }
        ItemStack st = Compat.stack(it.item == null ? "air" : it.item, 1);
        if (st.isEmpty() && it.alt != null) st = Compat.stack(it.alt, 1);
        if (st.isEmpty()) return st;
        if (it.count > 1) st.setCount(Math.min(it.count, st.getMaxCount()));
        if (it.name != null && !it.name.isEmpty()) Compat.name(st, it.name);
        final ItemStack fst = st;
        // A trim, enchantment or pattern this game version doesn't know is left off; the item is still given.
        if (it.trim != null && it.trim.contains("/")) {
            String[] t = it.trim.split("/", 2);
            soft(it, "trim " + it.trim, () -> Compat.trim(reg, fst, t[0].trim(), t[1].trim()));
        }
        if (it.enchants != null) it.enchants.forEach((e, lvl) -> soft(it, "enchantment " + e, () -> Compat.enchant(reg, fst, e, lvl == null ? 1 : lvl)));
        if (it.potion != null) soft(it, "potion " + it.potion, () -> Compat.potion(reg, fst, it.potion));
        if (it.shield != null) {
            DyeColor base = it.shield.base == null ? null : Compat.color(it.shield.base, null);
            soft(it, "shield pattern", () -> Compat.shield(reg, fst, base, it.shield.patterns));
        }
        if (it.dye != null && it.dye.startsWith("#")) Compat.dye(st, Integer.parseInt(it.dye.substring(1), 16));
        if (it.unbreakable) Compat.unbreakable(st);
        return st;
    }

    private static void soft(Kits.Item it, String what, Runnable r) {
        try { r.run(); } catch (RuntimeException e) { SmpKits.LOG.warn("{}: {} left off ({})", it.item, what, e.getMessage()); }
    }

    private static EquipmentSlot slot(String s) {
        if (s == null) return null;
        return switch (s.toLowerCase()) {
            case "head", "helmet" -> EquipmentSlot.HEAD;
            case "chest", "chestplate", "body" -> EquipmentSlot.CHEST;
            case "legs", "leggings" -> EquipmentSlot.LEGS;
            case "feet", "boots" -> EquipmentSlot.FEET;
            case "offhand", "off_hand" -> EquipmentSlot.OFFHAND;
            default -> null;
        };
    }
}
