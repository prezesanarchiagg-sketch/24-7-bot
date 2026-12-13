package dev.spearswap;

import dev.spearswap.compat.Compat;
import dev.spearswap.mixin.AttackInvoker;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/** Hotbar swap keys (R spear, H mace, sword, axe), insta jab, and auto swap after a spear jab. */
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

        boolean attacks() {
            return switch (this) {
                case SPEAR -> Config.spearKeyAttacks;
                case MACE -> Config.maceKeyAttacks;
                case SWORD -> Config.swordKeyAttacks;
                case AXE -> Config.axeKeyAttacks;
            };
        }
    }

    public static KeyBinding spearKey, maceKey, swordKey, axeKey, autoKey, menuKey;
    static KeyBinding[] ALL;
    private static final boolean[] wasDown = new boolean[6];

    /** Slot to return to when a swap key is pressed again. */
    private static int previousSlot = -1;
    /** Auto swap state: a jab happened this tick; then the spear slot, weapon slot and ticks left. */
    private static boolean jabbed;
    private static int spearSlot = -1, weaponSlot = -1, ticksLeft = -1;
    /** Insta jab: attack on the next tick, once the server knows about the new slot. */
    private static int attackIn = -1;
    private static final int ATTACK_WAIT = 40;
    private static Kind attackKind;

    @Override
    public void onInitializeClient() {
        Config.load();
        spearKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.spearswap.spear", GLFW.GLFW_KEY_R));
        maceKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.spearswap.mace", GLFW.GLFW_KEY_H));
        swordKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.spearswap.sword", GLFW.GLFW_KEY_UNKNOWN));
        axeKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.spearswap.axe", GLFW.GLFW_KEY_UNKNOWN));
        autoKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.spearswap.auto", GLFW.GLFW_KEY_UNKNOWN));
        menuKey = KeyBindingHelper.registerKeyBinding(Compat.key("key.spearswap.menu", GLFW.GLFW_KEY_J));
        ALL = new KeyBinding[]{spearKey, maceKey, swordKey, axeKey, autoKey, menuKey};
        ClientTickEvents.END_CLIENT_TICK.register(SpearSwapClient::tick);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                ClientCommandManager.literal("spearswap").executes(ctx -> {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    mc.send(() -> mc.setScreen(new SettingsScreen(null)));
                    return 1;
                })));
        if (System.getProperty("spearswap.test") != null) TestHarness.start();
    }

    /**
     * True once per press. Reads the key straight from the keyboard as well as from Minecraft's
     * key binding, so it still works when another mod or control uses the same key.
     */
    private static boolean pressed(MinecraftClient mc, int i) {
        KeyBinding k = ALL[i];
        int clicks = 0;
        while (k.wasPressed()) clicks++;
        InputUtil.Key key = KeyBindingHelper.getBoundKeyOf(k);
        boolean down = false;
        if (mc.currentScreen == null && key.getCode() != GLFW.GLFW_KEY_UNKNOWN) {
            long win = mc.getWindow().getHandle();
            if (key.getCategory() == InputUtil.Type.KEYSYM) down = GLFW.glfwGetKey(win, key.getCode()) == GLFW.GLFW_PRESS;
            else if (key.getCategory() == InputUtil.Type.MOUSE) down = GLFW.glfwGetMouseButton(win, key.getCode()) == GLFW.GLFW_PRESS;
        }
        boolean edge = down && !wasDown[i];
        boolean quickTap = clicks > 0 && !down && !wasDown[i]; // pressed and released between two ticks
        wasDown[i] = down;
        return mc.currentScreen == null && (edge || quickTap);
    }

    private static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.interactionManager == null) { jabbed = false; ticksLeft = -1; attackIn = -1; return; }

        if (attackIn > 0) {
            // Jab as soon as the weapon is charged enough to attack (right after switching it isn't yet).
            attackIn--;
            if (mc.currentScreen != null || attackIn == 0 || attackKind == null || attackKind.rank(p.getMainHandStack()) < 0) attackIn = -1;
            else if (Compat.readyToAttack(p)) {
                attackIn = -1;
                boolean hit = ((AttackInvoker) mc).spearswap$doAttack();
                if (System.getProperty("spearswap.test") != null) LOG.info("SSATTACK insta jab with {} -> {}", Registries.ITEM.getId(p.getMainHandStack().getItem()).getPath(), hit);
            }
        }

        if (pressed(mc, 0)) swapTo(mc, p, Kind.SPEAR);
        if (pressed(mc, 1)) swapTo(mc, p, Kind.MACE);
        if (pressed(mc, 2)) swapTo(mc, p, Kind.SWORD);
        if (pressed(mc, 3)) swapTo(mc, p, Kind.AXE);
        if (pressed(mc, 4)) {
            Config.autoSwap = !Config.autoSwap;
            Config.save();
            say(mc, Text.literal("Auto spear swap " + (Config.autoSwap ? "ON" : "OFF")).formatted(Config.autoSwap ? Formatting.GREEN : Formatting.RED));
        }
        if (pressed(mc, 5)) mc.setScreen(new SettingsScreen(null));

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

    /** What a swap key does: select the item (from the hotbar or the inventory), then attack if that key attacks. */
    public static void swapTo(MinecraftClient mc, ClientPlayerEntity p, Kind k) {
        int cur = Compat.selected(p);
        ticksLeft = -1; // a manual swap cancels a pending auto switch-back
        attackIn = -1;  // and a jab still waiting for the last weapon
        if (k.rank(p.getInventory().getStack(cur)) >= 0) {
            // Already holding it: attack again, or go back to the slot from before.
            if (k.attacks()) { attackIn = ATTACK_WAIT; attackKind = k; }
            else if (Config.pressAgainToGoBack && previousSlot >= 0 && previousSlot != cur) { Compat.select(p, previousSlot); previousSlot = cur; }
            return;
        }
        int slot = best(p, k, 0, 9);
        if (slot >= 0) {
            previousSlot = cur;
            Compat.select(p, slot);
            if (k.attacks()) { attackIn = ATTACK_WAIT; attackKind = k; }
            return;
        }
        if (Config.pullFromInventory) {
            int inv = best(p, k, 9, 36);
            if (inv >= 0) {
                // Move it into an empty hotbar slot if there is one, else swap it with the held slot
                // (the same as pressing a number key over it in the inventory).
                int target = cur;
                for (int i = 0; i < 9; i++) if (p.getInventory().getStack(i).isEmpty()) { target = i; break; }
                mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, inv, target, SlotActionType.SWAP, p);
                previousSlot = target == cur ? -1 : cur;
                Compat.select(p, target);
                if (k.attacks()) { attackIn = ATTACK_WAIT; attackKind = k; }
                return;
            }
        }
        say(mc, Text.literal("No " + k.title.toLowerCase() + " in your inventory").formatted(Formatting.GRAY));
    }

    static void say(MinecraftClient mc, Text t) { mc.inGameHud.setOverlayMessage(t, false); }
}
