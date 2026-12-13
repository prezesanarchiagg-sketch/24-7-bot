package dev.smpkits.compat;

import net.minecraft.block.entity.BannerPattern;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BannerPatternsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.DyeColor;
import net.minecraft.util.Identifier;
import net.minecraft.util.ActionResult;
import net.minecraft.item.equipment.trim.ArmorTrim;
import net.minecraft.item.equipment.trim.ArmorTrimMaterial;
import net.minecraft.item.equipment.trim.ArmorTrimPattern;

import java.util.List;

/** Everything that is written differently in Minecraft 1.21.11. */
public final class Compat {
    private Compat() {}

    public static boolean isOp(ServerCommandSource src) {
        return src.getPermissions().hasPermission(new net.minecraft.command.permission.Permission.Level(net.minecraft.command.permission.PermissionLevel.GAMEMASTERS));
    }

    public static DynamicRegistryManager registries(ServerPlayerEntity p) { return p.getEntityWorld().getRegistryManager(); }

    private static Identifier id(String s) { return Identifier.of(s.contains(":") ? s : "minecraft:" + s); }

    private static <T> RegistryEntry<T> entry(DynamicRegistryManager reg, RegistryKey<? extends Registry<T>> key, String name) {
        Registry<T> r = reg.getOrThrow(key);
        return r.getEntry(id(name.toLowerCase())).map(e -> (RegistryEntry<T>) e).orElseThrow(() -> new IllegalArgumentException("unknown " + key.getValue().getPath() + " " + name));
    }

    public static ItemStack stack(String id, int count) {
        Item item = Registries.ITEM.getOptionalValue(Identifier.of(id.contains(":") ? id : "minecraft:" + id)).orElse(null);
        return item == null ? ItemStack.EMPTY : new ItemStack(item, count);
    }

    public static void name(ItemStack st, String name) {
        st.set(DataComponentTypes.CUSTOM_NAME, Text.literal(name).styled(s -> s.withItalic(false)));
    }

    public static void trim(DynamicRegistryManager reg, ItemStack st, String pattern, String material) {
        RegistryEntry<ArmorTrimPattern> p = entry(reg, RegistryKeys.TRIM_PATTERN, pattern);
        RegistryEntry<ArmorTrimMaterial> m = entry(reg, RegistryKeys.TRIM_MATERIAL, material);
        st.set(DataComponentTypes.TRIM, new ArmorTrim(m, p));
    }

    public static void potion(DynamicRegistryManager reg, ItemStack st, String name) {
        RegistryEntry<net.minecraft.potion.Potion> e = entry(reg, RegistryKeys.POTION, name);
        st.set(DataComponentTypes.POTION_CONTENTS, new net.minecraft.component.type.PotionContentsComponent(e));
    }

    public static void enchant(DynamicRegistryManager reg, ItemStack st, String name, int level) {
        RegistryEntry<Enchantment> e = entry(reg, RegistryKeys.ENCHANTMENT, name);
        st.addEnchantment(e, level);
    }

    public static void shield(DynamicRegistryManager reg, ItemStack st, DyeColor base, List<List<String>> layers) {
        if (base != null) st.set(DataComponentTypes.BASE_COLOR, base);
        if (layers == null || layers.isEmpty()) return;
        BannerPatternsComponent.Builder b = new BannerPatternsComponent.Builder();
        for (List<String> l : layers) {
            if (l == null || l.size() < 2) continue;
            RegistryEntry<BannerPattern> pat = entry(reg, RegistryKeys.BANNER_PATTERN, l.get(0));
            b.add(pat, color(l.get(1), DyeColor.WHITE));
        }
        st.set(DataComponentTypes.BANNER_PATTERNS, b.build());
    }

    public static DyeColor color(String name, DyeColor fallback) {
        if (name == null) return fallback;
        for (DyeColor c : DyeColor.values()) if (c.asString().equalsIgnoreCase(name.trim())) return c;
        return fallback;
    }

    public static void dye(ItemStack st, int rgb) {
        st.set(DataComponentTypes.DYED_COLOR, new net.minecraft.component.type.DyedColorComponent(rgb));
    }

    public static void unbreakable(ItemStack st) {
        st.set(DataComponentTypes.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
    }

    public static net.minecraft.server.world.ServerWorld world(ServerPlayerEntity p) { return (net.minecraft.server.world.ServerWorld) p.getEntityWorld(); }

    public static void tag(ItemStack st, String key, String value) {
        net.minecraft.nbt.NbtCompound n = new net.minecraft.nbt.NbtCompound();
        n.putString(key, value);
        st.set(DataComponentTypes.CUSTOM_DATA, net.minecraft.component.type.NbtComponent.of(n));
    }

    public static String tag(ItemStack st, String key) {
        if (st == null || st.isEmpty()) return "";
        net.minecraft.component.type.NbtComponent c = st.get(DataComponentTypes.CUSTOM_DATA);
        if (c == null) return "";
        net.minecraft.nbt.NbtCompound n = c.copyNbt();
        return n.getString(key, "");
    }

    public static <T extends net.minecraft.entity.Entity> T create(net.minecraft.entity.EntityType<T> type, net.minecraft.server.world.ServerWorld w) {
        return type.create(w, net.minecraft.entity.SpawnReason.EVENT);
    }

    public static int surfaceY(net.minecraft.server.world.ServerWorld w, int x, int z) {
        return w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, x, z);
    }

    public static void tame(net.minecraft.entity.passive.WolfEntity wolf, ServerPlayerEntity owner) {
        wolf.setTamedBy(owner);
    }

    /** Runs the handler when a player right-clicks with an item on the server; true cancels the normal use. */
    public static void onUse(java.util.function.BiPredicate<ServerPlayerEntity, ItemStack> handler) {
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack st = player.getStackInHand(hand);
            if (player instanceof ServerPlayerEntity sp && handler.test(sp, st)) return ActionResult.SUCCESS;
            return ActionResult.PASS;
        });
    }

    /** Picks the 3D model for an orbital rod: a string on 1.21.4+, a number on older versions. */
    public static void modelData(ItemStack st, String id, int number) {
        st.set(DataComponentTypes.CUSTOM_MODEL_DATA, new net.minecraft.component.type.CustomModelDataComponent(List.of(), List.of(), List.of(id), List.of()));
    }

    /** Sends a changed velocity to the client (needed for players). */
    public static void syncVelocity(net.minecraft.entity.Entity e) { e.velocityDirty = true; }

    /** Whether this Minecraft version has spears. */
    public static final boolean HAS_SPEARS = true;

    public static int selectedSlot(ServerPlayerEntity p) { return p.getInventory().getSelectedSlot(); }

    /** Changes the player's selected hotbar slot and tells their client. */
    public static void selectSlot(ServerPlayerEntity p, int slot) {
        p.getInventory().setSelectedSlot(slot);
        p.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket(slot));
    }
}
