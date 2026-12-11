package dev.smpkits;

import dev.smpkits.compat.Compat;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.DyeColor;

/** Builds a kit's items and hands them to a player: armour goes on, the rest into the inventory. */
public final class KitGiver {
    private KitGiver() {}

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
            if (slot != null && p.getEquippedStack(slot).isEmpty()) p.equipStack(slot, st);
            else if (!p.getInventory().insertStack(st)) p.dropItem(st, false);
            n++;
        }
        p.playerScreenHandler.sendContentUpdates();
        return n;
    }

    static ItemStack build(ServerPlayerEntity p, Kits.Item it) {
        var reg = Compat.registries(p);
        ItemStack st = Compat.stack(it.item, Math.max(1, it.count));
        if (st.isEmpty()) return st;
        if (it.name != null && !it.name.isEmpty()) Compat.name(st, it.name);
        if (it.trim != null && it.trim.contains("/")) {
            String[] t = it.trim.split("/", 2);
            Compat.trim(reg, st, t[0].trim(), t[1].trim());
        }
        if (it.enchants != null) it.enchants.forEach((e, lvl) -> Compat.enchant(reg, st, e, lvl == null ? 1 : lvl));
        if (it.shield != null) {
            DyeColor base = it.shield.base == null ? null : Compat.color(it.shield.base, null);
            Compat.shield(reg, st, base, it.shield.patterns);
        }
        if (it.dye != null && it.dye.startsWith("#")) Compat.dye(st, Integer.parseInt(it.dye.substring(1), 16));
        if (it.unbreakable) Compat.unbreakable(st);
        return st;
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
