package dev.spearswap;

import dev.spearswap.compat.Compat;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/** Hotbar swap keys (R spear, H mace, sword, axe) and auto swap after a spear jab. */
public class SpearSwapClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("Spear Swap");

    public enum Kind {
        SPEAR("Spear", List.of("netherite_spear", "diamond_spear", "iron_spear", "copper_spear", "golden_spear", "stone_spear", "wooden_spear", "trident"), "_spear"),
        MACE("Mace", List.of("mace"), null),
        SWORD("Sword", List.of("netherite_sword", "diamond_sword", "iron_sword", "copper_sword", "stone_sword", "golden_sword", "wooden_sword"), "_sword"),
        AXE("Axe", List.of("netherite_axe", "diamond_axe", "iron_axe", "copper_axe", "stone_axe", "golden_axe", "wooden_axe"), "_axe");

        final String title; final List<String> best; final String suffix;
        Kind(String title, List<String> best, String suffix) { this.title = title; this.best = best; this.suffix = suffix; }

        /** Lower is better; -1 if the stack isn't this kind. */
        int rank(ItemStack st) {
            if (st.isEmpty()) return -1;
            String id = Registries.ITEM.getId(st.getItem()).getPath();
            int r = best.indexOf(id);
            if (r >= 0) return r;
            return suffix != null && id.endsWith(suffix) ? best.size() : -1;
        }
    }

    public static KeyBinding spearKey, maceKey, swordKey, axeKey, autoKey;

    /** Slot to return to when a swap key is pressed again. */
    private static int previousSlot = -1;
    /** Auto swap state: a jab happened this tick; then the spear slot, weapon slot and ticks left. */
    private static boolean jabbed;
    private static int spearSlot = -1, weaponSlot = -1, ticksLeft = -1;

    @Override
    public void onInitializeClient() {
        Config.load();
        spearKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.spearswap.spear", GLFW.GLFW_KEY_R));
        maceKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.spearswap.mace", GLFW.GLFW_KEY_H));
        swordKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.spearswap.sword", GLFW.GLFW_KEY_UNKNOWN));
        axeKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.spearswap.axe", GLFW.GLFW_KEY_UNKNOWN));
        autoKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.spearswap.auto", GLFW.GLFW_KEY_UNKNOWN));
        ClientTickEvents.END_CLIENT_TICK.register(SpearSwapClient::tick);
        if (System.getProperty("spearswap.test") != null) TestHarness.start();
    }

    private static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.interactionManager == null) { jabbed = false; ticksLeft = -1; return; }
        while (spearKey.wasPressed()) swapTo(mc, p, Kind.SPEAR);
        while (maceKey.wasPressed()) swapTo(mc, p, Kind.MACE);
        while (swordKey.wasPressed()) swapTo(mc, p, Kind.SWORD);
        while (axeKey.wasPressed()) swapTo(mc, p, Kind.AXE);
        while (autoKey.wasPressed()) {
            Config.autoSwap = !Config.autoSwap;
            Config.save();
            say(mc, Text.literal("Auto spear swap " + (Config.autoSwap ? "ON" : "OFF")).formatted(Config.autoSwap ? Formatting.GREEN : Formatting.RED));
        }

        if (jabbed) {
            jabbed = false;
            int from = Compat.selected(p);
            int to = followUp(p);
            if (to >= 0 && to != from) {
                Compat.select(p, to);
                spearSlot = from; weaponSlot = to; ticksLeft = Config.backTicks;
            }
        } else if (ticksLeft > 0 && --ticksLeft == 0) {
            // Only switch back if the player is still on the weapon and the spear hasn't moved.
            if (Compat.selected(p) == weaponSlot && Kind.SPEAR.rank(p.getInventory().getStack(spearSlot)) >= 0) Compat.select(p, spearSlot);
            ticksLeft = -1;
        }
    }

    /** Called from the attack mixin, before the attack (the spear jab) is sent. */
    public static void onAttack() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!Config.autoSwap || mc.player == null || mc.currentScreen != null) return;
        if (Kind.SPEAR.rank(mc.player.getMainHandStack()) >= 0) jabbed = true;
    }

    /** Hotbar slot of the weapon to follow a jab with, or -1. */
    private static int followUp(ClientPlayerEntity p) {
        boolean falling = p.fallDistance > 1.5 || p.getVelocity().y < -0.5;
        int mace = best(p, Kind.MACE, 0, 9), sword = best(p, Kind.SWORD, 0, 9), axe = best(p, Kind.AXE, 0, 9);
        return switch (Config.autoWeapon) {
            case "mace" -> mace >= 0 ? mace : sword >= 0 ? sword : axe;
            case "sword" -> sword >= 0 ? sword : axe;
            case "axe" -> axe >= 0 ? axe : sword;
            default -> falling && mace >= 0 ? mace : sword >= 0 ? sword : axe >= 0 ? axe : mace;
        };
    }

    /** Best slot holding this kind of item in [from, to), or -1. */
    private static int best(ClientPlayerEntity p, Kind k, int from, int to) {
        int best = -1, bestRank = Integer.MAX_VALUE;
        for (int i = from; i < to; i++) {
            int r = k.rank(p.getInventory().getStack(i));
            if (r >= 0 && r < bestRank) { bestRank = r; best = i; }
        }
        return best;
    }

    /** What a swap key does: select the item in the hotbar, or bring it from the inventory. */
    public static void swapTo(MinecraftClient mc, ClientPlayerEntity p, Kind k) {
        int cur = Compat.selected(p);
        ticksLeft = -1; // a manual swap cancels a pending auto switch-back
        if (Config.pressAgainToGoBack && k.rank(p.getInventory().getStack(cur)) >= 0) {
            if (previousSlot >= 0 && previousSlot != cur) { Compat.select(p, previousSlot); previousSlot = cur; }
            return;
        }
        int slot = best(p, k, 0, 9);
        if (slot >= 0) {
            previousSlot = cur;
            Compat.select(p, slot);
            return;
        }
        if (Config.pullFromInventory && mc.currentScreen == null) {
            int inv = best(p, k, 9, 36);
            if (inv >= 0) {
                // Move it into an empty hotbar slot if there is one, else swap it with the held slot
                // (the same as pressing a number key over it in the inventory).
                int target = cur;
                for (int i = 0; i < 9; i++) if (p.getInventory().getStack(i).isEmpty()) { target = i; break; }
                mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, inv, target, SlotActionType.SWAP, p);
                previousSlot = target == cur ? -1 : cur;
                Compat.select(p, target);
                return;
            }
        }
        say(mc, Text.literal("No " + k.title.toLowerCase() + " in your inventory").formatted(Formatting.GRAY));
    }

    private static void say(MinecraftClient mc, Text t) { mc.inGameHud.setOverlayMessage(t, false); }
}
